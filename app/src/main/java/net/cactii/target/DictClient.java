package net.cactii.target;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

import android.os.Handler;
import android.os.Message;
import android.util.Log;

public class DictClient implements Runnable {

  public static final String DICT_SERVER = "dict.org";
  public static final int DICT_PORT = 2628;
  public static final String DICT_DATABASE = "gcide";
  public static final String DICT_CLIENT_NAME = "Android Target https://github.com/buxtronix/target";

  public static final int RESULT_FOUND = 0;
  public static final int RESULT_NOTFOUND = 1;
  public static final int RESULT_ERROR = 2;
  
  private static final int CONNECT_TIMEOUT_MS = 5000;
  private static final int READ_TIMEOUT_MS = 5000;

  private String response;
  private ArrayList<Definition> definitions;
  public String wordToDefine;
  // Receives MESSAGE_HAVE_DEFINITION when the lookup finishes.
  public final Handler replyTo;

  public static final int MESSAGE_HAVE_DEFINITION = 10;

  public DictClient(String wordToDefine, Handler replyTo) {
    this.wordToDefine = wordToDefine;
    this.replyTo = replyTo;
  }
 
  public void run() {

    Log.d("DictC", "Will define: " + wordToDefine);
    Message msg_resp = Message.obtain();
    msg_resp.what = MESSAGE_HAVE_DEFINITION;
    msg_resp.arg1 = GetRawDefinitions();
    msg_resp.obj = definitions;
    this.replyTo.sendMessage(msg_resp);

  }
  
  public int GetRawDefinitions() {
    // dict.org has several servers behind one name, and they are not always
    // all up, so try each address in turn until one answers.
    InetAddress[] addresses;
    try {
      addresses = InetAddress.getAllByName(DICT_SERVER);
    } catch (UnknownHostException e) {
      Log.w("DictC", "Cannot resolve " + DICT_SERVER, e);
      return RESULT_ERROR;
    }
    for (InetAddress address : addresses) {
      try {
        int result = queryServer(address);
        if (result != RESULT_ERROR)
          return result;
      } catch (IOException e) {
        Log.w("DictC", "Lookup via " + address.getHostAddress() + " failed: " + e);
      }
    }
    return RESULT_ERROR;
  }

  private int queryServer(InetAddress address) throws IOException {
    int result = RESULT_ERROR;
    this.response = "";
    try (Socket socket = new Socket()) {
      socket.connect(new InetSocketAddress(address, DICT_PORT), CONNECT_TIMEOUT_MS);
      socket.setSoTimeout(READ_TIMEOUT_MS);
      PrintStream out = new PrintStream(socket.getOutputStream());
      BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
      out.println("client \"" + DICT_CLIENT_NAME + "\"");
      out.println(String.format("define " + DICT_DATABASE + " \"%s\"", this.wordToDefine));
      String line;
      while ((line = in.readLine()) != null) {
        if (line.startsWith("1")) {
          result = RESULT_FOUND;
          this.definitions = ProcessResults(in, line);
          out.println("quit");
        }
        if (line.startsWith("5")) {
          out.println("quit");
          result = RESULT_NOTFOUND;
        }
        this.response += line + "\n";
      }
    }
    Log.d("Target", "Closed socket");
    return result;
  }
  
  private ArrayList<Definition> ProcessResults(BufferedReader in, String line) throws IOException {
    // int numDefs = Integer.parseInt(line.split(" ")[1]);
    ArrayList<Definition> definitions = new ArrayList<Definition>();
    Definition definition = null;
    boolean readingDefinition = false;
    while ((line = in.readLine()) != null) {
      if (line.startsWith("151")) {
        definition = new Definition();
        definition.word = line.split("\"")[1];
        definition.source = line.split("\"")[3];
        definition.definition = "";
        readingDefinition = true;
        continue;
      }
      if (readingDefinition) {
        if (line.equals(".")) {
          readingDefinition = false;
          definitions.add(definition);
          continue;
        } else {
          definition.definition += line + "\n";
        }
      }
      if (line.startsWith("250")) {
        break;
      }
    }
    Log.d("Target", "Fetched " + definitions.size() + " defs.");
    return definitions;
  }
  
  public class Definition {
    // Actual word this definition is for
    public String word;
    // Where the definition was found
    public String source;
    // String of this definition
    public String definition;
  }
}
