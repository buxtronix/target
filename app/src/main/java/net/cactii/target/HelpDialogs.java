package net.cactii.target;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.util.Log;
import android.view.LayoutInflater;

import androidx.core.content.pm.PackageInfoCompat;
import androidx.preference.PreferenceManager;

/** Help and changelog dialogs, shared by the game and new-game screens. */
public final class HelpDialogs {
  private HelpDialogs() {}

  public static void showHelp(final Activity activity) {
    new AlertDialog.Builder(activity)
        .setTitle("Target Help")
        .setIcon(R.drawable.about)
        .setView(LayoutInflater.from(activity).inflate(R.layout.aboutview, null))
        .setNeutralButton("Changes", (dialog, which) -> showChanges(activity))
        .setNegativeButton("Close", null)
        .show();
  }

  public static void showChanges(Activity activity) {
    new AlertDialog.Builder(activity)
        .setTitle("Changelog")
        .setIcon(R.drawable.about)
        .setView(LayoutInflater.from(activity).inflate(R.layout.changeview, null))
        .setNegativeButton("Close", null)
        .show();
  }

  /** Shows the changelog the first time a new version is run. */
  public static void showChangesIfNewVersion(Activity activity) {
    SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(activity);
    int currentVersion = versionCode(activity);
    if (preferences.getInt("currentversion", -1) != currentVersion) {
      preferences.edit().putInt("currentversion", currentVersion).apply();
      showChanges(activity);
    }
  }

  private static int versionCode(Context context) {
    try {
      return (int) PackageInfoCompat.getLongVersionCode(context.getPackageManager()
          .getPackageInfo(context.getPackageName(), 0));
    } catch (PackageManager.NameNotFoundException e) {
      Log.e("Target", "Package name not found", e);
      return -1;
    }
  }
}
