package net.cactii.target;

import android.app.Activity;
import android.graphics.Insets;
import android.os.Build;
import android.view.View;
import android.view.WindowInsets;

/**
 * From Android 15 (API 35) apps always draw behind the status and navigation
 * bars. This pads the activity content so nothing ends up hidden underneath them.
 */
public final class SystemBars {
  private SystemBars() {}

  public static void applyInsets(Activity activity) {
    if (Build.VERSION.SDK_INT < 35)
      return; // Older versions lay content out between the bars already.
    View content = activity.findViewById(android.R.id.content);
    content.setOnApplyWindowInsetsListener((v, insets) -> {
      Insets bars = insets.getInsets(
          WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
      v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
      return WindowInsets.CONSUMED;
    });
    content.requestApplyInsets();
  }
}
