package com.github.frimtec.android.pikettassist.ui.overview;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.Intent;
import android.view.ContextMenu;
import android.view.MenuItem;

import com.github.frimtec.android.pikettassist.R;
import com.github.frimtec.android.pikettassist.domain.CardIcon;
import com.github.frimtec.android.pikettassist.domain.CardState;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard;
import com.github.frimtec.android.pikettassist.domain.CustomStateCardResult;
import com.github.frimtec.android.pikettassist.domain.CustomStateCardResult.Status;
import com.github.frimtec.android.pikettassist.ui.overview.State.TrafficLight;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

class CustomStateTest {

  private static final Instant FETCHED_AT = Instant.parse("2026-12-08T10:15:30Z");
  private static final String LINK = "https://monitoring.example.org/inc/1";

  private final StateContext stateContext = mock(StateContext.class);
  private final Context context = mock(Context.class);
  private final Runnable refreshCard = mock(Runnable.class);
  private final Runnable editCard = mock(Runnable.class);

  @BeforeEach
  void setup() {
    when(stateContext.getString(R.string.custom_state_loading)).thenReturn("Loading…");
    when(stateContext.getString(R.string.custom_state_not_reachable)).thenReturn("Not reachable");
    when(stateContext.getString(R.string.custom_state_timeout)).thenReturn("Timeout");
    when(stateContext.getString(R.string.custom_state_http_error)).thenReturn("HTTP %1$d");
    when(stateContext.getString(R.string.custom_state_invalid_response)).thenReturn("Invalid response");
    when(stateContext.getString(R.string.custom_state_no_value)).thenReturn("No value");
  }

  @Test
  void titleIsTheCardTitle() {
    assertThat(state(Optional.empty()).getTitle()).isEqualTo("Monitoring");
  }

  @Test
  void mappedTitleReplacesTheCardTitle() {
    Optional<CustomStateCardResult> result = Optional.of(
        new CustomStateCardResult(Status.OK, 200, "Service A", "3", null, CardState.GREEN, null, FETCHED_AT)
    );

    assertThat(state(result).getTitle()).isEqualTo("Service A");
  }

  @Test
  void withoutMappedTitleTheCardTitleIsShown() {
    assertThat(state(ok("3", null, CardState.GREEN, null)).getTitle()).isEqualTo("Monitoring");
    assertThat(state(Optional.of(new CustomStateCardResult(Status.OK, 200, "", "3", null, CardState.GREEN, null, FETCHED_AT))).getTitle())
        .isEqualTo("Monitoring");
    assertThat(state(Optional.of(CustomStateCardResult.failure(Status.TIMEOUT, 0, CardState.RED, FETCHED_AT))).getTitle())
        .isEqualTo("Monitoring");
  }

  @Test
  void cardWithoutResultIsLoading() {
    CustomState state = state(Optional.empty());

    assertThat(state.getValue()).isEqualTo("Loading…");
    assertThat(state.getState()).isEqualTo(TrafficLight.OFF);
    assertThat(state.getLink()).isEmpty();
    assertThat(state.getButton()).isNull();
    assertThat(state.getChildStates()).isEmpty();
  }

  @Test
  void successShowsTheValueText() {
    CustomState state = state(ok("3 open incidents", null, CardState.YELLOW, null));

    assertThat(state.getValue()).isEqualTo("3 open incidents");
    assertThat(state.getState()).isEqualTo(TrafficLight.YELLOW);
  }

  @Test
  void successWithSecondLine() {
    CustomState state = state(ok("3 open incidents", "first: INC-1", CardState.YELLOW, LINK));

    assertThat(state.getValue()).isEqualTo("3 open incidents\nfirst: INC-1");
    assertThat(state.getLink()).contains(LINK);
  }

  @Test
  void secondLineAloneWithoutValuePath() {
    assertThat(state(ok("", "first: INC-1", CardState.GREEN, null)).getValue()).isEqualTo("first: INC-1");
  }

  @Test
  void emptyTextWithoutValuePathAndSecondLine() {
    assertThat(state(ok("", null, CardState.GREEN, null)).getValue()).isEmpty();
  }

  @Test
  void emptySecondLineIsOmitted() {
    assertThat(state(ok("UP", "", CardState.GREEN, null)).getValue()).isEqualTo("UP");
  }

  @Test
  void valuePathWithoutValueShowsNoValue() {
    CustomState state = state(ok(null, null, CardState.GREEN, null));

    assertThat(state.getValue()).isEqualTo("No value");
    assertThat(state.getState()).isEqualTo(TrafficLight.GREEN);
  }

  @Test
  void valuePathWithoutValueKeepsTheSecondLine() {
    assertThat(state(ok(null, "first: INC-1", CardState.GREEN, null)).getValue()).isEqualTo("No value\nfirst: INC-1");
  }

  @ParameterizedTest
  @CsvSource({
      "NOT_REACHABLE, 0, Not reachable",
      "TIMEOUT, 0, Timeout",
      "HTTP_ERROR, 503, HTTP 503",
      "INVALID_RESPONSE, 200, Invalid response",
      "NO_VALUE, 200, No value"
  })
  void failureShowsItsReasonAndTheErrorState(Status status, int httpStatus, String expectedValue) {
    CustomState state = state(Optional.of(CustomStateCardResult.failure(status, httpStatus, CardState.YELLOW, FETCHED_AT)));

    assertThat(state.getValue()).isEqualTo(expectedValue);
    assertThat(state.getState()).isEqualTo(TrafficLight.YELLOW);
    assertThat(state.getLink()).isEmpty();
  }

  @ParameterizedTest
  @CsvSource({
      "OFF, OFF",
      "GREEN, GREEN",
      "YELLOW, YELLOW",
      "RED, RED"
  })
  void cardStateIsMappedToTheTrafficLight(CardState cardState, TrafficLight expected) {
    assertThat(state(ok("UP", null, cardState, null)).getState()).isEqualTo(expected);
  }

  @Test
  void missingCardStateIsOff() {
    assertThat(state(ok("UP", null, null, null)).getState()).isEqualTo(TrafficLight.OFF);
  }

  @Test
  void iconIsMappedToItsDrawable() {
    assertThat(state(card(CardIcon.GENERIC, true, false), Optional.empty()).getIconResource()).isEqualTo(R.drawable.ic_info_24dp);
    assertThat(state(card(CardIcon.SERVER, true, false), Optional.empty()).getIconResource()).isEqualTo(R.drawable.ic_card_server);
    assertThat(state(card(CardIcon.SERVICE, true, false), Optional.empty()).getIconResource()).isEqualTo(R.drawable.ic_card_service);
    assertThat(state(card(CardIcon.DATABASE, true, false), Optional.empty()).getIconResource()).isEqualTo(R.drawable.ic_card_database);
    assertThat(state(card(CardIcon.CLOUD, true, false), Optional.empty()).getIconResource()).isEqualTo(R.drawable.ic_card_cloud);
    assertThat(state(card(CardIcon.TICKET, true, false), Optional.empty()).getIconResource()).isEqualTo(R.drawable.ic_card_ticket);
    assertThat(state(card(CardIcon.CHART, true, false), Optional.empty()).getIconResource()).isEqualTo(R.drawable.ic_card_chart);
    assertThat(state(card(CardIcon.WARNING, true, false), Optional.empty()).getIconResource()).isEqualTo(R.drawable.ic_warning_24dp);
    assertThat(state(card(null, true, false), Optional.empty()).getIconResource()).isEqualTo(R.drawable.ic_info_24dp);
  }

  @Test
  void tapWithLinkOpensTheLink() {
    state(ok("UP", null, CardState.GREEN, LINK)).onClickAction(context);

    verify(context).startActivity(any(Intent.class));
    verifyNoInteractions(refreshCard);
  }

  @Test
  void tapWithoutLinkRefreshesTheCard() {
    state(ok("UP", null, CardState.GREEN, null)).onClickAction(context);

    verify(refreshCard).run();
    verify(context, never()).startActivity(any());
  }

  @Test
  void tapWhileLoadingRefreshesTheCard() {
    state(Optional.empty()).onClickAction(context);

    verify(refreshCard).run();
  }

  @Test
  void contextMenuWithoutLink() {
    ContextMenu menu = mock(ContextMenu.class);

    state(ok("UP", null, CardState.GREEN, null)).onCreateContextMenu(context, menu);

    verify(stateContext).addContextMenu(menu, CustomState.MENU_CONTEXT_REFRESH, R.string.custom_state_menu_refresh);
    verify(stateContext).addContextMenu(menu, CustomState.MENU_CONTEXT_EDIT, R.string.custom_state_menu_edit);
    verify(stateContext, never()).addContextMenu(any(), eq(CustomState.MENU_CONTEXT_OPEN_LINK), anyInt());
  }

  @Test
  void contextMenuWithLink() {
    ContextMenu menu = mock(ContextMenu.class);

    state(ok("UP", null, CardState.GREEN, LINK)).onCreateContextMenu(context, menu);

    verify(stateContext).addContextMenu(menu, CustomState.MENU_CONTEXT_REFRESH, R.string.custom_state_menu_refresh);
    verify(stateContext).addContextMenu(menu, CustomState.MENU_CONTEXT_EDIT, R.string.custom_state_menu_edit);
    verify(stateContext).addContextMenu(menu, CustomState.MENU_CONTEXT_OPEN_LINK, R.string.custom_state_menu_open_link);
  }

  @Test
  void contextMenuRefresh() {
    boolean handled = state(ok("UP", null, CardState.GREEN, LINK)).onContextItemSelected(context, menuItem(CustomState.MENU_CONTEXT_REFRESH));

    assertThat(handled).isTrue();
    verify(refreshCard).run();
    verifyNoInteractions(editCard);
  }

  @Test
  void contextMenuEdit() {
    boolean handled = state(ok("UP", null, CardState.GREEN, LINK)).onContextItemSelected(context, menuItem(CustomState.MENU_CONTEXT_EDIT));

    assertThat(handled).isTrue();
    verify(editCard).run();
    verifyNoInteractions(refreshCard);
  }

  @Test
  void contextMenuOpenLink() {
    boolean handled = state(ok("UP", null, CardState.GREEN, LINK)).onContextItemSelected(context, menuItem(CustomState.MENU_CONTEXT_OPEN_LINK));

    assertThat(handled).isTrue();
    verify(context).startActivity(any(Intent.class));
    verifyNoInteractions(refreshCard);
  }

  @Test
  void unknownContextMenuItemIsNotHandled() {
    boolean handled = state(ok("UP", null, CardState.GREEN, LINK)).onContextItemSelected(context, menuItem(99));

    assertThat(handled).isFalse();
    verifyNoInteractions(refreshCard, editCard);
  }

  @Test
  void shownCardsOmitsDisabledCards() {
    CustomStateCard enabled = card(CardIcon.GENERIC, true, false);
    CustomStateCard disabled = card(CardIcon.SERVER, false, false);

    assertThat(CustomState.shownCards(List.of(disabled, enabled), true)).containsExactly(enabled);
  }

  @Test
  void shownCardsOmitsOnCallOnlyCardsWhileOffDuty() {
    CustomStateCard always = card(CardIcon.GENERIC, true, false);
    CustomStateCard onCallOnly = card(CardIcon.SERVER, true, true);

    assertThat(CustomState.shownCards(List.of(onCallOnly, always), false)).containsExactly(always);
  }

  @Test
  void shownCardsKeepsTheOrderWhileOnCall() {
    CustomStateCard always = card(CardIcon.GENERIC, true, false);
    CustomStateCard onCallOnly = card(CardIcon.SERVER, true, true);

    assertThat(CustomState.shownCards(List.of(onCallOnly, always), true)).containsExactly(onCallOnly, always);
  }

  private CustomState state(Optional<CustomStateCardResult> result) {
    return state(card(CardIcon.SERVER, true, false), result);
  }

  private CustomState state(CustomStateCard card, Optional<CustomStateCardResult> result) {
    return new CustomState(stateContext, card, result, refreshCard, editCard);
  }

  private static MenuItem menuItem(int id) {
    MenuItem item = mock(MenuItem.class);
    when(item.getItemId()).thenReturn(id);
    return item;
  }

  private static Optional<CustomStateCardResult> ok(String valueText, String detailText, CardState state, String link) {
    return Optional.of(new CustomStateCardResult(Status.OK, 200, null, valueText, detailText, state, link, FETCHED_AT));
  }

  private static CustomStateCard card(CardIcon icon, boolean enabled, boolean onCallOnly) {
    return new CustomStateCard(
        "id-" + icon + "-" + enabled + "-" + onCallOnly,
        "Monitoring",
        "",
        "{value}",
        icon,
        enabled,
        onCallOnly,
        "https://monitoring.example.org/api/v1/summary",
        List.of(),
        10,
        60,
        "incidents.open",
        "{value} open incidents",
        "",
        "",
        List.of(),
        CardState.OFF,
        CardState.RED,
        "",
        ""
    );
  }
}
