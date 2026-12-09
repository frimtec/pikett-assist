package com.github.frimtec.android.pikettassist.state;

import android.content.Context;

import com.github.frimtec.android.pikettassist.domain.AlertConfirmMethod;
import com.github.frimtec.android.pikettassist.domain.ContactReference;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard;
import com.github.frimtec.android.pikettassist.domain.TestAlarmContext;

import java.io.InputStream;
import java.io.OutputStream;
import java.time.Duration;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;

public interface ApplicationPreferences {

  String PREF_KEY_ALERT_CONFIRM_METHOD = "alert_confirm_method";
  String PREF_KEY_SEND_CONFIRM_SMS = "send_confirm_sms";
  String PREF_KEY_LOW_SIGNAL_FILTER = "low_signal_filter_nl";
  int PREF_KEY_LOW_SIGNAL_FILTER_TO_SECONDS_FACTOR = 15;
  String CALENDAR_FILTER_ALL = "-1";
  String PREF_KEY_BATTERY_SAFER_AT_NIGHT = "battery_safer_at_night";
  String PREF_KEY_BATTERY_WARN_LEVEL = "battery_warn_level";
  String PREF_KEY_AUTO_CONFIRM_TIME_MINUTES = "auto_confirm_time_minutes";
  String PREF_KEY_CUSTOM_STATE_CARDS = "custom_state_cards";

  @SuppressWarnings("PointlessArithmeticExpression")
  NonLinearNumericSeries LOW_SIGNAL_FILTER_PREFERENCE = new NonLinearNumericSeries(new int[]{
      0 * PREF_KEY_LOW_SIGNAL_FILTER_TO_SECONDS_FACTOR,
      1 * PREF_KEY_LOW_SIGNAL_FILTER_TO_SECONDS_FACTOR,
      2 * PREF_KEY_LOW_SIGNAL_FILTER_TO_SECONDS_FACTOR,
      3 * PREF_KEY_LOW_SIGNAL_FILTER_TO_SECONDS_FACTOR,
      4 * PREF_KEY_LOW_SIGNAL_FILTER_TO_SECONDS_FACTOR,
      6 * PREF_KEY_LOW_SIGNAL_FILTER_TO_SECONDS_FACTOR,
      8 * PREF_KEY_LOW_SIGNAL_FILTER_TO_SECONDS_FACTOR,
      10 * PREF_KEY_LOW_SIGNAL_FILTER_TO_SECONDS_FACTOR,
      12 * PREF_KEY_LOW_SIGNAL_FILTER_TO_SECONDS_FACTOR,
      16 * PREF_KEY_LOW_SIGNAL_FILTER_TO_SECONDS_FACTOR,
      20 * PREF_KEY_LOW_SIGNAL_FILTER_TO_SECONDS_FACTOR,
      24 * PREF_KEY_LOW_SIGNAL_FILTER_TO_SECONDS_FACTOR,
      28 * PREF_KEY_LOW_SIGNAL_FILTER_TO_SECONDS_FACTOR,
      40 * PREF_KEY_LOW_SIGNAL_FILTER_TO_SECONDS_FACTOR
  });

  /**
   * @noinspection SameReturnValue
   */
  static ApplicationPreferences instance() {
    return SharedPreferencesApplicationPreferences.INSTANCE;
  }

  String getCalendarEventPikettTitlePattern(Context context);

  boolean getPartnerExtractionEnabled(Context context);

  String getPartnerSearchExtractPattern(Context context);

  String getCalendarSelection(Context context);

  Duration getPrePostRunTime(Context context);

  ContactReference getOperationsCenterContactReference(Context context);

  void setOperationsCenterContactReference(Context context, ContactReference contactReference);

  String getSmsTestMessagePattern(Context context);

  String getMetaSmsMessagePattern(Context context);

  AlertConfirmMethod getAlertConfirmMethod(Context context);

  String getSmsConfirmText(Context context);

  String getSmsConfirmPattern(Context context);

  boolean getSuperviseSignalStrength(Context context);

  int getSuperviseSignalStrengthMinLevel(Context context);

  int getSuperviseSignalStrengthSubscription(Context context);

  void setSuperviseSignalStrengthSubscription(Context context, int subscriptionId);

  void setSuperviseSignalStrength(Context context, boolean supervise);

  boolean getNotifyLowSignal(Context context);

  int getLowSignalFilterSeconds(Context context);

  int convertLowSignalFilerToSeconds(int filterValue);

  boolean getSuperviseBatteryLevel(Context context);

  void setSuperviseBatteryLevel(Context context, boolean supervise);

  int getBatteryWarnLevel(Context context);

  boolean getTestAlarmEnabled(Context context);

  String getAlarmRingTone(Context context);

  String getTestAlarmRingTone(Context context);

  Set<TestAlarmContext> getSupervisedTestAlarms(Context context);

  String getTestAlarmCheckTime(Context context);

  Set<String> getTestAlarmCheckWeekdays(Context context);

  int getTestAlarmAcceptTimeWindowMinutes(Context context);

  int getAppTheme(Context context);

  void setSuperviseTestContexts(Context context, Set<TestAlarmContext> values);

  boolean getManageVolumeEnabled(Context context);

  boolean getBatterySaferAtNightEnabled(Context context);

  int getOnCallVolume(Context context, LocalTime currentTime);

  boolean isDayProfile(Context context, LocalTime currentTime);

  Set<Integer> getExpandedAlertLogGroups(Context context);

  void setExpandedAlertLogGroups(Context context, Set<Integer> values);

  Set<YearMonth> getExpandedShiftGroups(Context context);

  void setExpandedShiftGroups(Context context, Set<YearMonth> values);

  Set<Boolean> getExpandedTestAlertGroups(Context context);

  void setExpandedTestAlertGroups(Context context, Set<Boolean> values);

  boolean isTestAlarmStatesExpanded(Context context);

  void setTestAlarmStatesExpanded(Context context, boolean values);

  Duration getAutoConfirmTime(Context context);

  /**
   * @return the custom state card definitions in display order, empty if there are none
   */
  List<CustomStateCard> getCustomStateCards(Context context);

  void setCustomStateCards(Context context, List<CustomStateCard> cards);

  boolean exportSettings(Context context, OutputStream outputStream);
  boolean importSettings(Context context, InputStream inputStream);
}
