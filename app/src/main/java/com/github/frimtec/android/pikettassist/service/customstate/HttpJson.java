package com.github.frimtec.android.pikettassist.service.customstate;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;

import okhttp3.HttpUrl;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Reading of JSON responses shared by the card fetch and the card catalog: size-limited body and strict parsing.
 */
final class HttpJson {

  static final int MAX_BODY_BYTES = 256 * 1024;

  private static final String HEADER_LOCATION = "Location";
  private static final TypeAdapter<JsonElement> JSON_ADAPTER = new Gson().getAdapter(JsonElement.class);

  private HttpJson() {
  }

  /**
   * @return the body as bytes, null if there is none or it exceeds {@link #MAX_BODY_BYTES}
   */
  static byte[] readBytes(ResponseBody body) throws IOException {
    if (body == null || body.contentLength() > MAX_BODY_BYTES) {
      return null;
    }
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    byte[] buffer = new byte[8 * 1024];
    try (InputStream stream = body.byteStream()) {
      int count;
      while ((count = stream.read(buffer)) != -1) {
        if (bytes.size() + count > MAX_BODY_BYTES) {
          return null;
        }
        bytes.write(buffer, 0, count);
      }
    }
    return bytes.toByteArray();
  }

  /**
   * @return the body as UTF-8 text, null if there is none or it exceeds {@link #MAX_BODY_BYTES}
   */
  static String readBody(ResponseBody body) throws IOException {
    byte[] bytes = readBytes(body);
    return bytes != null ? new String(bytes, StandardCharsets.UTF_8) : null;
  }

  /**
   * Parses strictly, in contrast to <code>JsonParser</code>, which accepts unquoted text as a string.
   *
   * @return the parsed document, null if the body is missing or not exactly one JSON value
   */
  static JsonElement parse(String body) {
    if (body == null) {
      return null;
    }
    try {
      JsonReader reader = new JsonReader(new StringReader(body));
      JsonElement json = JSON_ADAPTER.read(reader);
      return reader.peek() == JsonToken.END_DOCUMENT ? json : null;
    } catch (IOException | RuntimeException e) {
      return null;
    }
  }

  /**
   * @return the target of a redirect response, null if the response is no redirect or has no usable target
   */
  static HttpUrl redirectTarget(Response response, HttpUrl url) {
    if (!response.isRedirect()) {
      return null;
    }
    String location = response.header(HEADER_LOCATION);
    return location != null ? url.resolve(location) : null;
  }

  /**
   * @return the URL for the log: scheme, host, port, and path, without query string and credentials
   */
  static String describe(HttpUrl url) {
    return url != null ? url.scheme() + "://" + url.host() + ":" + url.port() + url.encodedPath() : "malformed URL";
  }
}
