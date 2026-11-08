package net.cactii.target;

import java.util.ArrayList;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.text.Spannable;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

public class WordAdapter extends BaseAdapter {

  private final Context context;
  private LayoutInflater inflater;
  private ArrayList<PlayerWord> playerWords = new ArrayList<PlayerWord>();
  private Typeface face;
  
  public WordAdapter(Activity context, ArrayList<PlayerWord>wordList) {
    super();
    this.context = context;
    this.inflater = LayoutInflater.from(context);
    this.playerWords = wordList;
    this.face=Typeface.createFromAsset(context.getAssets(), "fonts/font.ttf");
  }

  public int getCount() {
    return playerWords.size();
  }

  public Object getItem(int item) {
    return playerWords.get(item);
  }

  public long getItemId(int position) {
    return position;
  }

  public boolean AreAllItemsEnabled() {
    return false;
  }
  
  public boolean isEnabled(int position) {
    int itemType = this.playerWords.get(position).result;
    return itemType != PlayerWord.RESULT_HEADER;
  }

  public View getView(int position, View returnView, ViewGroup parent) {
    returnView = inflater.inflate(R.layout.playerlistitem, null);
    PlayerWord playerWord = this.playerWords.get(position);
    TextView playerWordItem = (TextView)returnView.findViewById(R.id.playerListItem);
    LinearLayout wordRow = (LinearLayout)returnView.findViewById(R.id.wordRow);
    playerWordItem.setTypeface(this.face);
    playerWordItem.setText(playerWord.word);
    if (playerWord.willAnimate) {
      playerWordItem.setBackgroundColor(0x40FFFF00);
      Animation animation = AnimationUtils.loadAnimation(this.context, R.anim.slidefromright);
      playerWordItem.startAnimation(animation);
      playerWord.willAnimate = false;
    }
    Spannable text = (Spannable) playerWordItem.getText();
    switch(playerWord.result) {
      case PlayerWord.RESULT_INVALID :
        text.setSpan(new StrikethroughSpan(), 0, text.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        playerWordItem.setTextColor(0xFFFF0000);
        // wordRow.setBackgroundColor(0x90FFB0B0);
        break;
      case PlayerWord.RESULT_MISSED :
        break;
      case PlayerWord.RESULT_OK :
        playerWordItem.setTextColor(0xFF007F00);
        if (text.length() == 9) {
          text.setSpan(new StyleSpan(android.graphics.Typeface.BOLD), 0, 8, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        break;
      case PlayerWord.RESULT_HEADER :
        wordRow.setBackgroundColor(0x8FFFFFFF);
        playerWordItem.setText(playerWord.word);
        playerWordItem.setTypeface(Typeface.DEFAULT);
        playerWordItem.setGravity(Gravity.CENTER_HORIZONTAL);
        break;
      default :
        playerWordItem.setText("");
      break;
    }
    return returnView;
  }
}
