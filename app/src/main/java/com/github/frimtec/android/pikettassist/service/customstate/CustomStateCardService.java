package com.github.frimtec.android.pikettassist.service.customstate;

import com.github.frimtec.android.pikettassist.domain.CustomStateCard;
import com.github.frimtec.android.pikettassist.domain.CustomStateCardResult;
import com.github.frimtec.android.pikettassist.domain.CustomStateCardResult.Status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import okhttp3.OkHttpClient;

/**
 * Fetches custom state cards off the calling thread and keeps their results in memory.
 * The cache is not persisted and is empty after process start.
 */
public class CustomStateCardService {

  private record Fetch(CustomStateCard card, Object token) {
  }

  private final CardFetcher fetcher;
  private final Executor worker;
  private final Executor callbackExecutor;
  private final Clock clock;

  private final Map<String, CustomStateCardResult> results = new ConcurrentHashMap<>();
  private final Object lock = new Object();
  /**
   * Card id to the token of its running fetch. Guarded by {@link #lock}.
   */
  private final Map<String, Object> inFlight = new HashMap<>();

  /**
   * @param fetcher          performs the request of one card
   * @param worker           runs the fetches. Must not limit the parallelism below the number of cards,
   *                         otherwise a slow card delays others.
   * @param callbackExecutor runs the <code>onChanged</code> callbacks
   * @param clock            source of the current time for the refresh interval
   */
  public CustomStateCardService(CardFetcher fetcher, Executor worker, Executor callbackExecutor, Clock clock) {
    this.fetcher = fetcher;
    this.worker = worker;
    this.callbackExecutor = callbackExecutor;
    this.clock = clock;
  }

  /**
   * Creates the service for production: <code>https</code> only, system clock, daemon worker threads.
   * At most one fetch per card is in flight, so the number of worker threads is bounded by the number of cards.
   *
   * @param client HTTP client of the application
   */
  public static CustomStateCardService create(OkHttpClient client, Executor callbackExecutor) {
    Clock clock = Clock.systemUTC();
    return new CustomStateCardService(
        new CardFetcher(client, CardFetcher.HTTPS_ONLY, new CardMapper(), clock),
        Executors.newCachedThreadPool(runnable -> {
          Thread thread = new Thread(runnable, "custom-state-card");
          thread.setDaemon(true);
          return thread;
        }),
        callbackExecutor,
        clock
    );
  }

  public Optional<CustomStateCardResult> getResult(String id) {
    return Optional.ofNullable(results.get(id));
  }

  /**
   * Fetches the cards whose result is missing or older than their refresh interval.
   * Cards with a fetch in flight are skipped.
   *
   * @param onChanged called each time a fetch started by this call is complete, not called if none was started
   */
  public void refreshDue(List<CustomStateCard> cards, Runnable onChanged) {
    start(cards, false, onChanged);
  }

  /**
   * Fetches the card regardless of the age of its result, unless a fetch is in flight.
   *
   * @param onChanged called when the fetch started by this call is complete, not called if none was started
   */
  public void refresh(CustomStateCard card, Runnable onChanged) {
    start(List.of(card), true, onChanged);
  }

  /**
   * Drops the result of a card. The result of a fetch in flight is discarded.
   */
  public void invalidate(String id) {
    synchronized (lock) {
      inFlight.remove(id);
      results.remove(id);
    }
  }

  /**
   * Fetches the card on the calling thread, bypassing the cache. Not to be called on the main thread.
   */
  public CardFetcher.Detail test(CustomStateCard card) {
    try {
      CardFetcher.Detail detail = fetcher.fetchWithBody(card);
      if (detail != null) {
        return detail;
      }
    } catch (RuntimeException e) {
      // handled below
    }
    return new CardFetcher.Detail(
        CardFetcher.failure(card, Status.INVALID_RESPONSE, CustomStateCardResult.NO_HTTP_STATUS, clock.instant()),
        null
    );
  }

  private void start(List<CustomStateCard> cards, boolean force, Runnable onChanged) {
    List<Fetch> fetches = new ArrayList<>();
    synchronized (lock) {
      Instant now = clock.instant();
      for (CustomStateCard card : cards) {
        if (!inFlight.containsKey(card.id()) && (force || isDue(card, now))) {
          Object token = new Object();
          inFlight.put(card.id(), token);
          fetches.add(new Fetch(card, token));
        }
      }
    }
    for (Fetch fetch : fetches) {
      worker.execute(() -> {
        CustomStateCardResult result = fetch(fetch.card());
        synchronized (lock) {
          // the token is gone if the card was invalidated in the meantime
          if (inFlight.remove(fetch.card().id(), fetch.token())) {
            results.put(fetch.card().id(), result);
          }
        }
        // per card, so a slow card does not delay the display of the others
        callbackExecutor.execute(onChanged);
      });
    }
  }

  private boolean isDue(CustomStateCard card, Instant now) {
    CustomStateCardResult result = results.get(card.id());
    if (result == null) {
      return true;
    }
    Duration age = Duration.between(result.fetchedAt(), now);
    // a negative age means the clock was set back
    return age.isNegative() || age.getSeconds() >= card.refreshSeconds();
  }

  private CustomStateCardResult fetch(CustomStateCard card) {
    try {
      return fetcher.fetch(card);
    } catch (RuntimeException e) {
      return CardFetcher.failure(card, Status.INVALID_RESPONSE, CustomStateCardResult.NO_HTTP_STATUS, clock.instant());
    }
  }
}
