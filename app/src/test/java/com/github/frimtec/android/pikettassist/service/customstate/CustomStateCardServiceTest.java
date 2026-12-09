package com.github.frimtec.android.pikettassist.service.customstate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.github.frimtec.android.pikettassist.domain.CardIcon;
import com.github.frimtec.android.pikettassist.domain.CardState;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard;
import com.github.frimtec.android.pikettassist.domain.CustomStateCardResult;
import com.github.frimtec.android.pikettassist.domain.CustomStateCardResult.Status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

class CustomStateCardServiceTest {

  private static final Instant START = Instant.parse("2026-12-07T10:15:30Z");
  private static final Executor DIRECT = Runnable::run;

  private static final CustomStateCard CARD_1 = card("id-1", 60);
  private static final CustomStateCard CARD_2 = card("id-2", 300);

  private final MutableClock clock = new MutableClock(START);
  private final CardFetcher fetcher = mock(CardFetcher.class);
  private final Runnable onChanged = mock(Runnable.class);
  /**
   * Fetches that are started but not yet run, for the tests of fetches in flight.
   */
  private final List<Runnable> queued = new ArrayList<>();

  @BeforeEach
  void setup() {
    when(fetcher.fetch(any())).thenAnswer(invocation -> ok("value"));
  }

  @Test
  void noResultBeforeTheFirstFetch() {
    assertThat(directService().getResult("id-1")).isEmpty();
  }

  @Test
  void cardsWithoutResultAreFetched() {
    CustomStateCardService service = directService();

    service.refreshDue(List.of(CARD_1, CARD_2), onChanged);

    assertThat(service.getResult("id-1")).contains(ok("value"));
    assertThat(service.getResult("id-2")).contains(ok("value"));
    verify(fetcher).fetch(CARD_1);
    verify(fetcher).fetch(CARD_2);
    verify(onChanged, times(2)).run();
  }

  @Test
  void onChangedIsCalledForEachCompletedCard() {
    CustomStateCardService service = queuingService();

    service.refreshDue(List.of(CARD_1, CARD_2), onChanged);
    assertThat(queued).hasSize(2);
    verify(onChanged, never()).run();

    queued.get(0).run();
    assertThat(service.getResult("id-1")).isPresent();
    assertThat(service.getResult("id-2")).isEmpty();
    verify(onChanged, times(1)).run();

    queued.get(1).run();
    verify(onChanged, times(2)).run();
  }

  @Test
  void onChangedIsNotCalledIfNothingIsDue() {
    CustomStateCardService service = directService();
    service.refreshDue(List.of(CARD_1), () -> {
    });

    service.refreshDue(List.of(CARD_1), onChanged);
    service.refreshDue(List.of(), onChanged);

    verify(onChanged, never()).run();
  }

  @Test
  void refreshIntervalIsHonouredPerCard() {
    CustomStateCardService service = directService();
    service.refreshDue(List.of(CARD_1, CARD_2), onChanged);

    clock.advance(Duration.ofSeconds(59));
    service.refreshDue(List.of(CARD_1, CARD_2), onChanged);
    verify(fetcher, times(1)).fetch(CARD_1);
    verify(fetcher, times(1)).fetch(CARD_2);

    clock.advance(Duration.ofSeconds(1));
    service.refreshDue(List.of(CARD_1, CARD_2), onChanged);
    verify(fetcher, times(2)).fetch(CARD_1);
    verify(fetcher, times(1)).fetch(CARD_2);
    assertThat(service.getResult("id-1").map(CustomStateCardResult::fetchedAt)).contains(START.plusSeconds(60));
    assertThat(service.getResult("id-2").map(CustomStateCardResult::fetchedAt)).contains(START);

    clock.advance(Duration.ofSeconds(240));
    service.refreshDue(List.of(CARD_2), onChanged);
    verify(fetcher, times(2)).fetch(CARD_2);
    verify(onChanged, times(4)).run();
  }

  @Test
  void resultFromTheFutureIsDue() {
    CustomStateCardService service = directService();
    service.refreshDue(List.of(CARD_1), onChanged);

    clock.advance(Duration.ofHours(-1));
    service.refreshDue(List.of(CARD_1), onChanged);

    verify(fetcher, times(2)).fetch(CARD_1);
  }

  @Test
  void forcedRefreshIgnoresTheRefreshInterval() {
    CustomStateCardService service = directService();
    service.refreshDue(List.of(CARD_1), onChanged);

    service.refresh(CARD_1, onChanged);

    verify(fetcher, times(2)).fetch(CARD_1);
    verify(onChanged, times(2)).run();
  }

  @Test
  void onlyOneFetchPerCardIsInFlight() {
    CustomStateCardService service = queuingService();
    Runnable second = mock(Runnable.class);

    service.refreshDue(List.of(CARD_1, CARD_1), onChanged);
    service.refreshDue(List.of(CARD_1), second);
    service.refresh(CARD_1, second);
    assertThat(queued).hasSize(1);

    queued.get(0).run();
    verify(fetcher, times(1)).fetch(CARD_1);
    verify(onChanged, times(1)).run();
    verify(second, never()).run();

    // the fetch is complete, so a forced refresh starts the next one
    service.refresh(CARD_1, second);
    assertThat(queued).hasSize(2);
  }

  @Test
  void cardInFlightDoesNotDelayAnotherCard() {
    CustomStateCardService service = queuingService();
    Runnable second = mock(Runnable.class);
    service.refreshDue(List.of(CARD_1), onChanged);

    service.refreshDue(List.of(CARD_1, CARD_2), second);
    assertThat(queued).hasSize(2);
    queued.get(1).run();

    assertThat(service.getResult("id-2")).isPresent();
    assertThat(service.getResult("id-1")).isEmpty();
    verify(second, times(1)).run();
    verify(onChanged, never()).run();
  }

  @Test
  void failureReplacesThePreviousResult() {
    CustomStateCardService service = directService();
    service.refreshDue(List.of(CARD_1), onChanged);
    CustomStateCardResult failure = CustomStateCardResult.failure(Status.NOT_REACHABLE, 0, CardState.RED, START);
    when(fetcher.fetch(CARD_1)).thenReturn(failure);

    service.refresh(CARD_1, onChanged);

    assertThat(service.getResult("id-1")).contains(failure);
  }

  @Test
  void failureOfOneCardDoesNotAffectAnother() {
    CustomStateCardService service = directService();
    when(fetcher.fetch(CARD_1)).thenThrow(new IllegalStateException("unexpected"));

    service.refreshDue(List.of(CARD_1, CARD_2), onChanged);

    assertThat(service.getResult("id-1"))
        .contains(CustomStateCardResult.failure(Status.INVALID_RESPONSE, 0, CardState.YELLOW, START));
    assertThat(service.getResult("id-2")).contains(ok("value"));
    verify(onChanged, times(2)).run();
  }

  @Test
  void invalidateDropsTheResult() {
    CustomStateCardService service = directService();
    service.refreshDue(List.of(CARD_1, CARD_2), onChanged);

    service.invalidate("id-1");
    service.invalidate("unknown");

    assertThat(service.getResult("id-1")).isEmpty();
    assertThat(service.getResult("id-2")).isPresent();
    service.refreshDue(List.of(CARD_1, CARD_2), onChanged);
    verify(fetcher, times(2)).fetch(CARD_1);
    verify(fetcher, times(1)).fetch(CARD_2);
  }

  @Test
  void invalidateDiscardsTheResultOfAFetchInFlight() {
    CustomStateCardService service = queuingService();
    service.refreshDue(List.of(CARD_1), onChanged);
    when(fetcher.fetch(CARD_1)).thenReturn(ok("old definition"), ok("new definition"));

    service.invalidate("id-1");
    // the edited card is fetched right away, without waiting for the fetch of the old definition
    service.refreshDue(List.of(CARD_1), onChanged);
    assertThat(queued).hasSize(2);

    queued.get(0).run();
    assertThat(service.getResult("id-1")).isEmpty();

    queued.get(1).run();
    assertThat(service.getResult("id-1")).contains(ok("new definition"));
    verify(onChanged, times(2)).run();
  }

  @Test
  void testBypassesTheCache() {
    CardFetcher.Detail detail = new CardFetcher.Detail(ok("value"), "{ \"value\": \"value\" }");
    when(fetcher.fetchWithBody(CARD_1)).thenReturn(detail);
    CustomStateCardService service = directService();

    assertThat(service.test(CARD_1)).isEqualTo(detail);
    assertThat(service.test(CARD_1)).isEqualTo(detail);

    verify(fetcher, times(2)).fetchWithBody(CARD_1);
    assertThat(service.getResult("id-1")).isEmpty();
  }

  @Test
  void testNeverThrows() {
    when(fetcher.fetchWithBody(CARD_1)).thenThrow(new IllegalStateException("unexpected"));

    assertThat(directService().test(CARD_1)).isEqualTo(new CardFetcher.Detail(
        CustomStateCardResult.failure(Status.INVALID_RESPONSE, 0, CardState.YELLOW, START),
        null
    ));
  }

  private CustomStateCardService directService() {
    return new CustomStateCardService(fetcher, DIRECT, DIRECT, clock);
  }

  private CustomStateCardService queuingService() {
    return new CustomStateCardService(fetcher, queued::add, DIRECT, clock);
  }

  private CustomStateCardResult ok(String valueText) {
    return new CustomStateCardResult(Status.OK, 200, null, valueText, null, CardState.GREEN, null, clock.instant());
  }

  private static CustomStateCard card(String id, int refreshSeconds) {
    return new CustomStateCard(
        id,
        "Title " + id,
        "",
        "{value}",
        CardIcon.GENERIC,
        true,
        false,
        "https://example.org/" + id,
        List.of(),
        10,
        refreshSeconds,
        "value",
        "{value}",
        "",
        "{value}",
        List.of(),
        CardState.OFF,
        CardState.YELLOW,
        "",
        ""
    );
  }

  private static final class MutableClock extends Clock {

    private Instant now;

    private MutableClock(Instant now) {
      this.now = now;
    }

    void advance(Duration duration) {
      now = now.plus(duration);
    }

    @Override
    public Instant instant() {
      return now;
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }
  }
}
