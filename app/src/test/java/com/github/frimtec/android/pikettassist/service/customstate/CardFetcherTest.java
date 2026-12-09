package com.github.frimtec.android.pikettassist.service.customstate;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.frimtec.android.pikettassist.domain.CardIcon;
import com.github.frimtec.android.pikettassist.domain.CardState;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard.Header;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard.Rule;
import com.github.frimtec.android.pikettassist.domain.CustomStateCardResult;
import com.github.frimtec.android.pikettassist.domain.CustomStateCardResult.Status;
import com.github.frimtec.android.pikettassist.domain.RuleOperator;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.google.gson.JsonElement;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.ServerSocket;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.Predicate;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;

class CardFetcherTest {

  private static final Instant FETCHED_AT = Instant.parse("2026-12-07T10:15:30Z");
  private static final String TOKEN = "Bearer token-1";
  private static final List<Header> HEADERS = List.of(new Header("Authorization", TOKEN), new Header(" X-Team ", "a"));
  private static final String JSON = "{ \"status\": \"UP\", \"open\": 3 }";

  private final OkHttpClient client = new OkHttpClient();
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
  void successWithJson() {
    server.stubFor(get(urlEqualTo("/summary?team=a")).willReturn(json(JSON)));

    CustomStateCardResult result = fetcher().fetch(card(url("/summary?team=a")));

    assertThat(result).isEqualTo(new CustomStateCardResult(Status.OK, 200, null, "3 open", null, CardState.GREEN, null, FETCHED_AT));
  }

  @Test
  void acceptAndConfiguredHeadersAreSent() {
    server.stubFor(get(urlEqualTo("/summary")).willReturn(json(JSON)));

    fetcher().fetch(card(url("/summary")));

    server.verify(1, getRequestedFor(urlEqualTo("/summary"))
        .withHeader("Accept", equalTo("application/json"))
        .withHeader("Authorization", equalTo(TOKEN))
        .withHeader("X-Team", equalTo("a")));
  }

  @ParameterizedTest
  @ValueSource(ints = {400, 404, 500})
  void httpError(int httpStatus) {
    server.stubFor(get(urlEqualTo("/summary")).willReturn(aResponse().withStatus(httpStatus).withBody(JSON)));

    CustomStateCardResult result = fetcher().fetch(card(url("/summary")));

    assertThat(result).isEqualTo(failure(Status.HTTP_ERROR, httpStatus));
  }

  @Test
  void timeout() {
    server.stubFor(get(urlEqualTo("/summary")).willReturn(json(JSON).withFixedDelay(3000)));

    CustomStateCardResult result = fetcher().fetch(card(url("/summary")));

    assertThat(result).isEqualTo(failure(Status.TIMEOUT, 0));
  }

  @ParameterizedTest
  @ValueSource(strings = {"<html>not json</html>", "OK", "", "{ \"status\": ", "{} {}", "{ status: 'UP' }"})
  void bodyIsNotJson(String body) {
    server.stubFor(get(urlEqualTo("/summary")).willReturn(aResponse().withStatus(200).withBody(body)));

    CustomStateCardResult result = fetcher().fetch(card(url("/summary")));

    assertThat(result).isEqualTo(failure(Status.INVALID_RESPONSE, 200));
  }

  @Test
  void fetchWithBodyReturnsTheBodyOfASuccessResponse() {
    server.stubFor(get(urlEqualTo("/summary")).willReturn(json(JSON)));

    CardFetcher.Detail detail = fetcher().fetchWithBody(card(url("/summary")));

    assertThat(detail.result().status()).isEqualTo(Status.OK);
    assertThat(detail.body()).isEqualTo(JSON);
  }

  @Test
  void fetchWithBodyReturnsTheBodyThatIsNotJson() {
    server.stubFor(get(urlEqualTo("/summary")).willReturn(aResponse().withStatus(200).withBody("<html>not json</html>")));

    CardFetcher.Detail detail = fetcher().fetchWithBody(card(url("/summary")));

    assertThat(detail.result()).isEqualTo(failure(Status.INVALID_RESPONSE, 200));
    assertThat(detail.body()).isEqualTo("<html>not json</html>");
  }

  @Test
  void fetchWithBodyHasNoBodyForAFailure() {
    server.stubFor(get(urlEqualTo("/summary")).willReturn(aResponse().withStatus(500).withBody(JSON)));

    CardFetcher.Detail detail = fetcher().fetchWithBody(card(url("/summary")));

    assertThat(detail.result()).isEqualTo(failure(Status.HTTP_ERROR, 500));
    assertThat(detail.body()).isNull();
  }

  @Test
  void bodyAtTheSizeLimitIsAccepted() {
    server.stubFor(get(urlEqualTo("/summary")).willReturn(json(jsonOfSize(CardFetcher.MAX_BODY_BYTES))));

    CustomStateCardResult result = fetcher().fetch(card(url("/summary"), ""));

    assertThat(result.status()).isEqualTo(Status.OK);
  }

  @Test
  void bodyAboveTheSizeLimitIsRejected() {
    server.stubFor(get(urlEqualTo("/summary")).willReturn(json(jsonOfSize(CardFetcher.MAX_BODY_BYTES + 1))));

    CustomStateCardResult result = fetcher().fetch(card(url("/summary"), ""));

    assertThat(result).isEqualTo(failure(Status.INVALID_RESPONSE, 200));
  }

  @Test
  void mappingErrorIsReported() {
    server.stubFor(get(urlEqualTo("/summary")).willReturn(json("{ \"other\": 1 }")));

    CustomStateCardResult result = fetcher().fetch(card(url("/summary")));

    assertThat(result).isEqualTo(failure(Status.NO_VALUE, 200));
  }

  @Test
  void redirectToTheSameOriginIsFollowedWithConfiguredHeaders() {
    server.stubFor(get(urlEqualTo("/moved")).willReturn(redirect("/summary")));
    server.stubFor(get(urlEqualTo("/summary")).willReturn(json(JSON)));

    CustomStateCardResult result = fetcher().fetch(card(url("/moved")));

    assertThat(result.status()).isEqualTo(Status.OK);
    assertThat(result.valueText()).isEqualTo("3 open");
    server.verify(1, getRequestedFor(urlEqualTo("/summary"))
        .withHeader("Accept", equalTo("application/json"))
        .withHeader("Authorization", equalTo(TOKEN)));
  }

  @Test
  void redirectToAnotherHostIsFollowedWithoutConfiguredHeaders() {
    // the card URL uses the host "localhost"
    server.stubFor(get(urlEqualTo("/moved")).willReturn(redirect("http://127.0.0.1:" + server.port() + "/summary")));
    server.stubFor(get(urlEqualTo("/summary")).willReturn(json(JSON)));

    CustomStateCardResult result = fetcher().fetch(card(url("/moved")));

    assertThat(result.status()).isEqualTo(Status.OK);
    server.verify(1, getRequestedFor(urlEqualTo("/moved")).withHeader("Authorization", equalTo(TOKEN)));
    server.verify(1, getRequestedFor(urlEqualTo("/summary"))
        .withHeader("Accept", equalTo("application/json"))
        .withoutHeader("Authorization")
        .withoutHeader("X-Team"));
  }

  @Test
  void redirectRejectedByTheUrlPolicyIsNotFollowed() {
    server.stubFor(get(urlEqualTo("/moved")).willReturn(redirect("/forbidden")));
    server.stubFor(get(urlEqualTo("/forbidden")).willReturn(json(JSON)));

    CustomStateCardResult result = fetcher(url -> !url.encodedPath().equals("/forbidden")).fetch(card(url("/moved")));

    assertThat(result).isEqualTo(failure(Status.HTTP_ERROR, 302));
    server.verify(0, getRequestedFor(urlEqualTo("/forbidden")));
  }

  @Test
  void redirectWithoutLocationIsAnHttpError() {
    server.stubFor(get(urlEqualTo("/moved")).willReturn(aResponse().withStatus(302)));

    CustomStateCardResult result = fetcher().fetch(card(url("/moved")));

    assertThat(result).isEqualTo(failure(Status.HTTP_ERROR, 302));
  }

  @Test
  void redirectLoopEndsAfterTheMaximumNumberOfRedirects() {
    server.stubFor(get(urlEqualTo("/loop")).willReturn(redirect("/loop")));

    CustomStateCardResult result = fetcher().fetch(card(url("/loop")));

    assertThat(result).isEqualTo(failure(Status.HTTP_ERROR, 302));
    server.verify(CardFetcher.MAX_REDIRECTS + 1, getRequestedFor(urlEqualTo("/loop")));
  }

  @Test
  void connectionRefused() throws IOException {
    int closedPort;
    try (ServerSocket socket = new ServerSocket(0)) {
      closedPort = socket.getLocalPort();
    }

    CustomStateCardResult result = fetcher().fetch(card("http://localhost:" + closedPort + "/summary"));

    assertThat(result).isEqualTo(failure(Status.NOT_REACHABLE, 0));
  }

  @Test
  void cardUrlRejectedByTheUrlPolicyIsNotRequested() {
    server.stubFor(get(urlEqualTo("/summary")).willReturn(json(JSON)));

    CustomStateCardResult result = new CardFetcher(client, CardFetcher.HTTPS_ONLY, new CardMapper(), clock())
        .fetch(card(url("/summary")));

    assertThat(result).isEqualTo(failure(Status.NOT_REACHABLE, 0));
    server.verify(0, getRequestedFor(urlEqualTo("/summary")));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "not a url", "ftp://localhost/summary"})
  void malformedCardUrl(String url) {
    assertThat(fetcher().fetch(card(url))).isEqualTo(failure(Status.NOT_REACHABLE, 0));
  }

  @Test
  void httpsOnlyPolicy() {
    assertThat(CardFetcher.HTTPS_ONLY.test(HttpUrl.get("https://example.org/a"))).isTrue();
    assertThat(CardFetcher.HTTPS_ONLY.test(HttpUrl.get("http://example.org/a"))).isFalse();
  }

  @Test
  void unexpectedExceptionIsAnInvalidResponse() {
    server.stubFor(get(urlEqualTo("/summary")).willReturn(json(JSON)));
    CardMapper failingMapper = new CardMapper() {
      @Override
      public CustomStateCardResult map(CustomStateCard card, JsonElement response, int httpStatus, Instant fetchedAt) {
        throw new IllegalStateException("unexpected");
      }
    };

    CustomStateCardResult result = new CardFetcher(client, url -> true, failingMapper, clock()).fetch(card(url("/summary")));

    assertThat(result).isEqualTo(failure(Status.INVALID_RESPONSE, 0));
  }

  private CardFetcher fetcher() {
    return fetcher(url -> true);
  }

  private CardFetcher fetcher(Predicate<HttpUrl> urlPolicy) {
    return new CardFetcher(client, urlPolicy, new CardMapper(), clock());
  }

  private static Clock clock() {
    return Clock.fixed(FETCHED_AT, ZoneOffset.UTC);
  }

  private String url(String pathAndQuery) {
    return "http://localhost:" + server.port() + pathAndQuery;
  }

  private static ResponseDefinitionBuilder json(String body) {
    return aResponse().withStatus(200).withHeader("Content-Type", "application/json").withBody(body);
  }

  private static ResponseDefinitionBuilder redirect(String location) {
    return aResponse().withStatus(302).withHeader("Location", location);
  }

  /**
   * @return a JSON string value with the given size in bytes
   */
  private static String jsonOfSize(int bytes) {
    return "\"" + "x".repeat(bytes - 2) + "\"";
  }

  private static CustomStateCardResult failure(Status status, int httpStatus) {
    return new CustomStateCardResult(status, httpStatus, null, "", null, CardState.YELLOW, null, FETCHED_AT);
  }

  private static CustomStateCard card(String url) {
    return card(url, "open");
  }

  private static CustomStateCard card(String url, String valuePath) {
    return new CustomStateCard(
        "id-1",
        "Title",
        "",
        "{value}",
        CardIcon.GENERIC,
        true,
        false,
        url,
        HEADERS,
        1,
        60,
        valuePath,
        "{value} open",
        "",
        "{value}",
        List.of(new Rule(valuePath.isEmpty() ? "" : "status", RuleOperator.EQUALS, "UP", CardState.GREEN)),
        CardState.OFF,
        CardState.YELLOW,
        "",
        ""
    );
  }
}
