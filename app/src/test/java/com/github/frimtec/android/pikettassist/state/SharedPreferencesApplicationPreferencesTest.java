package com.github.frimtec.android.pikettassist.state;

import static com.github.frimtec.android.pikettassist.state.ApplicationPreferences.PREF_KEY_ALERT_CONFIRM_METHOD;
import static com.github.frimtec.android.pikettassist.state.ApplicationPreferences.PREF_KEY_BATTERY_SAFER_AT_NIGHT;
import static com.github.frimtec.android.pikettassist.state.ApplicationPreferences.PREF_KEY_CUSTOM_STATE_CARDS;
import static com.github.frimtec.android.pikettassist.state.ApplicationPreferences.PREF_KEY_LOW_SIGNAL_FILTER;
import static com.github.frimtec.android.pikettassist.state.ApplicationPreferences.PREF_KEY_SEND_CONFIRM_SMS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import com.github.frimtec.android.pikettassist.domain.CardIcon;
import com.github.frimtec.android.pikettassist.domain.CardState;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard;
import com.github.frimtec.android.pikettassist.domain.CustomStateCards;
import com.github.frimtec.android.pikettassist.domain.RuleOperator;
import com.github.frimtec.android.pikettassist.util.GsonHelper;
import com.google.gson.reflect.TypeToken;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

class SharedPreferencesApplicationPreferencesTest {

  private SharedPreferencesApplicationPreferences preferences;
  private Context context;
  private SharedPreferences sharedPreferences;
  private SharedPreferences.Editor editor;

  @BeforeEach
  void setUp() {
    preferences = SharedPreferencesApplicationPreferences.INSTANCE;
    context = mock(Context.class);
    sharedPreferences = mock(SharedPreferences.class);
    editor = mock(SharedPreferences.Editor.class);

    when(sharedPreferences.edit()).thenReturn(editor);
    when(editor.putBoolean(anyString(), anyBoolean())).thenReturn(editor);
    when(editor.putInt(anyString(), anyInt())).thenReturn(editor);
    when(editor.putLong(anyString(), anyLong())).thenReturn(editor);
    when(editor.putString(anyString(), anyString())).thenReturn(editor);
    when(editor.putStringSet(anyString(), anySet())).thenReturn(editor);
    when(editor.putFloat(anyString(), anyFloat())).thenReturn(editor);
    when(editor.commit()).thenReturn(true);
  }

  @Test
  @SuppressWarnings({"unchecked", "rawtypes"})
  void exportSettings() {
    Map<String, Object> allEntries = new HashMap<>();
    allEntries.put(PREF_KEY_ALERT_CONFIRM_METHOD, "value1");
    allEntries.put(PREF_KEY_SEND_CONFIRM_SMS, true);
    allEntries.put(PREF_KEY_LOW_SIGNAL_FILTER, 123);
    allEntries.put("unknown_key", "unknown_value");
    when(sharedPreferences.getAll()).thenReturn((Map) allEntries);

    ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

    try (MockedStatic<PreferenceManager> preferenceManagerMockedStatic = mockStatic(PreferenceManager.class)) {
      preferenceManagerMockedStatic.when(() -> PreferenceManager.getDefaultSharedPreferences(context)).thenReturn(sharedPreferences);

      boolean result = preferences.exportSettings(context, outputStream);

      assertThat(result).isTrue();
      String json = outputStream.toString(StandardCharsets.UTF_8);
      assertThat(json).contains("\"" + PREF_KEY_ALERT_CONFIRM_METHOD + "\": \"value1\"");
      assertThat(json).contains("\"" + PREF_KEY_SEND_CONFIRM_SMS + "\": true");
      assertThat(json).contains("\"" + PREF_KEY_LOW_SIGNAL_FILTER + "\": 123");
      assertThat(json).doesNotContain("unknown_key", "unknown_value");
    }
  }

  @Test
  void importSettings() {
    String json = "{\"" + PREF_KEY_ALERT_CONFIRM_METHOD + "\": \"value1\", \"" +
        PREF_KEY_SEND_CONFIRM_SMS + "\": true, \"" +
        PREF_KEY_LOW_SIGNAL_FILTER + "\": 123, \"" +
        PREF_KEY_BATTERY_SAFER_AT_NIGHT + "\": [\"s1\", \"s2\"]}";
    ByteArrayInputStream inputStream = new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8));

    try (MockedStatic<PreferenceManager> preferenceManagerMockedStatic = mockStatic(PreferenceManager.class)) {
      preferenceManagerMockedStatic.when(() -> PreferenceManager.getDefaultSharedPreferences(context)).thenReturn(sharedPreferences);

      boolean result = preferences.importSettings(context, inputStream);

      assertThat(result).isTrue();
      verify(editor).putString(PREF_KEY_ALERT_CONFIRM_METHOD, "value1");
      verify(editor).putBoolean(PREF_KEY_SEND_CONFIRM_SMS, true);
      verify(editor).putInt(PREF_KEY_LOW_SIGNAL_FILTER, 123);
      verify(editor).putStringSet(PREF_KEY_BATTERY_SAFER_AT_NIGHT, Set.of("s1", "s2"));
      verify(editor).commit();
      verifyNoMoreInteractions(editor);
    }
  }

  @Test
  void importSettingsWithFloat() {
    String json = "{\"" + PREF_KEY_LOW_SIGNAL_FILTER + "\": 12.5}";
    ByteArrayInputStream inputStream = new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8));

    try (MockedStatic<PreferenceManager> preferenceManagerMockedStatic = mockStatic(PreferenceManager.class)) {
      preferenceManagerMockedStatic.when(() -> PreferenceManager.getDefaultSharedPreferences(context)).thenReturn(sharedPreferences);

      boolean result = preferences.importSettings(context, inputStream);

      assertThat(result).isTrue();
      verify(editor).putFloat(PREF_KEY_LOW_SIGNAL_FILTER, 12.5f);
      verify(editor).commit();
    }
  }

  @Test
  @SuppressWarnings({"unchecked", "rawtypes"})
  void exportSettingsContainsCustomStateCards() {
    String document = CustomStateCards.toJson(List.of(customStateCard("id-1")));
    Map<String, Object> allEntries = new HashMap<>();
    allEntries.put(PREF_KEY_CUSTOM_STATE_CARDS, document);
    when(sharedPreferences.getAll()).thenReturn((Map) allEntries);
    ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

    try (MockedStatic<PreferenceManager> preferenceManagerMockedStatic = mockStatic(PreferenceManager.class)) {
      preferenceManagerMockedStatic.when(() -> PreferenceManager.getDefaultSharedPreferences(context)).thenReturn(sharedPreferences);

      boolean result = preferences.exportSettings(context, outputStream);

      assertThat(result).isTrue();
      Map<String, Object> exported = GsonHelper.GSON.fromJson(
          outputStream.toString(StandardCharsets.UTF_8),
          new TypeToken<Map<String, Object>>() {
          }.getType()
      );
      assertThat(exported).containsOnlyKeys(PREF_KEY_CUSTOM_STATE_CARDS);
      assertThat(CustomStateCards.parse((String) exported.get(PREF_KEY_CUSTOM_STATE_CARDS))).containsExactly(customStateCard("id-1"));
    }
  }

  @Test
  void importSettingsWithCustomStateCards() {
    String document = CustomStateCards.toJson(List.of(customStateCard("id-1")));
    Map<String, Object> allEntries = new HashMap<>();
    allEntries.put(PREF_KEY_CUSTOM_STATE_CARDS, document);
    String json = GsonHelper.GSON.toJson(allEntries);
    ByteArrayInputStream inputStream = new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8));

    try (MockedStatic<PreferenceManager> preferenceManagerMockedStatic = mockStatic(PreferenceManager.class)) {
      preferenceManagerMockedStatic.when(() -> PreferenceManager.getDefaultSharedPreferences(context)).thenReturn(sharedPreferences);

      boolean result = preferences.importSettings(context, inputStream);

      assertThat(result).isTrue();
      ArgumentCaptor<String> value = ArgumentCaptor.forClass(String.class);
      verify(editor).putString(eq(PREF_KEY_CUSTOM_STATE_CARDS), value.capture());
      verify(editor).commit();
      verifyNoMoreInteractions(editor);
      assertThat(CustomStateCards.parse(value.getValue())).containsExactly(customStateCard("id-1"));
    }
  }

  @Test
  void getCustomStateCards() {
    String document = CustomStateCards.toJson(List.of(customStateCard("id-1"), customStateCard("id-2")));
    when(sharedPreferences.getString(PREF_KEY_CUSTOM_STATE_CARDS, "")).thenReturn(document);

    try (MockedStatic<PreferenceManager> preferenceManagerMockedStatic = mockStatic(PreferenceManager.class)) {
      preferenceManagerMockedStatic.when(() -> PreferenceManager.getDefaultSharedPreferences(context)).thenReturn(sharedPreferences);

      List<CustomStateCard> cards = preferences.getCustomStateCards(context);

      assertThat(cards).containsExactly(customStateCard("id-1"), customStateCard("id-2"));
    }
  }

  @Test
  void getCustomStateCardsWithoutKey() {
    when(sharedPreferences.getString(PREF_KEY_CUSTOM_STATE_CARDS, "")).thenReturn("");

    try (MockedStatic<PreferenceManager> preferenceManagerMockedStatic = mockStatic(PreferenceManager.class)) {
      preferenceManagerMockedStatic.when(() -> PreferenceManager.getDefaultSharedPreferences(context)).thenReturn(sharedPreferences);

      assertThat(preferences.getCustomStateCards(context)).isEmpty();
    }
  }

  @Test
  void setCustomStateCards() {
    try (MockedStatic<PreferenceManager> preferenceManagerMockedStatic = mockStatic(PreferenceManager.class)) {
      preferenceManagerMockedStatic.when(() -> PreferenceManager.getDefaultSharedPreferences(context)).thenReturn(sharedPreferences);

      preferences.setCustomStateCards(context, List.of(customStateCard("id-1")));

      ArgumentCaptor<String> value = ArgumentCaptor.forClass(String.class);
      verify(editor).putString(eq(PREF_KEY_CUSTOM_STATE_CARDS), value.capture());
      verify(editor).apply();
      assertThat(CustomStateCards.parse(value.getValue())).containsExactly(customStateCard("id-1"));
    }
  }

  private static CustomStateCard customStateCard(String id) {
    return new CustomStateCard(
        id,
        "Monitoring",
        "",
        "{value}",
        CardIcon.SERVER,
        true,
        false,
        "https://monitoring.example.org/api/v1/summary",
        List.of(new CustomStateCard.Header("Authorization", "Bearer token")),
        10,
        60,
        "incidents.open",
        "{value} open",
        "",
        "{value}",
        List.of(new CustomStateCard.Rule("status", RuleOperator.EQUALS, "UP", CardState.GREEN)),
        CardState.OFF,
        CardState.RED,
        "",
        "https://monitoring.example.org"
    );
  }

  @Test
  void importSettingsEmpty() {
    String json = "null";
    ByteArrayInputStream inputStream = new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8));

    boolean result = preferences.importSettings(context, inputStream);

    assertThat(result).isFalse();
  }
}
