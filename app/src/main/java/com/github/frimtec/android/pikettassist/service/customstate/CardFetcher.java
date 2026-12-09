package com.github.frimtec.android.pikettassist.service.customstate;

import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.TIMEOUT_SECONDS_MAX;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.TIMEOUT_SECONDS_MIN;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCardResult.NO_HTTP_STATUS;

import android.util.Log;

import com.github.frimtec.android.pikettassist.domain.CardState;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard.Header;
import com.github.frimtec.android.pikettassist.domain.CustomStateCardResult;
import com.github.frimtec.android.pikettassist.domain.CustomStateCardResult.Status;
import com.google.gson.JsonElement;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Fetches the REST resource of a custom state card and maps the response to a card result.
 */
public class CardFetcher {

  /**
   * URL policy for production: only <code>https</code> URLs are requested.
   */
  public static final Predicate<HttpUrl> HTTPS_ONLY = HttpUrl::isHttps;

  static final int MAX_BODY_BYTES = HttpJson.MAX_BODY_BYTES;
  static final int MAX_REDIRECTS = 5;

  private static final String TAG = "CardFetcher";
  private static final String HEADER_ACCEPT = "Accept";
  private static final String ACCEPT_JSON = "application/json";

  private final OkHttpClient client;
  private final Predicate<HttpUrl> urlPolicy;
  private final CardMapper mapper;
  private final Clock clock;

  /**
   * @param client    HTTP client, its connection pool is shared by all cards
   * @param urlPolicy accepts the URLs that may be requested, applied to the card URL and to every redirect target
   * @param mapper    maps the parsed response to the card result
   * @param clock     source of the fetch time
   */
  public CardFetcher(OkHttpClient client, Predicate<HttpUrl> urlPolicy, CardMapper mapper, Clock clock) {
    this.client = client;
    this.urlPolicy = urlPolicy;
    this.mapper = mapper;
    this.clock = clock;
  }

  /**
   * Performs the request synchronously. Never throws: every failure is a result.
   */
  public CustomStateCardResult fetch(CustomStateCard card) {
    return fetchWithBody(card).result();
  }

  /**
   * Like {@link #fetch(CustomStateCard)}, and also returns the response body for the test action of the editor.
   */
  public Detail fetchWithBody(CustomStateCard card) {
    try {
      return doFetch(card);
    } catch (InterruptedIOException e) {
      // includes SocketTimeoutException
      return new Detail(failure(card, Status.TIMEOUT, NO_HTTP_STATUS, e), null);
    } catch (IOException e) {
      return new Detail(failure(card, Status.NOT_REACHABLE, NO_HTTP_STATUS, e), null);
    } catch (RuntimeException e) {
      return new Detail(failure(card, Status.INVALID_RESPONSE, NO_HTTP_STATUS, e), null);
    }
  }

  /**
   * @param result the card result
   * @param body   body of a response with a success status, as received. Null if there is none:
   *               no response, an error status, or a body above the size limit.
   */
  public record Detail(CustomStateCardResult result, String body) {
  }

  static CustomStateCardResult failure(CustomStateCard card, Status status, int httpStatus, Instant fetchedAt) {
    CardState errorState = card.errorState() != null ? card.errorState() : CustomStateCard.ERROR_STATE_DEFAULT;
    return CustomStateCardResult.failure(status, httpStatus, errorState, fetchedAt);
  }

  private Detail doFetch(CustomStateCard card) throws IOException {
    HttpUrl origin = HttpUrl.parse(card.url().trim());
    if (origin == null || !urlPolicy.test(origin)) {
      Log.i(TAG, "Card URL is malformed or not allowed");
      return new Detail(failure(card, Status.NOT_REACHABLE, NO_HTTP_STATUS, clock.instant()), null);
    }
    OkHttpClient cardClient = cardClient(card);
    HttpUrl url = origin;
    for (int redirects = 0; ; redirects++) {
      try (Response response = cardClient.newCall(request(card, url, sameOrigin(origin, url))).execute()) {
        int httpStatus = response.code();
        HttpUrl target = HttpJson.redirectTarget(response, url);
        if (target != null && redirects < MAX_REDIRECTS && urlPolicy.test(target)) {
          url = target;
          continue;
        }
        if (!response.isSuccessful()) {
          // includes a redirect that is not followed
          Log.i(TAG, "HTTP " + httpStatus + " from " + HttpJson.describe(url));
          return new Detail(failure(card, Status.HTTP_ERROR, httpStatus, clock.instant()), null);
        }
        String body = HttpJson.readBody(response.body());
        JsonElement json = HttpJson.parse(body);
        if (json == null) {
          Log.i(TAG, "Invalid response from " + HttpJson.describe(url));
          return new Detail(failure(card, Status.INVALID_RESPONSE, httpStatus, clock.instant()), body);
        }
        CustomStateCardResult result = mapper.map(card, json, httpStatus, clock.instant());
        Log.d(TAG, "Fetched " + HttpJson.describe(url) + ": " + result.status());
        return new Detail(result, body);
      }
    }
  }

  private OkHttpClient cardClient(CustomStateCard card) {
    // a timeout of 0 would mean no timeout for OkHttp
    int timeoutSeconds = Math.max(TIMEOUT_SECONDS_MIN, Math.min(TIMEOUT_SECONDS_MAX, card.timeoutSeconds()));
    return client.newBuilder()
        .connectTimeout(timeoutSeconds, TimeUnit.SECONDS)
        .readTimeout(timeoutSeconds, TimeUnit.SECONDS)
        .writeTimeout(timeoutSeconds, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build();
  }

  private static Request request(CustomStateCard card, HttpUrl url, boolean withConfiguredHeaders) {
    Request.Builder builder = new Request.Builder()
        .url(url)
        .get()
        .header(HEADER_ACCEPT, ACCEPT_JSON);
    if (withConfiguredHeaders) {
      for (Header header : card.headers()) {
        String name = header.name().trim();
        if (!name.isEmpty()) {
          builder.header(name, header.value());
        }
      }
    }
    return builder.build();
  }

  /**
   * Configured headers may carry a token. They are sent only to the scheme, host, and port of the card URL.
   */
  private static boolean sameOrigin(HttpUrl origin, HttpUrl url) {
    return origin.scheme().equals(url.scheme()) && origin.host().equals(url.host()) && origin.port() == url.port();
  }

  private CustomStateCardResult failure(CustomStateCard card, Status status, int httpStatus, Exception cause) {
    // the exception message may contain the full URL, so only the type is logged
    Log.i(TAG, status + " for " + HttpJson.describe(HttpUrl.parse(card.url().trim())) + ": " + cause.getClass().getSimpleName());
    return failure(card, status, httpStatus, clock.instant());
  }
}
