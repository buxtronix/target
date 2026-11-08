package net.cactii.target.data

import android.util.Log
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.UnknownHostException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Definition(val word: String, val source: String, val text: String)

sealed interface DefinitionResult {
    data class Found(val definitions: List<Definition>) : DefinitionResult
    data object NotFound : DefinitionResult
    data object Error : DefinitionResult
}

/** Looks words up on dict.org using the DICT protocol (RFC 2229). */
object DictClient {
    private const val SERVER = "dict.org"
    private const val PORT = 2628
    private const val DATABASE = "gcide"
    private const val CLIENT_NAME = "Android Target https://github.com/buxtronix/target"
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 5_000

    suspend fun define(word: String): DefinitionResult = withContext(Dispatchers.IO) {
        // dict.org has several servers behind one name and they aren't always
        // all up, so try each address until one answers.
        val addresses = try {
            InetAddress.getAllByName(SERVER)
        } catch (e: UnknownHostException) {
            Log.w("DictC", "Cannot resolve $SERVER", e)
            return@withContext DefinitionResult.Error
        }
        for (address in addresses) {
            try {
                return@withContext query(address, word)
            } catch (e: IOException) {
                Log.w("DictC", "Lookup via ${address.hostAddress} failed: $e")
            }
        }
        DefinitionResult.Error
    }

    /**
     * dict.org wraps text at about 72 columns for terminals. Join the lines of
     * each paragraph back up so the text wraps to the screen instead, keeping
     * numbered senses and blank-line breaks.
     */
    internal fun reflow(text: String): String {
        val paragraphs = mutableListOf<StringBuilder>()
        var current: StringBuilder? = null
        for (raw in text.lines()) {
            val line = raw.trim()
            val startsSense = Regex("^\\d+\\.\\s").containsMatchIn(line)
            if (line.isEmpty() || startsSense) {
                current = null
                if (line.isEmpty()) continue
            }
            if (current == null) {
                current = StringBuilder(line).also(paragraphs::add)
            } else {
                current.append(' ').append(line)
            }
        }
        return paragraphs.joinToString("\n\n")
    }

    private fun query(address: InetAddress, word: String): DefinitionResult {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(address, PORT), CONNECT_TIMEOUT_MS)
            socket.soTimeout = READ_TIMEOUT_MS
            val out = socket.getOutputStream().bufferedWriter()
            val input = socket.getInputStream().bufferedReader(Charsets.UTF_8)
            out.write("client \"$CLIENT_NAME\"\r\n")
            out.write("define $DATABASE \"${word.replace("\"", "")}\"\r\n")
            out.write("quit\r\n")
            out.flush()

            val definitions = mutableListOf<Definition>()
            var notFound = false
            var current: StringBuilder? = null
            var header: List<String> = emptyList()
            for (line in input.lineSequence()) {
                if (current != null) {
                    // A definition body ends with a line holding a single dot;
                    // lines starting with a dot are dot-escaped.
                    if (line == ".") {
                        definitions += Definition(header.getOrElse(1) { word }, header.getOrElse(3) { "" },
                            reflow(current.toString()))
                        current = null
                    } else {
                        current.appendLine(if (line.startsWith("..")) line.substring(1) else line)
                    }
                    continue
                }
                when {
                    line.startsWith("151") -> {
                        header = line.split('"')
                        current = StringBuilder()
                    }
                    line.startsWith("552") -> notFound = true
                    line.startsWith("221") -> break // Server said goodbye.
                }
            }
            return when {
                definitions.isNotEmpty() -> DefinitionResult.Found(definitions)
                notFound -> DefinitionResult.NotFound
                else -> throw IOException("No usable response")
            }
        }
    }
}
