package com.github.frimtec.android.pikettassist.service.customstate;

import android.util.Log;

import com.github.frimtec.android.pikettassist.domain.CardCatalog;
import com.github.frimtec.android.pikettassist.domain.CardTemplateInfo;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard;
import com.github.frimtec.android.pikettassist.domain.CustomStateCards;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Loads the index and the templates of the card catalog off the calling thread.
 * Nothing is fetched without a call. The index is kept in memory for the lifetime of the process.
 * Templates are untrusted input: they are size limited, parsed strictly, checked against the SHA-256 of the index,
 * and parsed into a card with the limits of a persisted card and without header values.
 */
public class CardCatalogService {

  /**
   * Reason why the index or a template could not be loaded.
   */
  public enum Failure {
    NOT_REACHABLE,
    TIMEOUT,
    HTTP_ERROR,
    INVALID_RESPONSE,
    /**
     * The template does not match the SHA-256 of the index.
     */
    INTEGRITY_ERROR,
    /**
     * The index or the template has a version that this app does not support.
     */
    APP_UPDATE_REQUIRED
  }

  /**
   * @param value   the loaded value, null on failure
   * @param failure the reason of the failure, null on success
   */
  public record Result<T>(T value, Failure failure) {

    static <T> Result<T> success(T value) {
      return new Result<>(value, null);
    }

    static <T> Result<T> failed(Failure failure) {
      return new Result<>(null, failure);
    }

    public boolean isSuccess() {
      return failure == null;
    }
  }

  public static final int TEMPLATE_VERSION = 1;
  public static final String INDEX_PATH = "index.json";

  static final Duration TIMEOUT = Duration.ofSeconds(10);
  static final int MAX_REDIRECTS = 5;

  private static final String TAG = "CardCatalogService";
  private static final String HEADER_ACCEPT = "Accept";
  private static final String ACCEPT_JSON = "application/json";
  /**
   * Relative path of a template file: segments of safe characters that do not start with a dot, ending in ".json".
   */
  private static final Pattern TEMPLATE_PATH = Pattern.compile("(?:[A-Za-z0-9_-][A-Za-z0-9_.-]*/)*[A-Za-z0-9_-][A-Za-z0-9_.-]*\\.json");

  public static final Duration INDEX_CACHE_DURATION = Duration.ofMinutes(5);

  private record CachedIndex(CardCatalog catalog, Instant fetchedAt) {
  }

  private final OkHttpClient client;
  private final Predicate<HttpUrl> urlPolicy;
  private final HttpUrl baseUrl;
  private final Executor worker;
  private final Executor callbackExecutor;
  private final Supplier<String> idGenerator;
  private final Clock clock;

  private final AtomicReference<CachedIndex> index = new AtomicReference<>();

  /**
   * @param client           HTTP client, shared with the card fetch
   * @param urlPolicy        accepts the URLs that may be requested, applied to every request and redirect target
   * @param baseUrl          base URL of the catalog, the index and all templates are below it. Null if not configured.
   * @param timeout          timeout of one request
   * @param worker           runs the requests
   * @param callbackExecutor runs the callbacks
   * @param idGenerator      creates the id of an imported card
   */
  public CardCatalogService(
      OkHttpClient client,
      Predicate<HttpUrl> urlPolicy,
      HttpUrl baseUrl,
      Duration timeout,
      Executor worker,
      Executor callbackExecutor,
      Supplier<String> idGenerator
  ) {
    this(client, urlPolicy, baseUrl, timeout, worker, callbackExecutor, idGenerator, Clock.systemUTC());
  }

  /**
   * @param client           HTTP client, shared with the card fetch
   * @param urlPolicy        accepts the URLs that may be requested, applied to every request and redirect target
   * @param baseUrl          base URL of the catalog, the index and all templates are below it. Null if not configured.
   * @param timeout          timeout of one request
   * @param worker           runs the requests
   * @param callbackExecutor runs the callbacks
   * @param idGenerator      creates the id of an imported card
   * @param clock            source of time for the index cache duration
   */
  public CardCatalogService(
      OkHttpClient client,
      Predicate<HttpUrl> urlPolicy,
      HttpUrl baseUrl,
      Duration timeout,
      Executor worker,
      Executor callbackExecutor,
      Supplier<String> idGenerator,
      Clock clock
  ) {
    this.client = client.newBuilder()
        .connectTimeout(timeout)
        .readTimeout(timeout)
        .writeTimeout(timeout)
        .callTimeout(timeout)
        .followRedirects(false)
        .followSslRedirects(false)
        .build();
    this.urlPolicy = urlPolicy;
    this.baseUrl = baseUrl != null ? directory(baseUrl) : null;
    this.worker = worker;
    this.callbackExecutor = callbackExecutor;
    this.idGenerator = idGenerator;
    this.clock = clock;
  }

  /**
   * Creates the service for production: <code>https</code> only, 10 s timeout, one daemon worker thread.
   *
   * @param catalogUrl base URL of the catalog
   */
  public static CardCatalogService create(OkHttpClient client, String catalogUrl, Executor callbackExecutor) {
    return new CardCatalogService(
        client,
        CardFetcher.HTTPS_ONLY,
        HttpUrl.parse(catalogUrl),
        TIMEOUT,
        Executors.newSingleThreadExecutor(runnable -> {
          Thread thread = new Thread(runnable, "card-catalog");
          thread.setDaemon(true);
          return thread;
        }),
        callbackExecutor,
        () -> UUID.randomUUID().toString()
    );
  }

  /**
   * Loads the index, or takes it from memory if it was loaded before.
   * A failure is not kept, the next call loads again.
   */
  public void loadIndex(Consumer<Result<CardCatalog>> callback) {
    run(this::index, callback);
  }

  /**
   * Loads a template and parses it into a new, enabled card with a new id and empty header values.
   * The card is not saved.
   */
  public void loadTemplate(CardTemplateInfo template, Consumer<Result<CustomStateCard>> callback) {
    run(() -> template(template), callback);
  }

  /**
   * @return the URL of the template file, null if the path is not a plain relative path below the base URL
   */
  static HttpUrl resolve(HttpUrl baseUrl, String path) {
    if (baseUrl == null || path == null || !TEMPLATE_PATH.matcher(path).matches()) {
      return null;
    }
    HttpUrl url = baseUrl.resolve(path);
    if (url == null
        || !url.scheme().equals(baseUrl.scheme())
        || !url.host().equals(baseUrl.host())
        || url.port() != baseUrl.port()
        || !url.encodedPath().startsWith(baseUrl.encodedPath())) {
      return null;
    }
    return url;
  }

  private <T> void run(Supplier<Result<T>> task, Consumer<Result<T>> callback) {
    worker.execute(() -> {
      Result<T> result;
      try {
        result = task.get();
      } catch (RuntimeException e) {
        Log.w(TAG, "Catalog request failed: " + e.getClass().getSimpleName());
        result = Result.failed(Failure.INVALID_RESPONSE);
      }
      Result<T> finalResult = result;
      callbackExecutor.execute(() -> callback.accept(finalResult));
    });
  }

  private Result<CardCatalog> index() {
    Instant now = clock.instant();
    CachedIndex cached = index.get();
    if (cached != null) {
      Duration age = Duration.between(cached.fetchedAt(), now);
      if (!age.isNegative() && age.compareTo(INDEX_CACHE_DURATION) <= 0) {
        return Result.success(cached.catalog());
      }
    }
    HttpUrl url = baseUrl != null ? baseUrl.resolve(INDEX_PATH) : null;
    Result<byte[]> body = get(url);
    if (!body.isSuccess()) {
      return Result.failed(body.failure());
    }
    Optional<CardCatalog> catalog = CardCatalog.parse(HttpJson.parse(new String(body.value(), StandardCharsets.UTF_8)));
    if (catalog.isEmpty()) {
      Log.i(TAG, "Invalid catalog index");
      return Result.failed(Failure.INVALID_RESPONSE);
    }
    if (catalog.get().appUpdateRequired()) {
      Log.i(TAG, "Catalog index version not supported");
      return Result.failed(Failure.APP_UPDATE_REQUIRED);
    }
    index.set(new CachedIndex(catalog.get(), now));
    return Result.success(catalog.get());
  }

  private Result<CustomStateCard> template(CardTemplateInfo template) {
    HttpUrl url = resolve(baseUrl, template.path());
    if (url == null) {
      Log.w(TAG, "Template path not allowed: " + template.id());
      return Result.failed(Failure.INVALID_RESPONSE);
    }
    Result<byte[]> body = get(url);
    if (!body.isSuccess()) {
      return Result.failed(body.failure());
    }
    if (!sha256(body.value()).equals(template.sha256())) {
      Log.w(TAG, "Template does not match the catalog index: " + template.id());
      return Result.failed(Failure.INTEGRITY_ERROR);
    }
    JsonElement json = HttpJson.parse(new String(body.value(), StandardCharsets.UTF_8));
    if (json == null || !json.isJsonObject()) {
      Log.i(TAG, "Invalid template: " + template.id());
      return Result.failed(Failure.INVALID_RESPONSE);
    }
    JsonObject document = json.getAsJsonObject();
    int version = schemaVersion(document);
    if (version > TEMPLATE_VERSION) {
      Log.i(TAG, "Template version not supported: " + template.id());
      return Result.failed(Failure.APP_UPDATE_REQUIRED);
    }
    JsonElement card = document.get("card");
    Optional<CustomStateCard> parsed = version >= 1 && card != null && card.isJsonObject()
        ? CustomStateCards.parseTemplateCard(card.getAsJsonObject(), idGenerator.get())
        : Optional.empty();
    if (parsed.isEmpty()) {
      Log.i(TAG, "Invalid template: " + template.id());
      return Result.failed(Failure.INVALID_RESPONSE);
    }
    return Result.success(parsed.get());
  }

  /**
   * Performs a GET request, following redirects allowed by the URL policy.
   *
   * @return the body of a successful response within the size limit
   */
  private Result<byte[]> get(HttpUrl origin) {
    if (origin == null || !urlPolicy.test(origin)) {
      Log.i(TAG, "Catalog URL is malformed or not allowed");
      return Result.failed(Failure.NOT_REACHABLE);
    }
    HttpUrl url = origin;
    try {
      for (int redirects = 0; ; redirects++) {
        Request request = new Request.Builder().url(url).get().header(HEADER_ACCEPT, ACCEPT_JSON).build();
        try (Response response = client.newCall(request).execute()) {
          HttpUrl target = HttpJson.redirectTarget(response, url);
          if (target != null && redirects < MAX_REDIRECTS && urlPolicy.test(target)) {
            url = target;
            continue;
          }
          if (!response.isSuccessful()) {
            // includes a redirect that is not followed
            Log.i(TAG, "HTTP " + response.code() + " from " + HttpJson.describe(url));
            return Result.failed(Failure.HTTP_ERROR);
          }
          byte[] body = HttpJson.readBytes(response.body());
          if (body == null) {
            Log.i(TAG, "Missing or oversized response from " + HttpJson.describe(url));
            return Result.failed(Failure.INVALID_RESPONSE);
          }
          return Result.success(body);
        }
      }
    } catch (InterruptedIOException e) {
      // includes SocketTimeoutException
      Log.i(TAG, "Timeout for " + HttpJson.describe(url));
      return Result.failed(Failure.TIMEOUT);
    } catch (IOException e) {
      // the exception message may contain the full URL, so only the type is logged
      Log.i(TAG, "Not reachable " + HttpJson.describe(url) + ": " + e.getClass().getSimpleName());
      return Result.failed(Failure.NOT_REACHABLE);
    }
  }

  /**
   * @return the schema version, 0 if missing or not a number
   */
  private static int schemaVersion(JsonObject document) {
    JsonElement version = document.get("schemaVersion");
    if (version == null || !version.isJsonPrimitive()) {
      return 0;
    }
    JsonPrimitive primitive = version.getAsJsonPrimitive();
    return primitive.isNumber() ? (int) Math.max(0, Math.min(Integer.MAX_VALUE, primitive.getAsDouble())) : 0;
  }

  private static String sha256(byte[] bytes) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
      StringBuilder hex = new StringBuilder(digest.length * 2);
      for (byte b : digest) {
        hex.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
      }
      return hex.toString();
    } catch (NoSuchAlgorithmException e) {
      // SHA-256 is mandatory on every Java and Android platform
      throw new IllegalStateException(e);
    }
  }

  /**
   * @return the URL with a path ending in "/", so relative paths resolve below it
   */
  private static HttpUrl directory(HttpUrl url) {
    String path = url.encodedPath();
    return path.endsWith("/") ? url : url.newBuilder().encodedPath(path + "/").build();
  }
}
