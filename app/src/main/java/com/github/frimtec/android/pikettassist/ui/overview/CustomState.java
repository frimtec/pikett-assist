package com.github.frimtec.android.pikettassist.ui.overview;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;
import android.view.ContextMenu;
import android.view.MenuItem;
import android.widget.Toast;

import com.github.frimtec.android.pikettassist.R;
import com.github.frimtec.android.pikettassist.domain.CardState;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard;
import com.github.frimtec.android.pikettassist.domain.CustomStateCardResult;
import com.github.frimtec.android.pikettassist.ui.common.CardIcons;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * User-defined state card. Renders from the card definition and the cached result of its last fetch.
 */
class CustomState extends State {

  private static final String TAG = "CustomState";

  static final int MENU_CONTEXT_REFRESH = 1;
  static final int MENU_CONTEXT_EDIT = 2;
  static final int MENU_CONTEXT_OPEN_LINK = 3;

  private final StateContext stateContext;
  private final String link;
  private final Runnable refreshCard;
  private final Runnable editCard;

  /**
   * @param result      result of the last fetch, empty while the card is not yet fetched
   * @param refreshCard fetches the card regardless of the age of its result
   * @param editCard    opens the editor for the card
   */
  CustomState(
      StateContext stateContext,
      CustomStateCard card,
      Optional<CustomStateCardResult> result,
      Runnable refreshCard,
      Runnable editCard
  ) {
    super(
        CardIcons.drawable(card.icon()),
        title(card, result),
        valueText(stateContext, result),
        null,
        result.map(cardResult -> trafficLight(cardResult.state())).orElse(TrafficLight.OFF)
    );
    this.stateContext = stateContext;
    this.link = result.map(CustomStateCardResult::link).orElse(null);
    this.refreshCard = refreshCard;
    this.editCard = editCard;
  }

  /**
   * @param onCall whether the on-call state is on
   * @return the cards to show, in the configured order
   */
  static List<CustomStateCard> shownCards(List<CustomStateCard> cards, boolean onCall) {
    return cards.stream()
        .filter(CustomStateCard::enabled)
        .filter(card -> onCall || !card.onCallOnly())
        .collect(Collectors.toList());
  }

  /**
   * @return the link opened on tap, empty if there is none
   */
  Optional<String> getLink() {
    return Optional.ofNullable(link);
  }

  @Override
  public void onClickAction(Context context) {
    if (link != null) {
      openLink(context);
    } else {
      refreshCard.run();
    }
  }

  @Override
  public void onCreateContextMenu(Context context, ContextMenu menu) {
    stateContext.addContextMenu(menu, MENU_CONTEXT_REFRESH, R.string.custom_state_menu_refresh);
    stateContext.addContextMenu(menu, MENU_CONTEXT_EDIT, R.string.custom_state_menu_edit);
    if (link != null) {
      stateContext.addContextMenu(menu, MENU_CONTEXT_OPEN_LINK, R.string.custom_state_menu_open_link);
    }
  }

  @Override
  public boolean onContextItemSelected(Context context, MenuItem item) {
    switch (item.getItemId()) {
      case MENU_CONTEXT_REFRESH -> {
        refreshCard.run();
        return true;
      }
      case MENU_CONTEXT_EDIT -> {
        editCard.run();
        return true;
      }
      case MENU_CONTEXT_OPEN_LINK -> {
        if (link != null) {
          openLink(context);
        }
        return true;
      }
      default -> {
        return false;
      }
    }
  }

  private void openLink(Context context) {
    try {
      context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link)));
    } catch (ActivityNotFoundException e) {
      // the link comes from the response and may contain a token, so it is not logged
      Log.e(TAG, "Cannot open the link of a custom state card");
      Toast.makeText(context, R.string.custom_state_link_activity_not_found, Toast.LENGTH_LONG).show();
    }
  }

  /**
   * @return the mapped title, or the configured title while there is no mapped one
   */
  private static String title(CustomStateCard card, Optional<CustomStateCardResult> result) {
    return result.map(CustomStateCardResult::titleText).filter(title -> !title.isEmpty()).orElse(card.title());
  }

  private static String valueText(StateContext stateContext, Optional<CustomStateCardResult> result) {
    if (result.isEmpty()) {
      return stateContext.getString(R.string.custom_state_loading);
    }
    CustomStateCardResult cardResult = result.get();
    return switch (cardResult.status()) {
      case OK -> mappedText(stateContext, cardResult);
      case NOT_REACHABLE -> stateContext.getString(R.string.custom_state_not_reachable);
      case TIMEOUT -> stateContext.getString(R.string.custom_state_timeout);
      case HTTP_ERROR -> String.format(Locale.ROOT, stateContext.getString(R.string.custom_state_http_error), cardResult.httpStatus());
      case INVALID_RESPONSE -> stateContext.getString(R.string.custom_state_invalid_response);
      case NO_VALUE -> stateContext.getString(R.string.custom_state_no_value);
    };
  }

  /**
   * Value text and second line, separated by a line break. Either of them can be missing.
   */
  private static String mappedText(StateContext stateContext, CustomStateCardResult result) {
    // null: the value path is configured but yields no value
    String value = result.valueText() != null ? result.valueText() : stateContext.getString(R.string.custom_state_no_value);
    String detail = result.detailText();
    if (detail == null || detail.isEmpty()) {
      return value;
    }
    return value.isEmpty() ? detail : value + "\n" + detail;
  }

  private static TrafficLight trafficLight(CardState state) {
    if (state == null) {
      return TrafficLight.OFF;
    }
    return switch (state) {
      case OFF -> TrafficLight.OFF;
      case GREEN -> TrafficLight.GREEN;
      case YELLOW -> TrafficLight.YELLOW;
      case RED -> TrafficLight.RED;
    };
  }
}
