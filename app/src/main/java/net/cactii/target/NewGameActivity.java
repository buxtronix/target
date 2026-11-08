package net.cactii.target;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View.OnClickListener;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton.OnCheckedChangeListener;
import android.widget.PopupMenu;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.preference.PreferenceManager;

public class NewGameActivity extends Activity {
  
  // Area for new game widgets
  //private CheckBox newGameFromSMH;
  //private TextView newGameSMHLabel;
  private RadioGroup newGameWordCount;
  private CheckBox newGameTimed;
  private TextView newGameTimedLabel;
  private Button newGameStart;
  private Button newGameHelp;
  private Button newGameMenu;
  private TextView newGameDictLabel;
  
  public SharedPreferences preferences;
  public SharedPreferences.Editor prefeditor = null;

  public static final String NEWGAME_INTENT_WORDCOUNT = "wordcount";
  public static final String NEWGAME_INTENT_TIMED = "timed";
  public static final String NEWGAME_INTENT_LOADSAVED = "loadsaved";


  /** Called when the activity is first created. */
  @Override
  public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
    setContentView(R.layout.newgame);
    SystemBars.applyInsets(this);
    //this.newGameFromSMH = (CheckBox)findViewById(R.id.newGameFromSMH);
    //this.newGameSMHLabel = (TextView)findViewById(R.id.newGameSMHLabel);
    this.newGameWordCount = (RadioGroup)findViewById(R.id.newGameWordCount);
    this.newGameTimed = (CheckBox)findViewById(R.id.newGameTimed);
    this.newGameTimedLabel = (TextView)findViewById(R.id.newGameTimedLabel);
    this.newGameStart = (Button)findViewById(R.id.newGameStart);
    this.newGameHelp = (Button)findViewById(R.id.newGameHelp);
    this.newGameDictLabel = (TextView)findViewById(R.id.newGameDictLabel);
    
    this.preferences = PreferenceManager.getDefaultSharedPreferences(this);
    this.prefeditor = this.preferences.edit();
    
    /*
    // Selecting SMH game deselects word count
    this.newGameFromSMH.setOnCheckedChangeListener(new OnCheckedChangeListener() {
      public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
        if (isChecked)
          newGameWordCount.clearCheck();
      }
    });
    */
    // Selecting word count deselects smh
    this.newGameWordCount.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
      public void onCheckedChanged(RadioGroup group, int checkedId) {
    	  /*
        if (checkedId > -1)
          newGameFromSMH.setChecked(false);
          */
      }
    });

    this.newGameStart.setOnClickListener(new OnClickListener() {
      public void onClick(View v) {
        if (newGameWordCount.getCheckedRadioButtonId() == -1) {
          Toast.makeText(NewGameActivity.this, "Please select word count.", Toast.LENGTH_SHORT).show();
          return;
        }
        prefeditor.putBoolean("timed_game", newGameTimed.isChecked());
        prefeditor.apply();
        Intent i = new Intent().
        putExtra(NEWGAME_INTENT_WORDCOUNT, newGameWordCount.getCheckedRadioButtonId()).
        putExtra(NEWGAME_INTENT_TIMED, newGameTimed.isChecked());
        setResult(Activity.RESULT_OK, i);
        finish();
      }
    });
    this.newGameHelp.setOnClickListener(new OnClickListener() {
      public void onClick(View v) {
        HelpDialogs.showHelp(NewGameActivity.this);
      }
    });

    this.newGameMenu = (Button)findViewById(R.id.newGameMenu);
    this.newGameMenu.setOnClickListener(new OnClickListener() {
      @Override
      public void onClick(View v) {
        PopupMenu popup = new PopupMenu(NewGameActivity.this, v);
        onCreateOptionsMenu(popup.getMenu());
        popup.setOnMenuItemClickListener(NewGameActivity.this::onOptionsItemSelected);
        popup.show();
      }
    });


    this.newGameTimed.setChecked(this.preferences.getBoolean("timed_game", true));
    this.newGameTimedLabel.setOnClickListener(new OnClickListener() {
      public void onClick(View v) {
        newGameTimed.setChecked(!newGameTimed.isChecked());
      }
    });
    HelpDialogs.showChangesIfNewVersion(this);
  }
  
  public void onResume() {
    String dictionary = PreferenceManager.getDefaultSharedPreferences(this).getString("dictpref", "2");
    if (dictionary.equals("0") || dictionary.equals("2")) {
      this.newGameDictLabel.setText("BRITISH spelling. (Change in options)");
    } else {
      this.newGameDictLabel.setText("AMERICAN spelling. (Change in options)");
    }
    super.onResume();
  }
  

  private static final int MENU_OPTIONS = 1;
  private static final int MENU_SAVELOAD = 2;
  public static final int ACTIVITY_LOADGAME = 1;


  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    boolean supRetVal = super.onCreateOptionsMenu(menu);
    MenuItem menu_loadgame = menu.add(0, MENU_SAVELOAD, 0, "Load Game");
    MenuItem menu_options = menu.add(0, MENU_OPTIONS, 0, "Options");
    menu_options.setIcon(R.drawable.menu_options);
    return supRetVal;
  }

  @Override
  public boolean onOptionsItemSelected(MenuItem menuItem) {
    boolean supRetVal = super.onOptionsItemSelected(menuItem);
    switch (menuItem.getItemId()) {
    case MENU_OPTIONS :
      startActivityForResult(new Intent(
          NewGameActivity.this, OptionsActivity.class), 0);
      break;
      case MENU_SAVELOAD :
        Intent i = new Intent().
                putExtra(NEWGAME_INTENT_LOADSAVED, true);
        setResult(Activity.RESULT_OK, i);
        finish();
        break;
    }
    return supRetVal;
  }
  
}
