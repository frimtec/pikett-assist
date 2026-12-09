package com.github.frimtec.android.pikettassist.ui.settings;

import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.MAX_HEADERS;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.MAX_RULES;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.REFRESH_SECONDS_MAX;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.REFRESH_SECONDS_MIN;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.TIMEOUT_SECONDS_MAX;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.TIMEOUT_SECONDS_MIN;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.core.view.MenuProvider;

import com.github.frimtec.android.pikettassist.PAssistApplication;
import com.github.frimtec.android.pikettassist.R;
import com.github.frimtec.android.pikettassist.domain.CardIcon;
import com.github.frimtec.android.pikettassist.domain.CardState;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard.Header;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard.Rule;
import com.github.frimtec.android.pikettassist.domain.CustomStateCardResult;
import com.github.frimtec.android.pikettassist.domain.CustomStateCards;
import com.github.frimtec.android.pikettassist.domain.RuleOperator;
import com.github.frimtec.android.pikettassist.service.customstate.CardFetcher;
import com.github.frimtec.android.pikettassist.service.customstate.CustomStateCardService;
import com.github.frimtec.android.pikettassist.service.customstate.CustomStateCardValidator;
import com.github.frimtec.android.pikettassist.service.customstate.CustomStateCardValidator.Field;
import com.github.frimtec.android.pikettassist.service.customstate.CustomStateCardValidator.Reason;
import com.github.frimtec.android.pikettassist.service.customstate.CustomStateCardValidator.Violation;
import com.github.frimtec.android.pikettassist.state.ApplicationPreferences;
import com.github.frimtec.android.pikettassist.ui.common.BaseActivity;
import com.github.frimtec.android.pikettassist.ui.common.CardIcons;
import com.github.frimtec.android.pikettassist.ui.common.EdgeToEdgeHelper;
import com.github.frimtec.android.pikettassist.util.GsonHelper;
import com.google.android.material.textfield.TextInputLayout;
import com.google.gson.JsonParseException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Editor for one custom state card definition. The card is written to the preferences on save only.
 * The form logic is in {@link CustomStateCardForm}.
 */
public class CustomStateCardEditActivity extends BaseActivity {

  private static final String EXTRA_CARD_ID = "card_id";
  private static final String EXTRA_TEMPLATE = "template";
  private static final String EXTRA_SETUP_NOTES = "setup_notes";
  /**
   * The icon spinner measured with wrap_content is too narrow to show labels like "Service" in full.
   */
  private static final float ICON_SPINNER_WIDTH_FACTOR = 1.2f;
  /**
   * Material opacity of disabled content.
   */
  private static final float DISABLED_ALPHA = 0.38f;
  private static final String STATE_FORM = "form";
  private static final String STATE_SETUP_NOTES_DISMISSED = "setup_notes_dismissed";

  private final CustomStateCardValidator validator = new CustomStateCardValidator();
  private final ExecutorService testExecutor = Executors.newCachedThreadPool();
  private final List<HeaderRow> headerRows = new ArrayList<>();
  private final List<RuleRow> ruleRows = new ArrayList<>();

  private CustomStateCardService service;
  /**
   * The form as it was opened, to detect unsaved changes. Null if the activity finishes right away.
   */
  private CustomStateCardForm initialForm;
  private boolean setupNotesDismissed;

  private TextInputLayout title;
  private Choice<CardIcon> icon;
  private CompoundButton enabled;
  private CompoundButton onCallOnly;
  private TextInputLayout url;
  private ViewGroup headers;
  private Button addHeader;
  private TextInputLayout timeoutSeconds;
  private TextInputLayout refreshSeconds;
  private TextInputLayout titlePath;
  private TextInputLayout titleFormat;
  private TextInputLayout valuePath;
  private TextInputLayout valueFormat;
  private TextInputLayout detailPath;
  private TextInputLayout detailFormat;
  private ViewGroup rules;
  private Button addRule;
  private Choice<CardState> defaultState;
  private Choice<CardState> errorState;
  private TextInputLayout linkPath;
  private TextInputLayout linkUrl;

  /**
   * Token of the test request whose result is shown. Null if none is running or it was cancelled.
   */
  private Object runningTest;
  private AlertDialog testDialog;

  public static Intent newCardIntent(Context context) {
    return new Intent(context, CustomStateCardEditActivity.class);
  }

  public static Intent editIntent(Context context, String cardId) {
    return newCardIntent(context).putExtra(EXTRA_CARD_ID, cardId);
  }

  /**
   * Opens the editor for a new card prefilled with a catalog template. Nothing is saved before the user saves.
   *
   * @param template   the card parsed from the template, with the id of the new card
   * @param setupNotes notes of the template on what to adapt, shown above the form. May be empty.
   */
  public static Intent templateIntent(Context context, CustomStateCard template, String setupNotes) {
    return newCardIntent(context)
        .putExtra(EXTRA_TEMPLATE, CustomStateCards.toJson(List.of(template)))
        .putExtra(EXTRA_SETUP_NOTES, setupNotes);
  }

  @Override
  protected void doOnCreate(Bundle savedInstanceState) {
    setContentView(R.layout.custom_state_card_edit_activity);
    ActionBar actionBar = getSupportActionBar();
    if (actionBar != null) {
      actionBar.setDisplayHomeAsUpEnabled(true);
    }
    this.service = PAssistApplication.getCustomStateCardService();

    List<CustomStateCard> cards = ApplicationPreferences.instance().getCustomStateCards(this);
    String cardId = getIntent().getStringExtra(EXTRA_CARD_ID);
    CustomStateCardForm restoredForm = restoredForm(savedInstanceState);
    if (cardId != null) {
      Optional<CustomStateCard> card = CustomStateCardForm.find(cards, cardId);
      if (card.isEmpty()) {
        // deleted in the meantime
        finish();
        return;
      }
      this.initialForm = CustomStateCardForm.of(card.get());
    } else {
      if (!CustomStateCardForm.canAdd(cards)) {
        finish();
        return;
      }
      CustomStateCard template = template(getIntent());
      // the id of a new card must survive the recreation of the activity
      String id;
      if (restoredForm != null && !restoredForm.id().isEmpty()) {
        id = restoredForm.id();
      } else {
        id = template != null && !template.id().isEmpty() ? template.id() : UUID.randomUUID().toString();
      }
      // compared with the empty new card, so leaving an unsaved template asks to discard it
      this.initialForm = CustomStateCardForm.newCard(id);
      if (restoredForm == null && template != null) {
        restoredForm = CustomStateCardForm.ofTemplate(template, id);
      }
    }

    findViews();
    bind(restoredForm != null ? restoredForm : this.initialForm);
    this.setupNotesDismissed = savedInstanceState != null && savedInstanceState.getBoolean(STATE_SETUP_NOTES_DISMISSED);
    showSetupNotes(cardId == null ? getIntent().getStringExtra(EXTRA_SETUP_NOTES) : null);

    addMenuProvider(new MenuProvider() {
      @Override
      public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
        menuInflater.inflate(R.menu.custom_state_card_edit_menu, menu);
      }

      @Override
      public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
        int id = menuItem.getItemId();
        if (id == R.id.custom_state_card_save) {
          save();
          return true;
        } else if (id == R.id.custom_state_card_test) {
          test();
          return true;
        }
        return false;
      }
    });
    getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
      @Override
      public void handleOnBackPressed() {
        leave();
      }
    });
  }

  @Override
  protected void onPostCreate(@Nullable Bundle savedInstanceState) {
    super.onPostCreate(savedInstanceState);
    // replaces the handling of the base class: the fields must stay reachable above the keyboard
    EdgeToEdgeHelper.handleInsets(findViewById(android.R.id.content), true);
  }

  @Override
  protected void onSaveInstanceState(@NonNull Bundle outState) {
    super.onSaveInstanceState(outState);
    if (this.initialForm != null) {
      outState.putString(STATE_FORM, GsonHelper.GSON.toJson(readForm()));
    }
    outState.putBoolean(STATE_SETUP_NOTES_DISMISSED, this.setupNotesDismissed);
  }

  @Override
  protected void onDestroy() {
    this.runningTest = null;
    if (this.testDialog != null) {
      this.testDialog.dismiss();
    }
    this.testExecutor.shutdownNow();
    super.onDestroy();
  }

  @Override
  public boolean onSupportNavigateUp() {
    getOnBackPressedDispatcher().onBackPressed();
    return true;
  }

  private static CustomStateCardForm restoredForm(Bundle savedInstanceState) {
    String json = savedInstanceState != null ? savedInstanceState.getString(STATE_FORM) : null;
    if (json == null) {
      return null;
    }
    try {
      return GsonHelper.GSON.fromJson(json, CustomStateCardForm.class);
    } catch (JsonParseException e) {
      return null;
    }
  }

  /**
   * @return the template card of the intent, null if there is none or it can't be read
   */
  private static CustomStateCard template(Intent intent) {
    List<CustomStateCard> cards = CustomStateCards.parse(intent.getStringExtra(EXTRA_TEMPLATE));
    return cards.isEmpty() ? null : cards.get(0);
  }

  private void showSetupNotes(String setupNotes) {
    View banner = findViewById(R.id.card_edit_setup_notes);
    if (setupNotes == null || setupNotes.isBlank() || this.setupNotesDismissed) {
      banner.setVisibility(View.GONE);
      return;
    }
    TextView text = findViewById(R.id.card_edit_setup_notes_text);
    text.setText(setupNotes.trim());
    banner.setVisibility(View.VISIBLE);
    findViewById(R.id.card_edit_setup_notes_dismiss).setOnClickListener(v -> {
      this.setupNotesDismissed = true;
      banner.setVisibility(View.GONE);
    });
  }

  private void findViews() {
    this.title = findViewById(R.id.card_edit_title);
    Spinner iconSpinner = findViewById(R.id.card_edit_icon);
    List<CardIcon> icons = List.of(CardIcon.values());
    this.icon = new Choice<>(
        iconSpinner,
        icons,
        value -> getString(CustomStateCardLabels.icon(value)),
        icons.stream().mapToInt(CardIcons::drawable).toArray()
    );
    widenAfterFirstLayout(iconSpinner, ICON_SPINNER_WIDTH_FACTOR);
    this.enabled = findViewById(R.id.card_edit_enabled);
    this.onCallOnly = findViewById(R.id.card_edit_on_call_only);
    this.url = findViewById(R.id.card_edit_url);
    this.headers = findViewById(R.id.card_edit_headers);
    this.addHeader = findViewById(R.id.card_edit_add_header);
    this.timeoutSeconds = findViewById(R.id.card_edit_timeout_seconds);
    this.refreshSeconds = findViewById(R.id.card_edit_refresh_seconds);
    this.valuePath = findViewById(R.id.card_edit_value_path);
    this.valueFormat = findViewById(R.id.card_edit_value_format);
    this.detailPath = findViewById(R.id.card_edit_detail_path);
    this.detailFormat = findViewById(R.id.card_edit_detail_format);
    this.titlePath = findViewById(R.id.card_edit_title_path);
    this.titleFormat = findViewById(R.id.card_edit_title_format);
    this.rules = findViewById(R.id.card_edit_rules);
    this.addRule = findViewById(R.id.card_edit_add_rule);
    Spinner defaultStateSpinner = findViewById(R.id.card_edit_default_state);
    this.defaultState = stateChoice(defaultStateSpinner, List.of(CardState.values()));
    // green is not an error state
    Spinner errorStateSpinner = findViewById(R.id.card_edit_error_state);
    this.errorState = stateChoice(errorStateSpinner, List.of(CardState.OFF, CardState.YELLOW, CardState.RED));
    this.linkPath = findViewById(R.id.card_edit_link_path);
    this.linkUrl = findViewById(R.id.card_edit_link_url);

    this.addHeader.setOnClickListener(v -> {
      addHeaderRow(new Header("", "")).name.requestFocus();
      updateRowControls();
    });
    this.addRule.setOnClickListener(v -> {
      addRuleRow(CustomStateCardForm.newRule());
      updateRowControls();
    });
  }

  private Choice<CardState> stateChoice(Spinner spinner, List<CardState> states) {
    return new Choice<>(spinner, states, value -> getString(CustomStateCardLabels.state(value)), new int[0]);
  }

  private void bind(CustomStateCardForm form) {
    setText(this.title, form.title());
    this.icon.select(form.icon());
    this.enabled.setChecked(form.enabled());
    this.onCallOnly.setChecked(form.onCallOnly());
    setText(this.url, form.url());
    form.headers().forEach(this::addHeaderRow);
    setText(this.timeoutSeconds, form.timeoutSeconds());
    setText(this.refreshSeconds, form.refreshSeconds());
    setText(this.titlePath, form.titlePath());
    setText(this.titleFormat, form.titleFormat());
    setText(this.valuePath, form.valuePath());
    setText(this.valueFormat, form.valueFormat());
    setText(this.detailPath, form.detailPath());
    setText(this.detailFormat, form.detailFormat());
    form.rules().forEach(this::addRuleRow);
    this.defaultState.select(form.defaultState());
    this.errorState.select(form.errorState());
    setText(this.linkPath, form.linkPath());
    setText(this.linkUrl, form.linkUrl());
    updateRowControls();
  }

  private CustomStateCardForm readForm() {
    return new CustomStateCardForm(
        this.initialForm.id(),
        text(this.title),
        text(this.titlePath),
        text(this.titleFormat),
        this.icon.selected(),
        this.enabled.isChecked(),
        this.onCallOnly.isChecked(),
        text(this.url),
        this.headerRows.stream().map(HeaderRow::header).collect(Collectors.toList()),
        text(this.timeoutSeconds),
        text(this.refreshSeconds),
        text(this.valuePath),
        text(this.valueFormat),
        text(this.detailPath),
        text(this.detailFormat),
        this.ruleRows.stream().map(RuleRow::rule).collect(Collectors.toList()),
        this.defaultState.selected(),
        this.errorState.selected(),
        text(this.linkPath),
        text(this.linkUrl)
    );
  }

  private HeaderRow addHeaderRow(Header header) {
    View view = getLayoutInflater().inflate(R.layout.custom_state_card_edit_header_row, this.headers, false);
    TextInputLayout name = view.findViewById(R.id.card_edit_header_name);
    TextInputLayout value = view.findViewById(R.id.card_edit_header_value);
    HeaderRow row = new HeaderRow(name, value);
    setText(row.name, header.name());
    setText(row.value, header.value());
    view.findViewById(R.id.card_edit_header_remove).setOnClickListener(v -> {
      this.headers.removeView(view);
      this.headerRows.remove(row);
      updateRowControls();
    });
    this.headers.addView(view);
    this.headerRows.add(row);
    return row;
  }

  private void addRuleRow(Rule rule) {
    View view = getLayoutInflater().inflate(R.layout.custom_state_card_edit_rule_row, this.rules, false);
    Spinner operatorSpinner = view.findViewById(R.id.card_edit_rule_operator);
    Spinner stateSpinner = view.findViewById(R.id.card_edit_rule_state);
    TextInputLayout path = view.findViewById(R.id.card_edit_rule_path);
    TextInputLayout operand = view.findViewById(R.id.card_edit_rule_operand);
    List<RuleOperator> operators = List.of(RuleOperator.values());
    RuleRow row = new RuleRow(
        view,
        view.findViewById(R.id.card_edit_rule_title),
        view.findViewById(R.id.card_edit_rule_move_up),
        view.findViewById(R.id.card_edit_rule_move_down),
        path,
        new Choice<>(operatorSpinner, operators, value -> getString(CustomStateCardLabels.operator(value)), new int[0]),
        operand,
        stateChoice(stateSpinner, List.of(CardState.values()))
    );
    // a rule with an operator or a state unknown to this app version shows the first choice
    row.operator.select(rule.operator());
    row.state.select(rule.state());
    setText(row.path, rule.path());
    setText(row.operand, rule.operand());
    operatorSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
      @Override
      public void onItemSelected(AdapterView<?> parent, View selected, int position, long id) {
        row.operand.setVisibility(row.operator.selected().isOperandUsed() ? View.VISIBLE : View.GONE);
      }

      @Override
      public void onNothingSelected(AdapterView<?> parent) {
        // the spinner always has a selection
      }
    });
    view.findViewById(R.id.card_edit_rule_remove).setOnClickListener(v -> {
      this.rules.removeView(view);
      this.ruleRows.remove(row);
      updateRowControls();
    });
    row.moveUp.setOnClickListener(v -> moveRuleRow(row, -1));
    row.moveDown.setOnClickListener(v -> moveRuleRow(row, 1));
    this.rules.addView(view);
    this.ruleRows.add(row);
  }

  /**
   * Rules are evaluated in order, so moving a row changes which rule wins.
   */
  private void moveRuleRow(RuleRow row, int offset) {
    int index = this.ruleRows.indexOf(row);
    if (!CustomStateCardForm.canMove(this.ruleRows.size(), index, offset)) {
      return;
    }
    Collections.swap(this.ruleRows, index, index + offset);
    this.rules.removeView(row.view);
    this.rules.addView(row.view, index + offset);
    updateRowControls();
    // keep the focus on the row that moved, on a button that can still be used
    ImageButton sameDirection = offset < 0 ? row.moveUp : row.moveDown;
    ImageButton otherDirection = offset < 0 ? row.moveDown : row.moveUp;
    (sameDirection.isEnabled() ? sameDirection : otherDirection).requestFocus();
  }

  private void updateRowControls() {
    this.addHeader.setEnabled(this.headerRows.size() < MAX_HEADERS);
    this.addRule.setEnabled(this.ruleRows.size() < MAX_RULES);
    int size = this.ruleRows.size();
    for (int i = 0; i < size; i++) {
      RuleRow row = this.ruleRows.get(i);
      row.title.setText(getString(R.string.custom_state_card_rule_title, i + 1));
      setUsable(row.moveUp, CustomStateCardForm.canMove(size, i, -1));
      setUsable(row.moveDown, CustomStateCardForm.canMove(size, i, 1));
    }
  }

  private static void setUsable(ImageButton button, boolean usable) {
    button.setEnabled(usable);
    // an image button does not grey out its icon by itself
    button.setAlpha(usable ? 1f : DISABLED_ALPHA);
  }

  private void leave() {
    if (readForm().equals(this.initialForm)) {
      finish();
      return;
    }
    new AlertDialog.Builder(this)
        .setMessage(R.string.custom_state_card_discard_message)
        .setPositiveButton(R.string.general_yes, (dialog, which) -> finish())
        .setNegativeButton(R.string.general_no, null)
        .show();
  }

  private void save() {
    validCard().ifPresent(card -> {
      ApplicationPreferences preferences = ApplicationPreferences.instance();
      preferences.setCustomStateCards(this, CustomStateCardForm.save(preferences.getCustomStateCards(this), card));
      this.service.invalidate(card.id());
      setResult(RESULT_OK);
      finish();
    });
  }

  /**
   * @return the card of the form if it is valid. Otherwise the errors are shown at the fields.
   */
  private Optional<CustomStateCard> validCard() {
    clearErrors();
    CustomStateCard card = readForm().toCard();
    List<Violation> violations = this.validator.validate(card);
    if (violations.isEmpty()) {
      return Optional.of(card);
    }
    // rows without any input are not part of the card, so the header index of a violation skips them
    List<HeaderRow> cardHeaderRows = this.headerRows.stream()
        .filter(row -> !CustomStateCardForm.isEmpty(row.header()))
        .collect(Collectors.toList());
    View first = null;
    for (Violation violation : violations) {
      TextInputLayout layout = layoutOf(violation, cardHeaderRows);
      if (layout != null && layout.getError() == null) {
        layout.setError(errorText(violation));
        if (first == null) {
          first = layout;
        }
      }
    }
    if (first != null) {
      first.requestFocus();
    }
    Toast.makeText(this, R.string.custom_state_card_invalid, Toast.LENGTH_SHORT).show();
    return Optional.empty();
  }

  private TextInputLayout layoutOf(Violation violation, List<HeaderRow> cardHeaderRows) {
    int index = violation.index();
    return switch (violation.field()) {
      case TITLE -> this.title;
      case TITLE_PATH -> this.titlePath;
      case URL -> this.url;
      case HEADER_NAME -> index >= 0 && index < cardHeaderRows.size() ? cardHeaderRows.get(index).name : null;
      case HEADER_VALUE -> index >= 0 && index < cardHeaderRows.size() ? cardHeaderRows.get(index).value : null;
      case TIMEOUT_SECONDS -> this.timeoutSeconds;
      case REFRESH_SECONDS -> this.refreshSeconds;
      case VALUE_PATH -> this.valuePath;
      case DETAIL_PATH -> this.detailPath;
      case RULE_PATH -> index >= 0 && index < this.ruleRows.size() ? this.ruleRows.get(index).path : null;
      case RULE_OPERAND -> index >= 0 && index < this.ruleRows.size() ? this.ruleRows.get(index).operand : null;
      case LINK_PATH -> this.linkPath;
      case LINK_URL -> this.linkUrl;
      // the form offers only valid choices and limits the number of rows
      case HEADERS, RULES, RULE_OPERATOR, RULE_STATE, DEFAULT_STATE, ERROR_STATE -> null;
    };
  }

  private String errorText(Violation violation) {
    if (violation.reason() == Reason.OUT_OF_RANGE) {
      boolean timeout = violation.field() == Field.TIMEOUT_SECONDS;
      return getString(
          R.string.custom_state_card_error_out_of_range,
          timeout ? TIMEOUT_SECONDS_MIN : REFRESH_SECONDS_MIN,
          timeout ? TIMEOUT_SECONDS_MAX : REFRESH_SECONDS_MAX
      );
    }
    return getString(CustomStateCardLabels.reason(violation.reason()));
  }

  private void clearErrors() {
    List<TextInputLayout> layouts = new ArrayList<>(List.of(
        this.title, this.url, this.timeoutSeconds, this.refreshSeconds, this.valuePath, this.valueFormat,
        this.detailPath, this.detailFormat, this.titlePath, this.titleFormat, this.linkPath, this.linkUrl
    ));
    this.headerRows.forEach(row -> {
      layouts.add(row.name);
      layouts.add(row.value);
    });
    this.ruleRows.forEach(row -> {
      layouts.add(row.path);
      layouts.add(row.operand);
    });
    layouts.forEach(layout -> {
      layout.setError(null);
      layout.setErrorEnabled(false);
    });
  }

  private void test() {
    if (this.runningTest != null) {
      return;
    }
    validCard().ifPresent(card -> {
      Object test = new Object();
      this.runningTest = test;
      this.testDialog = new AlertDialog.Builder(this)
          .setMessage(R.string.custom_state_card_test_running)
          .setNegativeButton(android.R.string.cancel, null)
          .setOnDismissListener(dialog -> {
            // dismissed by the user: the result is not shown
            if (this.runningTest == test) {
              this.runningTest = null;
            }
          })
          .show();
      this.testExecutor.execute(() -> {
        CardFetcher.Detail detail = this.service.test(card);
        runOnUiThread(() -> showTestResult(test, detail));
      });
    });
  }

  private void showTestResult(Object test, CardFetcher.Detail detail) {
    if (this.runningTest != test || isFinishing() || isDestroyed()) {
      return;
    }
    this.runningTest = null;
    this.testDialog.dismiss();
    this.testDialog = new AlertDialog.Builder(this)
        .setTitle(R.string.custom_state_card_test_title)
        .setMessage(testReport(detail))
        .setPositiveButton(android.R.string.ok, null)
        .show();
    TextView messageView = this.testDialog.findViewById(android.R.id.message);
    if (messageView != null) {
      messageView.setTextIsSelectable(true);
    }
  }

  private String testReport(CardFetcher.Detail detail) {
    CustomStateCardResult result = detail.result();
    String none = getString(R.string.custom_state_card_test_none);
    List<String> lines = new ArrayList<>();
    lines.add(getString(
        R.string.custom_state_card_test_http_status,
        result.httpStatus() == CustomStateCardResult.NO_HTTP_STATUS ? none : String.valueOf(result.httpStatus())
    ));
    lines.add(getString(R.string.custom_state_card_test_result, statusText(result)));
    if (result.isOk()) {
      lines.add(getString(R.string.custom_state_card_test_card_title, orNone(result.titleText(), none)));
      // null: the value path is configured but yields no value
      String value = result.valueText() != null ? result.valueText() : getString(R.string.custom_state_no_value);
      lines.add(getString(R.string.custom_state_card_test_value, orNone(value, none)));
      lines.add(getString(R.string.custom_state_card_test_detail, orNone(result.detailText(), none)));
    }
    lines.add(getString(
        R.string.custom_state_card_test_state,
        result.state() != null ? getString(CustomStateCardLabels.state(result.state())) : none
    ));
    lines.add(getString(R.string.custom_state_card_test_link, orNone(result.link(), none)));
    lines.add("");
    lines.add(getString(R.string.custom_state_card_test_response));
    lines.add(orNone(CustomStateCardForm.prettyBody(detail.body()), none));
    return String.join("\n", lines);
  }

  private String statusText(CustomStateCardResult result) {
    return switch (result.status()) {
      case OK -> getString(R.string.custom_state_card_test_ok);
      case NOT_REACHABLE -> getString(R.string.custom_state_not_reachable);
      case TIMEOUT -> getString(R.string.custom_state_timeout);
      case HTTP_ERROR -> String.format(Locale.ROOT, getString(R.string.custom_state_http_error), result.httpStatus());
      case INVALID_RESPONSE -> getString(R.string.custom_state_invalid_response);
      case NO_VALUE -> getString(R.string.custom_state_no_value);
    };
  }

  private static String orNone(String text, String none) {
    return text == null || text.isEmpty() ? none : text;
  }

  private static String text(TextInputLayout layout) {
    EditText editText = layout.getEditText();
    return editText != null ? editText.getText().toString() : "";
  }

  private static void setText(TextInputLayout layout, String text) {
    EditText editText = layout.getEditText();
    if (editText != null) {
      editText.setText(text);
    }
  }

  private record HeaderRow(TextInputLayout name, TextInputLayout value) {

    Header header() {
      return new Header(text(name), text(value));
    }
  }

  private record RuleRow(
      View view,
      TextView title,
      ImageButton moveUp,
      ImageButton moveDown,
      TextInputLayout path, Choice<RuleOperator> operator, TextInputLayout operand, Choice<CardState> state) {

    Rule rule() {
      return new Rule(text(path), operator.selected(), text(operand), state.selected());
    }
  }

  /**
   * Sets the width of the spinner and its drop down to the width measured in the first layout times the factor.
   */
  private static void widenAfterFirstLayout(Spinner spinner, float factor) {
    spinner.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
      @Override
      public void onLayoutChange(View view, int left, int top, int right, int bottom, int oldLeft, int oldTop, int oldRight, int oldBottom) {
        int measuredWidth = right - left;
        if (measuredWidth <= 0) {
          return;
        }
        view.removeOnLayoutChangeListener(this);
        int width = Math.round(measuredWidth * factor);
        // resizing within a layout pass is not allowed, so it is done right after it
        spinner.post(() -> {
          ViewGroup.LayoutParams layoutParams = spinner.getLayoutParams();
          layoutParams.width = width;
          spinner.setLayoutParams(layoutParams);
          spinner.setDropDownWidth(width);
        });
      }
    });
  }

  /**
   * Spinner that selects one of a fixed list of values.
   */
  private static final class Choice<E> {

    private final Spinner spinner;
    private final List<E> values;

    /**
     * @param label text of a value
     * @param icons drawable per value, empty for values without icon
     */
    private Choice(Spinner spinner, List<E> values, Function<E, String> label, int[] icons) {
      this.spinner = spinner;
      this.values = values;
      List<String> labels = values.stream().map(label).collect(Collectors.toList());
      spinner.setAdapter(new LabelAdapter(spinner.getContext(), labels, icons));
    }

    /**
     * Selects the value, or the first value if it is not in the list.
     */
    private void select(E value) {
      this.spinner.setSelection(Math.max(0, this.values.indexOf(value)));
    }

    private E selected() {
      int position = this.spinner.getSelectedItemPosition();
      return this.values.get(position >= 0 && position < this.values.size() ? position : 0);
    }
  }

  /**
   * Spinner entries with a label and an optional icon in front of it.
   */
  private static final class LabelAdapter extends ArrayAdapter<String> {

    private final int[] icons;
    private final int iconPadding;

    /**
     * @param icons drawable per label, empty for labels without icon
     */
    private LabelAdapter(Context context, List<String> labels, int[] icons) {
      super(context, android.R.layout.simple_spinner_item, labels);
      setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
      this.icons = icons;
      this.iconPadding = context.getResources().getDimensionPixelSize(R.dimen.single_padding);
    }

    @NonNull
    @Override
    public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
      return withIcon(position, super.getView(position, convertView, parent));
    }

    @Override
    public View getDropDownView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
      return withIcon(position, super.getDropDownView(position, convertView, parent));
    }

    private View withIcon(int position, View view) {
      if (position < this.icons.length && view instanceof TextView textView) {
        textView.setCompoundDrawablesRelativeWithIntrinsicBounds(this.icons[position], 0, 0, 0);
        textView.setCompoundDrawablePadding(this.iconPadding);
      }
      return view;
    }
  }
}
