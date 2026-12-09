package com.github.frimtec.android.pikettassist.ui.settings;

import static com.github.frimtec.android.pikettassist.state.ApplicationPreferences.CALENDAR_FILTER_ALL;
import static com.github.frimtec.android.pikettassist.state.ApplicationPreferences.PREF_KEY_AUTO_CONFIRM_TIME_MINUTES;
import static com.github.frimtec.android.pikettassist.state.ApplicationPreferences.PREF_KEY_BATTERY_WARN_LEVEL;
import static com.github.frimtec.android.pikettassist.state.ApplicationPreferences.PREF_KEY_LOW_SIGNAL_FILTER;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.app.LocaleManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.LocaleList;
import android.text.TextUtils;
import android.util.Log;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.Lifecycle;
import androidx.preference.DropDownPreference;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.Preference.SummaryProvider;
import androidx.preference.SeekBarPreference;

import com.github.frimtec.android.pikettassist.R;
import com.github.frimtec.android.pikettassist.domain.AlertConfirmMethod;
import com.github.frimtec.android.pikettassist.domain.Contact;
import com.github.frimtec.android.pikettassist.domain.CustomStateCards;
import com.github.frimtec.android.pikettassist.service.OperationsCenterContactService;
import com.github.frimtec.android.pikettassist.service.dao.CalendarDao;
import com.github.frimtec.android.pikettassist.service.dao.ContactRepository;
import com.github.frimtec.android.pikettassist.service.system.SignalStrengthService;
import com.github.frimtec.android.pikettassist.state.ApplicationPreferences;
import com.github.frimtec.android.pikettassist.ui.common.BaseActivity;
import com.github.frimtec.android.securesmsproxyapi.utility.PhoneNumberType;
import com.takisoft.preferencex.EditTextPreference;
import com.takisoft.preferencex.PreferenceFragmentCompat;
import com.takisoft.preferencex.RingtonePreference;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SettingsActivity extends BaseActivity {

  private static final String EXTRA_CUSTOM_STATE_CARDS = "customStateCards";

  /**
   * Opens the settings directly on the list of the custom state cards. Back leaves the settings.
   */
  public static Intent customStateCardsIntent(Context context) {
    return new Intent(context, SettingsActivity.class).putExtra(EXTRA_CUSTOM_STATE_CARDS, true);
  }

  @Override
  protected void doOnCreate(Bundle savedInstanceState) {
    setContentView(R.layout.settings_activity);
    if (savedInstanceState == null) {
      boolean customStateCards = getIntent().getBooleanExtra(EXTRA_CUSTOM_STATE_CARDS, false);
      getSupportFragmentManager()
          .beginTransaction()
          .replace(R.id.settings, customStateCards ? new CustomStateCardsFragment() : new SettingsFragment())
          .commit();
    }
    ActionBar actionBar = getSupportActionBar();
    if (actionBar != null) {
      actionBar.setDisplayHomeAsUpEnabled(true);
    }
  }

  public static class SettingsFragment extends PreferenceFragmentCompat {

    private static final String TAG = "SettingsFragment";

    private static final int MAX_SUPPORTED_SIMS = 10;
    private static final String EXPORT_FILE_NAME = "passist-settings.json";

    private ActivityResultLauncher<String> exportLauncher;
    private ActivityResultLauncher<String[]> importLauncher;

    @Override
    public void onCreate(Bundle savedInstanceState) {
      super.onCreate(savedInstanceState);
      exportLauncher = registerForActivityResult(new ActivityResultContracts.CreateDocument("application/json"), this::onExportResult);
      importLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onImportResult);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
      super.onViewCreated(view, savedInstanceState);
      requireActivity().addMenuProvider(new MenuProvider() {
        @Override
        public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
          menuInflater.inflate(R.menu.settings_menu, menu);
        }

        @Override
        public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
          int id = menuItem.getItemId();
          if (id == R.id.export_settings) {
            exportSettings();
            return true;
          } else //noinspection ConstantValue
            if (id == R.id.import_settings) {
            importLauncher.launch(new String[]{"application/json", "application/octet-stream"});
            return true;
          } else  {
            return false;
          }
        }
      }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
    }

    /**
     * The export contains the header values of the custom state cards (tokens) in plain text,
     * so it starts only after a confirmation if there are any.
     */
    private void exportSettings() {
      Context context = requireContext();
      if (!CustomStateCards.containsHeaders(ApplicationPreferences.instance().getCustomStateCards(context))) {
        exportLauncher.launch(EXPORT_FILE_NAME);
        return;
      }
      new AlertDialog.Builder(context)
          .setTitle(R.string.general_are_you_sure)
          .setMessage(R.string.pref_export_settings_headers_warning)
          .setPositiveButton(R.string.general_yes, (dialog, which) -> exportLauncher.launch(EXPORT_FILE_NAME))
          .setNegativeButton(R.string.general_no, null)
          .show();
    }

    private void onExportResult(Uri uri) {
      if (uri != null) {
        Context context = requireContext();
        try (OutputStream outputStream = context.getContentResolver().openOutputStream(uri, "wt")) {
          if (ApplicationPreferences.instance().exportSettings(context, outputStream)) {
            Toast.makeText(getContext(), R.string.pref_export_settings_success, Toast.LENGTH_SHORT).show();
          } else {
            Toast.makeText(getContext(), R.string.pref_export_settings_failed, Toast.LENGTH_SHORT).show();
          }
        } catch (IOException e) {
          Log.e(TAG, "Error opening output stream", e);
          Toast.makeText(getContext(), R.string.pref_export_settings_failed, Toast.LENGTH_SHORT).show();
        }
      }
    }

    private void onImportResult(Uri uri) {
      if (uri != null) {
        new AlertDialog.Builder(getContext())
            .setTitle(R.string.general_are_you_sure)
            .setMessage(R.string.pref_import_settings_are_you_sure)
            .setPositiveButton(R.string.general_yes, (dialog, which) -> {
              Context context = requireContext();
              try (InputStream inputStream = context.getContentResolver().openInputStream(uri)) {
                if (ApplicationPreferences.instance().importSettings(context, inputStream)) {
                  Toast.makeText(getContext(), R.string.pref_import_settings_success, Toast.LENGTH_SHORT).show();
                  FragmentActivity activity = requireActivity();
                  Intent intent = activity.getIntent();
                  activity.finish();
                  startActivity(intent);
                } else {
                  Toast.makeText(getContext(), R.string.pref_import_settings_failed, Toast.LENGTH_SHORT).show();
                }
              } catch (IOException e) {
                Log.e(TAG, "Error opening input stream", e);
                Toast.makeText(getContext(), R.string.pref_import_settings_failed, Toast.LENGTH_SHORT).show();
              }
            })
            .setNegativeButton(R.string.general_no, null)
            .show();
      }
    }

    @SuppressLint("DefaultLocale")
    @Override
    public void onCreatePreferencesFix(@Nullable Bundle savedInstanceState, String rootKey) {
      setPreferencesFromResource(R.xml.root_preferences, rootKey);
      Context context = getContext();

      if (context == null) {
        Log.e(TAG, "Context was null");
        return;
      }

      ContactPreference contactPreference = findPreference("alarm_operations_center_contact");
      if (contactPreference != null) {
        contactPreference.initLauncher(this);
      }

      RingtonePreference alarmRingTone = findPreference("alarm_ring_tone");
      if (alarmRingTone != null) {
        alarmRingTone.setSummaryProvider(
            (SummaryProvider<RingtonePreference>) preference ->
                preference.getRingtone() == null ? getString(R.string.preferences_alarm_ringtone_default) : preference.getRingtoneTitle());
      }
      DropDownPreference alertConfirmMethod = findPreference("alert_confirm_method");
      if (alertConfirmMethod != null) {
        makeAlertConfirmMethodDependentPreferencesVisible(alertConfirmMethod.getValue());
        alertConfirmMethod.setOnPreferenceChangeListener(
            (preference, newValue) -> {
              makeAlertConfirmMethodDependentPreferencesVisible(String.valueOf(newValue));
              return true;
            });
        //noinspection unchecked
        final SummaryProvider<DropDownPreference> defaultSummaryProvider = alertConfirmMethod.getSummaryProvider();
        alertConfirmMethod.setSummaryProvider(
            (SummaryProvider<DropDownPreference>) preference -> {
              String summary = String.valueOf(defaultSummaryProvider != null ? defaultSummaryProvider.provideSummary(alertConfirmMethod) : "");
              String value = preference.getValue();
              Contact contact = new OperationsCenterContactService(context).getOperationsCenterContact();
              if (!TextUtils.isEmpty(value) && AlertConfirmMethod.valueOf(value).isSms() && contact.valid()) {
                ContactRepository contactRepository = ContactRepository.create(context);
                if (contactRepository.getShortCodesFromContact(contact).stream().anyMatch(number -> !PhoneNumberType.fromNumber(number, context).isSendSupport())) {
                  summary = summary + " / " + getString(R.string.pref_summary_send_confirm_sms);
                }
              }
              return summary;
            });
      }

      EditTextPreference proPostTimeSeconds = findPreference("pre_post_run_time_seconds");
      if (proPostTimeSeconds != null) {
        proPostTimeSeconds.setSummaryProvider(
            (SummaryProvider<EditTextPreference>) preference -> {
              String value = preference.getText();
              return value + " " + getString("1".equals(value) ? R.string.units_second : R.string.units_seconds);
            });
      }

      SeekBarPreference batteryWarnLevel = findPreference(PREF_KEY_BATTERY_WARN_LEVEL);
      if (batteryWarnLevel != null) {
        batteryWarnLevel.setMin(10);
        batteryWarnLevel.setMax(50);
        batteryWarnLevel.setOnPreferenceChangeListener((preference, newValue) -> {
          ((SeekBarPreference) preference).setValue((int) newValue);
          return true;
        });
        batteryWarnLevel.setSummaryProvider(
            (SummaryProvider<SeekBarPreference>) preference -> String.format("%d%%", preference.getValue()));
      }

      SeekBarPreference lowSignalFilterTime = findPreference(PREF_KEY_LOW_SIGNAL_FILTER);
      if (lowSignalFilterTime != null) {
        lowSignalFilterTime.setMin(ApplicationPreferences.LOW_SIGNAL_FILTER_PREFERENCE.getMinIndex());
        lowSignalFilterTime.setMax(ApplicationPreferences.LOW_SIGNAL_FILTER_PREFERENCE.getMaxIndex());
        lowSignalFilterTime.setOnPreferenceChangeListener((preference, newValue) -> {
          ((SeekBarPreference) preference).setValue((int) newValue);
          return true;
        });
        lowSignalFilterTime.setSummaryProvider(
            (SummaryProvider<SeekBarPreference>) preference -> {
              int value = preference.getValue();
              return value == 0 ? getString(R.string.state_off) : ApplicationPreferences.instance().convertLowSignalFilerToSeconds(value) + " " + getString(R.string.general_seconds);
            });
      }

      SeekBarPreference autoConfirmTime = findPreference(PREF_KEY_AUTO_CONFIRM_TIME_MINUTES);
      if (autoConfirmTime != null) {
        autoConfirmTime.setMin(0);
        autoConfirmTime.setMax(15);
        autoConfirmTime.setOnPreferenceChangeListener((preference, newValue) -> {
          ((SeekBarPreference) preference).setValue((int) newValue);
          return true;
        });
        autoConfirmTime.setSummaryProvider(
            (SummaryProvider<SeekBarPreference>) preference -> {
              int value = preference.getValue();
              return value == 0 ? getString(R.string.state_off) : String.format("%d", preference.getValue()) + " " + getString(R.string.units_minutes);
            });
      }

      Preference testAlarmGroup = findPreference("test_alarm_group");
      if (testAlarmGroup != null) {
        testAlarmGroup.setSummaryProvider(
            (SummaryProvider<Preference>) preference ->
                enabledOrDisabled(ApplicationPreferences.instance().getTestAlarmEnabled(preference.getContext()))
        );
      }

      Preference customStateCardsGroup = findPreference("custom_state_cards_group");
      if (customStateCardsGroup != null) {
        customStateCardsGroup.setSummaryProvider(
            (SummaryProvider<Preference>) preference -> getString(
                R.string.custom_state_cards_summary,
                ApplicationPreferences.instance().getCustomStateCards(preference.getContext()).size(),
                CustomStateCards.MAX_CARDS
            )
        );
      }

      Preference dayNightProfileGroup = findPreference("day_night_profile_group");
      if (dayNightProfileGroup != null) {
        dayNightProfileGroup.setSummaryProvider(
            (SummaryProvider<Preference>) preference ->
                enabledOrDisabled(
                    ApplicationPreferences.instance().getManageVolumeEnabled(preference.getContext()) ||
                        ApplicationPreferences.instance().getBatterySaferAtNightEnabled(preference.getContext())

                )
        );

        ListPreference calendarSelection = findPreference("calendar_selection");
        if (calendarSelection != null) {
          List<CharSequence> entries = new ArrayList<>();
          List<CharSequence> entriesValues = new ArrayList<>();
          entries.add(getString(R.string.preferences_calendar_all));
          entriesValues.add(CALENDAR_FILTER_ALL);
          new CalendarDao(context).all().forEach(calendar -> {
            entries.add(calendar.name());
            entriesValues.add(String.valueOf(calendar.id()));
          });
          calendarSelection.setEntries(entries.toArray(new CharSequence[]{}));
          calendarSelection.setEntryValues(entriesValues.toArray(new CharSequence[]{}));
          calendarSelection.setDefaultValue(CALENDAR_FILTER_ALL);
        }

        ListPreference superviseSignalStrengthSubscription = findPreference("supervise_signal_strength_subscription");
        if (superviseSignalStrengthSubscription != null) {
          List<CharSequence> entries = new ArrayList<>();
          List<CharSequence> entriesValues = new ArrayList<>();

          // Subscription are mostly counted starting from 1 therefor lets check for one more
          for (int i = 0; i < MAX_SUPPORTED_SIMS + 1; i++) {
            SignalStrengthService signalStrengthService = new SignalStrengthService(context, i);
            String networkOperatorName = signalStrengthService.getNetworkOperatorName();
            if (networkOperatorName != null) {
              entriesValues.add(String.valueOf(i));
              entries.add(String.format(Locale.getDefault(), "%s %d: %s", getString(R.string.subscription), i, networkOperatorName));
            } else {
              Log.d(TAG, "No phone manager for subscriptionId " + i);
            }
          }
          superviseSignalStrengthSubscription.setEntries(entries.toArray(new CharSequence[]{}));
          superviseSignalStrengthSubscription.setEntryValues(entriesValues.toArray(new CharSequence[]{}));
          superviseSignalStrengthSubscription.setDefaultValue(getString(R.string.pref_default_supervise_signal_strength_subscription));
          if (entries.size() < 2) {
            superviseSignalStrengthSubscription.setVisible(false);
          }
          if (entries.size() == 1) {
            int subscriptionId = Integer.parseInt(String.valueOf(entriesValues.get(0)));
            ApplicationPreferences.instance().setSuperviseSignalStrengthSubscription(
                context,
                subscriptionId
            );
            Log.d(TAG, "Setting rest to one and only subscriptionId: " + subscriptionId);
          }
        }
      }
      if (Build.VERSION.SDK_INT >= 33) {
        ListPreference appLanguage = findPreference("app_language");
        if (appLanguage != null) {
          appLanguage.setVisible(true);
          LocaleManager localeManager = context.getSystemService(LocaleManager.class);
          String currentAppLocales = localeManager.getApplicationLocales().toLanguageTags();
          appLanguage.setValue(currentAppLocales.split("-")[0]);

          appLanguage.setOnPreferenceChangeListener(
              (preference, newValue) -> {
                localeManager.setApplicationLocales(
                    LocaleList.forLanguageTags(newValue.toString())
                );
                return true;
              });
        }
      }

      ListPreference appTheme = findPreference("app_theme");
      if (appTheme != null) {
        appTheme.setOnPreferenceChangeListener(
            (preference, newValue) -> {
              AppCompatDelegate.setDefaultNightMode(Integer.parseInt(String.valueOf(newValue)));
              return true;
            });
      }
    }

    private void makeAlertConfirmMethodDependentPreferencesVisible(String alertConfirmMethodValue) {
      EditTextPreference dependentStatic = findPreference("sms_confirm_text");
      EditTextPreference dependentDynamic = findPreference("sms_confirm_pattern");
      try {
        AlertConfirmMethod alertConfirmMethod = AlertConfirmMethod.valueOf(alertConfirmMethodValue);
        if (dependentStatic != null && dependentDynamic != null) {
          switch (alertConfirmMethod) {
            case NO_ACKNOWLEDGE -> {
              dependentStatic.setVisible(false);
              dependentDynamic.setVisible(false);
            }
            case SMS_STATIC_TEXT -> {
              dependentStatic.setVisible(true);
              dependentDynamic.setVisible(false);
            }
            case SMS_DYNAMIC_TEXT -> {
              dependentStatic.setVisible(false);
              dependentDynamic.setVisible(true);
            }
          }
        }
      } catch (IllegalArgumentException e) {
        Log.e(TAG, "Unknown alert confirm method: " + alertConfirmMethodValue, e);
      }
    }

    private String enabledOrDisabled(boolean flag) {
      return getString(flag ? R.string.general_enabled : R.string.general_disabled);
    }
  }
}