package net.cactii.target;

import android.app.Activity;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.WebView;
import android.widget.TextView;

public class GoogleDefineActivity extends Activity {
  
  private TextView headerView;
  private WebView googleWebView;
  
  /** Called when the activity is first created. */
  @Override
  public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);

    
    setContentView(R.layout.googledefine);
    SystemBars.applyInsets(this);
    
    this.headerView = (TextView)findViewById(R.id.googleDefineHeader);
    this.googleWebView = (WebView)findViewById(R.id.googleView);
    Bundle extras = getIntent().getExtras();
    String wordToDefine = extras.getString("net.cactii.target.wordToDefine");
    this.headerView.setText("Google definition for: " + wordToDefine);
    this.googleWebView.loadUrl("https://www.google.com/search?q=define:" + Uri.encode(wordToDefine));
  }
}
