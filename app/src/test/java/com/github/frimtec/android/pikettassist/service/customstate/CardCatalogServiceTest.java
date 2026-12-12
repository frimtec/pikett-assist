package com.github.frimtec.android.pikettassist.service.customstate;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.frimtec.android.pikettassist.domain.CardCatalog;
import com.github.frimtec.android.pikettassist.domain.CardIcon;
import com.github.frimtec.android.pikettassist.domain.CardTemplateInfo;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard.Header;
import com.github.frimtec.android.pikettassist.service.customstate.CardCatalogService.Failure;
import com.github.frimtec.android.pikettassist.service.customstate.CardCatalogService.Result;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.Predicate;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;

class CardCatalogServiceTest {

  private static final String BASE_PATH = "/frimtec/pikett-assist-cards/main/";
  private static final String TEMPLATE_PATH = "cards/global/github/github-status.json";
  private static final String TEMPLATE = """
      {
        "schemaVersion": 1,
        "meta": { "id": "github-status", "title": "GitHub status" },
        "card": {
          "title": "GitHub", "icon": "CLOUD",
          "url": "https://www.githubstatus.com/api/v2/status.json",
          "headers": [ { "name": "Authorization", "value": "Bearer secret" } ],
          "valuePath": "status.description",
          "rules": [ { "path": "status.indicator", "operator": "EQUALS", "operand": "none", "state": "GREEN" } ],
          "defaultState": "OFF", "errorState": "RED"
        }
      }
      """;
  private static final Predicate<HttpUrl> ANY_URL = url -> true;
  private static final Executor DIRECT = Runnable::run;

  private WireMockServer server;

  @BeforeEach
  void setup() {
    server = new WireMockServer(options().dynamicPort());
    server.start();
  }

  @AfterEach
  void tearDown() {
    server.stop();
  }

  @Test
  void loadIndex() {
    server.stubFor(get(urlEqualTo(BASE_PATH + "index.json")).willReturn(json(index(TEMPLATE_PATH, sha256(TEMPLATE)))));

    Result<CardCatalog> result = loadIndex(service());

    assertThat(result.isSuccess()).isTrue();
    assertThat(result.value().templates()).extracting(CardTemplateInfo::id).containsExactly("github-status");
    server.verify(1, getRequestedFor(urlEqualTo(BASE_PATH + "index.json")).withHeader("Accept", equalTo("application/json")));
  }

  @Test
  void loadIndexIsKeptInMemoryWithin5Minutes() {
    server.stubFor(get(urlEqualTo(BASE_PATH + "index.json")).willReturn(json(index(TEMPLATE_PATH, sha256(TEMPLATE)))));
    MutableClock clock = new MutableClock(Instant.parse("2026-01-01T12:00:00Z"));
    CardCatalogService service = service(clock);

    Result<CardCatalog> first = loadIndex(service);
    clock.advance(Duration.ofMinutes(4).plusSeconds(59));
    Result<CardCatalog> second = loadIndex(service);

    assertThat(second.value()).isEqualTo(first.value());
    server.verify(1, getRequestedFor(urlEqualTo(BASE_PATH + "index.json")));
  }

  @Test
  void loadIndexIsReloadedAfter5Minutes() {
    server.stubFor(get(urlEqualTo(BASE_PATH + "index.json")).willReturn(json(index(TEMPLATE_PATH, sha256(TEMPLATE)))));
    MutableClock clock = new MutableClock(Instant.parse("2026-01-01T12:00:00Z"));
    CardCatalogService service = service(clock);

    Result<CardCatalog> first = loadIndex(service);
    clock.advance(Duration.ofMinutes(5).plusSeconds(1));
    Result<CardCatalog> second = loadIndex(service);

    assertThat(second.value()).isEqualTo(first.value());
    server.verify(2, getRequestedFor(urlEqualTo(BASE_PATH + "index.json")));
  }

  @Test
  void loadIndexIsReloadedWhenClockSetBack() {
    server.stubFor(get(urlEqualTo(BASE_PATH + "index.json")).willReturn(json(index(TEMPLATE_PATH, sha256(TEMPLATE)))));
    MutableClock clock = new MutableClock(Instant.parse("2026-01-01T12:00:00Z"));
    CardCatalogService service = service(clock);

    Result<CardCatalog> first = loadIndex(service);
    clock.advance(Duration.ofMinutes(-1));
    Result<CardCatalog> second = loadIndex(service);

    assertThat(second.value()).isEqualTo(first.value());
    server.verify(2, getRequestedFor(urlEqualTo(BASE_PATH + "index.json")));
  }

  @Test
  void loadIndexFailureIsNotKept() {
    server.stubFor(get(urlEqualTo(BASE_PATH + "index.json")).willReturn(aResponse().withStatus(503)));
    CardCatalogService service = service();

    assertThat(loadIndex(service).failure()).isEqualTo(Failure.HTTP_ERROR);

    server.stubFor(get(urlEqualTo(BASE_PATH + "index.json")).willReturn(json(index(TEMPLATE_PATH, sha256(TEMPLATE)))));
    assertThat(loadIndex(service).isSuccess()).isTrue();
  }

  @Test
  void loadIndexBaseUrlWithoutTrailingSlash() {
    server.stubFor(get(urlEqualTo(BASE_PATH + "index.json")).willReturn(json(index(TEMPLATE_PATH, sha256(TEMPLATE)))));
    String base = server.baseUrl() + BASE_PATH;

    CardCatalogService service = service(HttpUrl.get(base.substring(0, base.length() - 1)), ANY_URL, Duration.ofSeconds(5));

    assertThat(loadIndex(service).isSuccess()).isTrue();
  }

  @Test
  void loadIndexNewerVersion() {
    server.stubFor(get(urlEqualTo(BASE_PATH + "index.json")).willReturn(json("{\"version\": 2, \"templates\": []}")));

    assertThat(loadIndex(service()).failure()).isEqualTo(Failure.APP_UPDATE_REQUIRED);
  }

  @ParameterizedTest
  @ValueSource(strings = {"not json", "{\"version\": 1} trailing", "[]", "{}"})
  void loadIndexInvalidJson(String body) {
    server.stubFor(get(urlEqualTo(BASE_PATH + "index.json")).willReturn(json(body)));

    assertThat(loadIndex(service()).failure()).isEqualTo(Failure.INVALID_RESPONSE);
  }

  @Test
  void loadIndexOversizeBody() {
    String body = "{\"version\": 1, \"templates\": [], \"padding\": \"" + "x".repeat(HttpJson.MAX_BODY_BYTES) + "\"}";
    server.stubFor(get(urlEqualTo(BASE_PATH + "index.json")).willReturn(json(body)));

    assertThat(loadIndex(service()).failure()).isEqualTo(Failure.INVALID_RESPONSE);
  }

  @Test
  void loadIndexTimeout() {
    server.stubFor(get(urlEqualTo(BASE_PATH + "index.json")).willReturn(json("{\"version\": 1}").withFixedDelay(2_000)));

    CardCatalogService service = service(HttpUrl.get(server.baseUrl() + BASE_PATH), ANY_URL, Duration.ofMillis(300));

    assertThat(loadIndex(service).failure()).isEqualTo(Failure.TIMEOUT);
  }

  @Test
  void loadIndexNotReachable() throws IOException {
    int port;
    try (ServerSocket socket = new ServerSocket(0)) {
      port = socket.getLocalPort();
    }

    CardCatalogService service = service(HttpUrl.get("http://localhost:" + port + BASE_PATH), ANY_URL, Duration.ofSeconds(5));

    assertThat(loadIndex(service).failure()).isEqualTo(Failure.NOT_REACHABLE);
  }

  @Test
  void loadIndexUrlPolicyIsApplied() {
    server.stubFor(get(urlEqualTo(BASE_PATH + "index.json")).willReturn(json(index(TEMPLATE_PATH, sha256(TEMPLATE)))));

    CardCatalogService service = service(HttpUrl.get(server.baseUrl() + BASE_PATH), CardFetcher.HTTPS_ONLY, Duration.ofSeconds(5));

    assertThat(loadIndex(service).failure()).isEqualTo(Failure.NOT_REACHABLE);
    assertThat(server.getAllServeEvents()).isEmpty();
  }

  @Test
  void loadIndexWithoutBaseUrl() {
    assertThat(loadIndex(service(null, ANY_URL, Duration.ofSeconds(5))).failure()).isEqualTo(Failure.NOT_REACHABLE);
  }

  @Test
  void loadIndexFollowsAllowedRedirect() {
    server.stubFor(get(urlEqualTo(BASE_PATH + "index.json")).willReturn(aResponse().withStatus(302).withHeader("Location", "/moved/index.json")));
    server.stubFor(get(urlEqualTo("/moved/index.json")).willReturn(json(index(TEMPLATE_PATH, sha256(TEMPLATE)))));

    assertThat(loadIndex(service()).isSuccess()).isTrue();
  }

  @Test
  void loadIndexDoesNotFollowRedirectRejectedByPolicy() {
    server.stubFor(get(urlEqualTo(BASE_PATH + "index.json")).willReturn(aResponse().withStatus(302).withHeader("Location", "/moved/index.json")));
    server.stubFor(get(urlEqualTo("/moved/index.json")).willReturn(json(index(TEMPLATE_PATH, sha256(TEMPLATE)))));
    Predicate<HttpUrl> notMoved = url -> !url.encodedPath().startsWith("/moved");

    CardCatalogService service = service(HttpUrl.get(server.baseUrl() + BASE_PATH), notMoved, Duration.ofSeconds(5));

    assertThat(loadIndex(service).failure()).isEqualTo(Failure.HTTP_ERROR);
    server.verify(0, getRequestedFor(urlEqualTo("/moved/index.json")));
  }

  @Test
  void loadIndexStopsAfterMaxRedirects() {
    server.stubFor(get(urlEqualTo(BASE_PATH + "index.json")).willReturn(aResponse().withStatus(302).withHeader("Location", BASE_PATH + "index.json")));

    assertThat(loadIndex(service()).failure()).isEqualTo(Failure.HTTP_ERROR);
    server.verify(CardCatalogService.MAX_REDIRECTS + 1, getRequestedFor(urlEqualTo(BASE_PATH + "index.json")));
  }

  @Test
  void callbackRunsOnCallbackExecutor() {
    server.stubFor(get(urlEqualTo(BASE_PATH + "index.json")).willReturn(json(index(TEMPLATE_PATH, sha256(TEMPLATE)))));
    List<Runnable> worker = new ArrayList<>();
    List<Runnable> callbacks = new ArrayList<>();
    List<Result<CardCatalog>> results = new ArrayList<>();
    CardCatalogService service = new CardCatalogService(
        new OkHttpClient(), ANY_URL, HttpUrl.get(server.baseUrl() + BASE_PATH), Duration.ofSeconds(5), worker::add, callbacks::add, () -> "new-id");

    service.loadIndex(results::add);
    assertThat(server.getAllServeEvents()).isEmpty();
    worker.forEach(Runnable::run);
    assertThat(results).isEmpty();
    callbacks.forEach(Runnable::run);

    assertThat(results).hasSize(1);
    assertThat(results.get(0).isSuccess()).isTrue();
  }

  @Test
  void loadTemplate() {
    server.stubFor(get(urlEqualTo(BASE_PATH + TEMPLATE_PATH)).willReturn(json(TEMPLATE)));

    Result<CustomStateCard> result = loadTemplate(service(), info(TEMPLATE_PATH, sha256(TEMPLATE)));

    assertThat(result.isSuccess()).isTrue();
    CustomStateCard card = result.value();
    assertThat(card.id()).isEqualTo("new-id");
    assertThat(card.enabled()).isTrue();
    assertThat(card.title()).isEqualTo("GitHub");
    assertThat(card.icon()).isEqualTo(CardIcon.CLOUD);
    assertThat(card.url()).isEqualTo("https://www.githubstatus.com/api/v2/status.json");
    assertThat(card.headers()).containsExactly(new Header("Authorization", ""));
    assertThat(new CustomStateCardValidator().validate(card)).isEmpty();
  }

  @Test
  void loadTemplateShaMismatch() {
    server.stubFor(get(urlEqualTo(BASE_PATH + TEMPLATE_PATH)).willReturn(json(TEMPLATE)));

    Result<CustomStateCard> result = loadTemplate(service(), info(TEMPLATE_PATH, sha256(TEMPLATE + " ")));

    assertThat(result.failure()).isEqualTo(Failure.INTEGRITY_ERROR);
  }

  @Test
  void loadTemplateNewerVersion() {
    String template = TEMPLATE.replace("\"schemaVersion\": 1", "\"schemaVersion\": 2");
    server.stubFor(get(urlEqualTo(BASE_PATH + TEMPLATE_PATH)).willReturn(json(template)));

    assertThat(loadTemplate(service(), info(TEMPLATE_PATH, sha256(template))).failure()).isEqualTo(Failure.APP_UPDATE_REQUIRED);
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "not json",
      "[]",
      "{\"card\": {\"title\": \"T\", \"url\": \"https://example.org\"}}",
      "{\"schemaVersion\": \"1\", \"card\": {\"title\": \"T\", \"url\": \"https://example.org\"}}",
      "{\"schemaVersion\": 1}",
      "{\"schemaVersion\": 1, \"card\": []}",
      "{\"schemaVersion\": 1, \"card\": {\"title\": \"T\"}}"
  })
  void loadTemplateInvalid(String template) {
    server.stubFor(get(urlEqualTo(BASE_PATH + TEMPLATE_PATH)).willReturn(json(template)));

    assertThat(loadTemplate(service(), info(TEMPLATE_PATH, sha256(template))).failure()).isEqualTo(Failure.INVALID_RESPONSE);
  }

  @Test
  void loadTemplateHttpError() {
    server.stubFor(get(urlEqualTo(BASE_PATH + TEMPLATE_PATH)).willReturn(aResponse().withStatus(404)));

    assertThat(loadTemplate(service(), info(TEMPLATE_PATH, sha256(TEMPLATE))).failure()).isEqualTo(Failure.HTTP_ERROR);
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "../index.json",
      "cards/../../secret.json",
      "cards/./a.json",
      "/cards/a.json",
      "//evil.example.org/a.json",
      "https://evil.example.org/a.json",
      "cards\\a.json",
      "cards/%2e%2e/a.json",
      "cards/a.json?x=1",
      "cards/a.json#x",
      "cards/a.txt",
      "cards//a.json",
      ".hidden.json",
      ""
  })
  void loadTemplatePathEscapingBaseUrl(String path) {
    server.stubFor(get(urlEqualTo(BASE_PATH + TEMPLATE_PATH)).willReturn(json(TEMPLATE)));

    assertThat(loadTemplate(service(), info(path, sha256(TEMPLATE))).failure()).isEqualTo(Failure.INVALID_RESPONSE);
    assertThat(server.getAllServeEvents()).isEmpty();
  }

  @Test
  void resolve() {
    HttpUrl base = HttpUrl.get("https://raw.githubusercontent.com/frimtec/pikett-assist-cards/main/");

    assertThat(CardCatalogService.resolve(base, "cards/ch/sbb/incidents.v2.json"))
        .isEqualTo(HttpUrl.get("https://raw.githubusercontent.com/frimtec/pikett-assist-cards/main/cards/ch/sbb/incidents.v2.json"));
    assertThat(CardCatalogService.resolve(base, "../other/a.json")).isNull();
    assertThat(CardCatalogService.resolve(base, null)).isNull();
    assertThat(CardCatalogService.resolve(null, "cards/a.json")).isNull();
  }

  private CardCatalogService service() {
    return service(HttpUrl.get(server.baseUrl() + BASE_PATH), ANY_URL, Duration.ofSeconds(5));
  }

  private CardCatalogService service(Clock clock) {
    return service(HttpUrl.get(server.baseUrl() + BASE_PATH), ANY_URL, Duration.ofSeconds(5), clock);
  }

  private static CardCatalogService service(HttpUrl baseUrl, Predicate<HttpUrl> urlPolicy, Duration timeout) {
    return service(baseUrl, urlPolicy, timeout, Clock.systemUTC());
  }

  private static CardCatalogService service(HttpUrl baseUrl, Predicate<HttpUrl> urlPolicy, Duration timeout, Clock clock) {
    return new CardCatalogService(new OkHttpClient(), urlPolicy, baseUrl, timeout, DIRECT, DIRECT, () -> "new-id", clock);
  }

  private static final class MutableClock extends Clock {
    private Instant now;
    private final ZoneId zone;

    private MutableClock(Instant now) {
      this(now, ZoneOffset.UTC);
    }

    private MutableClock(Instant now, ZoneId zone) {
      this.now = now;
      this.zone = zone;
    }

    private void advance(Duration duration) {
      this.now = this.now.plus(duration);
    }

    @Override
    public ZoneId getZone() {
      return zone;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return new MutableClock(now, zone);
    }

    @Override
    public Instant instant() {
      return now;
    }
  }

  private static Result<CardCatalog> loadIndex(CardCatalogService service) {
    List<Result<CardCatalog>> results = new ArrayList<>();
    service.loadIndex(results::add);
    assertThat(results).hasSize(1);
    return results.get(0);
  }

  private static Result<CustomStateCard> loadTemplate(CardCatalogService service, CardTemplateInfo template) {
    List<Result<CustomStateCard>> results = new ArrayList<>();
    service.loadTemplate(template, results::add);
    assertThat(results).hasSize(1);
    return results.get(0);
  }

  private static CardTemplateInfo info(String path, String sha256) {
    return new CardTemplateInfo("github-status", "GitHub status", "", "global", "GitHub", "Status page", List.of(), "en", "", false, "", "", "", "", path, sha256);
  }

  private static String index(String path, String sha256) {
    return "{\"version\": 1, \"templates\": [ {\"id\": \"github-status\", \"title\": \"GitHub status\", \"path\": \"" + path + "\", \"sha256\": \"" + sha256 + "\"} ]}";
  }

  private static ResponseDefinitionBuilder json(String body) {
    return aResponse().withStatus(200).withHeader("Content-Type", "application/json").withBody(body);
  }

  private static String sha256(String text) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
