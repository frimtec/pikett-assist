package com.github.frimtec.android.pikettassist.ui.settings;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.github.frimtec.android.pikettassist.BuildConfig;
import com.github.frimtec.android.pikettassist.PAssistApplication;
import com.github.frimtec.android.pikettassist.R;
import com.github.frimtec.android.pikettassist.domain.CardCatalog;
import com.github.frimtec.android.pikettassist.domain.CardTemplateInfo;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard;
import com.github.frimtec.android.pikettassist.service.customstate.CardCatalogFilter;
import com.github.frimtec.android.pikettassist.service.customstate.CardCatalogService;
import com.github.frimtec.android.pikettassist.service.customstate.CardCatalogService.Failure;
import com.github.frimtec.android.pikettassist.state.ApplicationPreferences;
import com.github.frimtec.android.pikettassist.ui.common.BaseActivity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.IntConsumer;

/**
 * Catalog of prepared custom state cards: search, filter, show the details of a template, and open it in the editor.
 * The catalog is loaded when the screen opens. Nothing is saved here.
 */
public class CardCatalogActivity extends BaseActivity {

  private static final String STATE_COUNTRY = "country";
  private static final String STATE_CATEGORY = "category";

  private static final DiffUtil.ItemCallback<CardTemplateInfo> TEMPLATE_DIFF = new DiffUtil.ItemCallback<>() {
    @Override
    public boolean areItemsTheSame(@NonNull CardTemplateInfo oldItem, @NonNull CardTemplateInfo newItem) {
      return oldItem.id().equals(newItem.id());
    }

    @Override
    public boolean areContentsTheSame(@NonNull CardTemplateInfo oldItem, @NonNull CardTemplateInfo newItem) {
      return oldItem.equals(newItem);
    }
  };

  private final TemplateAdapter adapter = new TemplateAdapter();
  private final CardCatalogFilter filter = new CardCatalogFilter(BuildConfig.VERSION_NAME);
  private final Map<String, String> countryNames = new HashMap<>();
  /**
   * Values of the filter choices, null at position 0 stands for "All".
   */
  private final List<String> countryValues = new ArrayList<>();
  private final List<String> categoryValues = new ArrayList<>();

  private CardCatalogService service;
  private ActivityResultLauncher<Intent> editorLauncher;
  private Locale displayLocale;
  private CardCatalog catalog;
  private String selectedCountry;
  private String selectedCategory;

  private View filters;
  private EditText search;
  private Spinner country;
  private Spinner category;
  private View status;
  private View progress;
  private TextView message;
  private Button retry;

  /**
   * Token of the template request whose result is shown. Null if none is running or it was cancelled.
   */
  private Object runningTemplateLoad;
  private AlertDialog dialog;

  public static Intent newIntent(Context context) {
    return new Intent(context, CardCatalogActivity.class);
  }

  @Override
  protected void doOnCreate(Bundle savedInstanceState) {
    setContentView(R.layout.card_catalog_activity);
    ActionBar actionBar = getSupportActionBar();
    if (actionBar != null) {
      actionBar.setDisplayHomeAsUpEnabled(true);
    }
    this.service = PAssistApplication.getCardCatalogService();
    this.displayLocale = getResources().getConfiguration().getLocales().get(0);
    // a saved card ends the import, back from the editor without saving returns to the catalog
    this.editorLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
      if (result.getResultCode() == RESULT_OK) {
        finish();
      }
    });
    if (savedInstanceState != null) {
      this.selectedCountry = savedInstanceState.getString(STATE_COUNTRY);
      this.selectedCategory = savedInstanceState.getString(STATE_CATEGORY);
    }

    this.filters = findViewById(R.id.card_catalog_filters);
    this.search = findViewById(R.id.card_catalog_search_text);
    this.country = findViewById(R.id.card_catalog_country);
    this.category = findViewById(R.id.card_catalog_category);
    this.status = findViewById(R.id.card_catalog_status);
    this.progress = findViewById(R.id.card_catalog_progress);
    this.message = findViewById(R.id.card_catalog_message);
    this.retry = findViewById(R.id.card_catalog_retry);
    RecyclerView list = findViewById(R.id.card_catalog_list);
    list.setLayoutManager(new LinearLayoutManager(this));
    list.setAdapter(this.adapter);

    this.search.addTextChangedListener(new TextWatcher() {
      @Override
      public void beforeTextChanged(CharSequence text, int start, int count, int after) {
        // only the result is of interest
      }

      @Override
      public void onTextChanged(CharSequence text, int start, int before, int count) {
        // only the result is of interest
      }

      @Override
      public void afterTextChanged(Editable text) {
        applyFilter();
      }
    });
    this.country.setOnItemSelectedListener(new Selection(position -> {
      this.selectedCountry = valueAt(this.countryValues, position);
      applyFilter();
    }));
    this.category.setOnItemSelectedListener(new Selection(position -> {
      this.selectedCategory = valueAt(this.categoryValues, position);
      applyFilter();
    }));
    this.retry.setOnClickListener(v -> load());

    load();
  }

  @Override
  protected void onSaveInstanceState(@NonNull Bundle outState) {
    super.onSaveInstanceState(outState);
    outState.putString(STATE_COUNTRY, this.selectedCountry);
    outState.putString(STATE_CATEGORY, this.selectedCategory);
  }

  @Override
  protected void onDestroy() {
    this.runningTemplateLoad = null;
    if (this.dialog != null) {
      this.dialog.dismiss();
    }
    super.onDestroy();
  }

  @Override
  public boolean onSupportNavigateUp() {
    getOnBackPressedDispatcher().onBackPressed();
    return true;
  }

  private void load() {
    this.filters.setVisibility(View.GONE);
    showStatus(getString(R.string.card_catalog_loading), true, false);
    this.service.loadIndex(result -> {
      if (isFinishing() || isDestroyed()) {
        return;
      }
      if (result.isSuccess()) {
        this.catalog = result.value();
        setupFilters();
        applyFilter();
      } else {
        Failure failure = result.failure();
        showStatus(failureText(failure), false, failure != Failure.APP_UPDATE_REQUIRED);
      }
    });
  }

  private void setupFilters() {
    List<CardTemplateInfo> templates = this.catalog.templates();
    this.countryNames.clear();
    List<String> countries = this.filter.countries(templates);
    countries.forEach(code -> this.countryNames.put(code, countryName(code)));
    setChoices(
        this.country,
        this.countryValues,
        CardCatalogLabels.sortCountries(countries, this.countryNames::get, this.displayLocale),
        this.countryNames::get,
        this.selectedCountry
    );
    List<String> categories = this.filter.categories(templates);
    setChoices(this.category, this.categoryValues, categories, Function.identity(), this.selectedCategory);
    this.filters.setVisibility(View.VISIBLE);
  }

  private void setChoices(Spinner spinner, List<String> values, List<String> choices, Function<String, String> label, String selected) {
    values.clear();
    values.add(null);
    values.addAll(choices);
    List<String> labels = new ArrayList<>();
    labels.add(getString(R.string.card_catalog_all));
    choices.stream().map(label).forEach(labels::add);
    ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
    spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    spinner.setAdapter(spinnerAdapter);
    // a value that is no longer in the catalog selects "All"
    spinner.setSelection(Math.max(0, values.indexOf(selected)));
  }

  private void applyFilter() {
    if (this.catalog == null) {
      return;
    }
    // a selection that is no longer a choice counts as "All"
    String countryFilter = this.countryValues.contains(this.selectedCountry) ? this.selectedCountry : null;
    String categoryFilter = this.categoryValues.contains(this.selectedCategory) ? this.selectedCategory : null;
    List<CardTemplateInfo> templates = this.filter.filter(
        this.catalog.templates(),
        this.search.getText().toString(),
        countryFilter,
        categoryFilter
    );
    this.adapter.submitList(templates);
    if (templates.isEmpty()) {
      showStatus(getString(R.string.card_catalog_no_match), false, false);
    } else {
      this.status.setVisibility(View.GONE);
    }
  }

  private void showStatus(String text, boolean loading, boolean retryable) {
    if (loading || this.catalog == null) {
      this.adapter.submitList(List.of());
    }
    this.progress.setVisibility(loading ? View.VISIBLE : View.GONE);
    this.message.setText(text);
    this.retry.setVisibility(retryable ? View.VISIBLE : View.GONE);
    this.status.setVisibility(View.VISIBLE);
  }

  private void loadTemplate(CardTemplateInfo template) {
    if (this.runningTemplateLoad != null) {
      return;
    }
    Object load = new Object();
    this.runningTemplateLoad = load;
    this.dialog = new AlertDialog.Builder(this)
        .setMessage(R.string.card_catalog_loading_template)
        .setNegativeButton(android.R.string.cancel, null)
        .setOnDismissListener(dialog -> {
          // dismissed by the user: the result is not shown
          if (this.runningTemplateLoad == load) {
            this.runningTemplateLoad = null;
          }
        })
        .show();
    this.service.loadTemplate(template, result -> {
      if (this.runningTemplateLoad != load || isFinishing() || isDestroyed()) {
        return;
      }
      this.runningTemplateLoad = null;
      this.dialog.dismiss();
      if (result.isSuccess()) {
        showDetail(template, result.value());
      } else {
        this.dialog = new AlertDialog.Builder(this)
            .setTitle(template.title())
            .setMessage(failureText(result.failure()))
            .setPositiveButton(android.R.string.ok, null)
            .show();
      }
    });
  }

  private void showDetail(CardTemplateInfo template, CustomStateCard card) {
    View view = LayoutInflater.from(this).inflate(R.layout.card_catalog_detail, null, false);
    setText(view, R.id.card_catalog_detail_description, 0, template.description());
    // the user sees which server the card contacts before using it
    setText(view, R.id.card_catalog_detail_host, 0, CustomStateCardForm.host(card.url()));
    setText(view, R.id.card_catalog_detail_setup_notes, R.id.card_catalog_detail_setup_notes_label, template.setupNotes());
    setText(view, R.id.card_catalog_detail_auth, 0, getString(template.requiresAuth()
        ? R.string.card_catalog_detail_auth_required
        : R.string.card_catalog_detail_auth_not_required));
    setText(view, R.id.card_catalog_detail_author, R.id.card_catalog_detail_author_label, template.author());
    setText(view, R.id.card_catalog_detail_updated, R.id.card_catalog_detail_updated_label, template.updated());

    AlertDialog.Builder builder = new AlertDialog.Builder(this)
        .setTitle(template.title())
        .setView(view)
        .setPositiveButton(R.string.card_catalog_use_template, (dialog, which) -> useTemplate(card, template.setupNotes()))
        .setNegativeButton(android.R.string.cancel, null);
    String documentation = CardCatalogLabels.documentationLink(template.documentation());
    if (documentation != null) {
      builder.setNeutralButton(R.string.card_catalog_documentation, (dialog, which) -> openLink(documentation));
    }
    this.dialog = builder.show();
  }

  private void useTemplate(CustomStateCard card, String setupNotes) {
    if (!CustomStateCardForm.canAdd(ApplicationPreferences.instance().getCustomStateCards(this))) {
      Toast.makeText(this, R.string.card_catalog_card_limit, Toast.LENGTH_SHORT).show();
      return;
    }
    this.editorLauncher.launch(CustomStateCardEditActivity.templateIntent(this, card, setupNotes));
  }

  private void openLink(String link) {
    try {
      startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link)));
    } catch (ActivityNotFoundException e) {
      Toast.makeText(this, link, Toast.LENGTH_LONG).show();
    }
  }

  /**
   * Shows the text, or hides the value and its label if the text is empty.
   *
   * @param labelId id of the label view, 0 if the value is always shown
   */
  private static void setText(View parent, int valueId, int labelId, String text) {
    TextView value = parent.findViewById(valueId);
    boolean visible = text != null && !text.isBlank();
    value.setText(visible ? text.trim() : "");
    if (labelId != 0) {
      value.setVisibility(visible ? View.VISIBLE : View.GONE);
      parent.findViewById(labelId).setVisibility(visible ? View.VISIBLE : View.GONE);
    } else if (!visible) {
      value.setVisibility(View.GONE);
    }
  }

  private String countryName(String code) {
    return CardCatalogLabels.countryName(code, getString(R.string.card_catalog_international), this.displayLocale);
  }

  private String failureText(Failure failure) {
    return switch (failure) {
      case NOT_REACHABLE -> getString(R.string.card_catalog_error_not_reachable);
      case TIMEOUT -> getString(R.string.card_catalog_error_timeout);
      case HTTP_ERROR -> getString(R.string.card_catalog_error_http);
      case INVALID_RESPONSE -> getString(R.string.card_catalog_error_invalid);
      case INTEGRITY_ERROR -> getString(R.string.card_catalog_error_integrity);
      case APP_UPDATE_REQUIRED -> getString(R.string.card_catalog_error_app_update);
    };
  }

  private static String valueAt(List<String> values, int position) {
    return position >= 0 && position < values.size() ? values.get(position) : null;
  }

  /**
   * Selection listener of a filter choice.
   */
  private record Selection(IntConsumer onSelected) implements AdapterView.OnItemSelectedListener {

    @Override
    public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
      this.onSelected.accept(position);
    }

    @Override
    public void onNothingSelected(AdapterView<?> parent) {
      // the spinner always has a selection
    }
  }

  private final class TemplateAdapter extends ListAdapter<CardTemplateInfo, TemplateViewHolder> {

    private TemplateAdapter() {
      super(TEMPLATE_DIFF);
    }

    @NonNull
    @Override
    public TemplateViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
      return new TemplateViewHolder(LayoutInflater.from(parent.getContext()).inflate(R.layout.card_catalog_item, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull TemplateViewHolder holder, int position) {
      holder.bind(getItem(position));
    }
  }

  private final class TemplateViewHolder extends RecyclerView.ViewHolder {

    private final TextView title;
    private final TextView origin;
    private final TextView description;

    private TemplateViewHolder(View itemView) {
      super(itemView);
      this.title = itemView.findViewById(R.id.card_catalog_item_title);
      this.origin = itemView.findViewById(R.id.card_catalog_item_origin);
      this.description = itemView.findViewById(R.id.card_catalog_item_description);
    }

    private void bind(CardTemplateInfo template) {
      this.title.setText(template.title());
      String countryName = countryNames.computeIfAbsent(template.country(), CardCatalogActivity.this::countryName);
      this.origin.setText(CardCatalogLabels.companyAndCountry(
          template.company(),
          countryName,
          getString(R.string.card_catalog_company_country)
      ));
      this.description.setText(template.description());
      this.description.setVisibility(template.description().isEmpty() ? View.GONE : View.VISIBLE);
      this.itemView.setOnClickListener(v -> loadTemplate(template));
    }
  }
}
