package net.cactii.target;

import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import androidx.preference.PreferenceManager;

/**
 * Loads the dictionaries, picks puzzles and finds every valid word for them.
 *
 * Holds only the application context, so it can be shared by all activities
 * without leaking any of them. Dictionary work runs on a single background
 * thread; the game state fields (currentNineLetter, validWords) are only
 * ever read or written on the main thread.
 */
public final class WordEngine {

  private static WordEngine instance;

  public static synchronized WordEngine get(Context context) {
    if (instance == null)
      instance = new WordEngine(context.getApplicationContext());
    return instance;
  }

  private final Context appContext;
  private final ExecutorService executor = Executors.newSingleThreadExecutor();
  private final Handler mainHandler = new Handler(Looper.getMainLooper());

  // Background thread only.
  private final List<NineLetterWord> nineLetterWords = new ArrayList<NineLetterWord>();
  private int currentDictionary = R.raw.words_uk;

  // Main thread only: the puzzle currently being played.
  public NineLetterWord currentNineLetter;
  public ArrayList<String> validWords;

  private WordEngine(Context appContext) {
    this.appContext = appContext;
  }

  /** Whether a puzzle is loaded. */
  public boolean hasGame() {
    return this.currentNineLetter != null && this.validWords != null && !this.validWords.isEmpty();
  }

  /** Re-reads the dictionaries, e.g. after the spelling option changes. */
  public void reloadDictionary() {
    this.executor.execute(this::loadDictionaries);
  }

  /**
   * Picks a new puzzle with between minWords and maxWords answers and works out
   * all its valid words. onReady runs on the main thread once the puzzle has
   * been installed as the current game.
   */
  public void newPuzzle(final int minWords, final int maxWords, final Runnable onReady) {
    this.executor.execute(() -> {
      if (this.nineLetterWords.isEmpty())
        loadDictionaries();
      final NineLetterWord puzzle = pickPuzzle(minWords, maxWords);
      final ArrayList<String> words = findAllMatchingWords(puzzle);
      this.mainHandler.post(() -> {
        this.currentNineLetter = puzzle;
        this.validWords = words;
        onReady.run();
      });
    });
  }

  private NineLetterWord pickPuzzle(int minWords, int maxWords) {
    NineLetterWord candidate;
    int attempts = 0;
    do {
      NineLetterWord source = this.nineLetterWords.get(
          (int) (Math.random() * this.nineLetterWords.size()));
      // Work on a copy so the shared list is never mutated under the game.
      candidate = new NineLetterWord(source.wordArray, source.wordCountsArray);
      if (attempts++ > 100)
        break;
    } while (!NineLetterWord.shuffleWithRange(candidate, minWords, maxWords));
    return candidate;
  }

  private void loadDictionaries() {
    String dict = PreferenceManager.getDefaultSharedPreferences(this.appContext).getString("dictpref", "2");
    if (dict.equals("2")) {
      this.mainHandler.post(() -> Toast.makeText(this.appContext,
          "Select your dictionary in Options, defaulting to UK.", Toast.LENGTH_LONG).show());
      dict = "0";
    }
    int nineLetterDictionary;
    if (dict.equals("1")) {
      nineLetterDictionary = R.raw.nineletterwords_us;
      this.currentDictionary = R.raw.words_us;
      Log.d("Target", "Reading American dictionary");
    } else {
      nineLetterDictionary = R.raw.nineletterwords_uk;
      this.currentDictionary = R.raw.words_uk;
      Log.d("Target", "Reading British dictionary");
    }
    this.nineLetterWords.clear();
    readNineLetterWords(R.raw.nineletterwords_common);
    readNineLetterWords(nineLetterDictionary);
  }

  // The nineletter dictionary is a binary file. It consists of alternating nine-byte
  // sequences. The first sequence is the 9 letter word (ascii), and the second
  // sequence is an array of bytes, each byte representing the number of word
  // matches with that letter as the 'magic' letter.
  private void readNineLetterWords(int dictionary) {
    try (DataInputStream in = new DataInputStream(
        this.appContext.getResources().openRawResource(dictionary))) {
      while (true) {
        byte[] wordRecord = new byte[9];
        byte[] wordRecordCount = new byte[9];
        if (in.read(wordRecord) != 9)
          break;
        in.readFully(wordRecordCount);
        this.nineLetterWords.add(new NineLetterWord(wordRecord, wordRecordCount));
      }
    } catch (IOException e) {
      // End of file or truncated record; keep what was read.
    }
    Log.d("Target", "Read all 9 letter words.");
  }

  // Common words are split into one file per first letter, so only the files
  // for letters actually in the puzzle need to be searched.
  private static final int[] COMMON_WORDS_BY_LETTER = {
      R.raw.words_common_a, R.raw.words_common_b, R.raw.words_common_c,
      R.raw.words_common_d, R.raw.words_common_e, R.raw.words_common_f,
      R.raw.words_common_g, R.raw.words_common_h, R.raw.words_common_i,
      R.raw.words_common_j, R.raw.words_common_k, R.raw.words_common_l,
      R.raw.words_common_m, R.raw.words_common_n, R.raw.words_common_o,
      R.raw.words_common_p, R.raw.words_common_q, R.raw.words_common_r,
      R.raw.words_common_s, R.raw.words_common_t, R.raw.words_common_u,
      R.raw.words_common_v, R.raw.words_common_w, R.raw.words_common_x,
      R.raw.words_common_y, R.raw.words_common_z,
  };

  private ArrayList<String> findAllMatchingWords(NineLetterWord puzzle) {
    ArrayList<String> words = new ArrayList<String>();
    boolean[] searched = new boolean[26];
    for (char letter : puzzle.word.toCharArray()) {
      int index = letter - 'A';
      if (index < 0 || index >= 26 || searched[index])
        continue;
      searched[index] = true;
      addMatchingWords(COMMON_WORDS_BY_LETTER[index], puzzle, words);
    }
    addMatchingWords(this.currentDictionary, puzzle, words);
    Log.d("Target", "Found matches, " + words.size() + " words.");
    return words;
  }

  private void addMatchingWords(int dictionary, NineLetterWord puzzle, ArrayList<String> words) {
    InputStream is = this.appContext.getResources().openRawResource(dictionary);
    try (BufferedReader rd = new BufferedReader(new InputStreamReader(is), 8192)) {
      String word;
      while ((word = rd.readLine()) != null) {
        word = word.trim();
        if (isValidWord(word, puzzle))
          words.add(word);
      }
    } catch (IOException e) {
      Log.w("Target", "Error reading dictionary", e);
    }
  }

  // Determines if a given word can be made from the puzzle's letters and
  // contains its middle letter.
  static boolean isValidWord(String word, NineLetterWord puzzle) {
    if (!word.contains(puzzle.magicLetter))
      return false;

    char[] wordArray = word.toCharArray();
    for (char puzzleLetter : puzzle.word.toCharArray()) {
      for (int j = 0 ; j < wordArray.length ; j++) {
        if (wordArray[j] == puzzleLetter) {
          wordArray[j] = '0';
          break;
        }
      }
    }
    for (char c : wordArray) {
      if (c != '0')
        return false;
    }
    return true;
  }
}
