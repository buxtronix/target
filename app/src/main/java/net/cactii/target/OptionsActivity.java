package net.cactii.target;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceFragmentCompat;

public class OptionsActivity extends AppCompatActivity {

  @Override
  public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    if (savedInstanceState == null) {
      getSupportFragmentManager().beginTransaction()
          .replace(android.R.id.content, new OptionsFragment())
          .commit();
    }
    SystemBars.applyInsets(this);
  }

  public static class OptionsFragment extends PreferenceFragmentCompat {
    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
      setPreferencesFromResource(R.xml.preferences, rootKey);
      findPreference("dictpref").setOnPreferenceChangeListener((preference, newValue) -> {
        // Runs before the new value is saved, so reload once it has been.
        ContextCompat.getMainExecutor(preference.getContext()).execute(
            () -> WordEngine.get(preference.getContext()).reloadDictionary());
        return true;
      });
    }
  }
}
