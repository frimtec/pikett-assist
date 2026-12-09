package com.github.frimtec.android.pikettassist.domain;

import java.time.Instant;

/**
 * Result of one fetch of a custom state card.
 *
 * @param status     outcome of fetch and mapping
 * @param httpStatus HTTP status of the response, {@link #NO_HTTP_STATUS} if there was no response
 * @param titleText  mapped title, null if the card shows its configured title
 * @param valueText  mapped value text. Empty if no value path is configured or the result is a failure.
 *                   Null if the value path yields "no value" while the result is still {@link Status#OK}.
 * @param detailText second line, null if there is none
 * @param state      traffic light: the mapped state, or the error state of the card for a failure
 * @param link       <code>http</code> or <code>https</code> link opened on tap, null if there is none
 * @param fetchedAt  time of the fetch
 */
public record CustomStateCardResult(
    Status status,
    int httpStatus,
    String titleText,
    String valueText,
    String detailText,
    CardState state,
    String link,
    Instant fetchedAt
) {

  public enum Status {
    OK,
    NOT_REACHABLE,
    TIMEOUT,
    HTTP_ERROR,
    INVALID_RESPONSE,
    /**
     * Mapping error: the response has no usable value.
     */
    NO_VALUE
  }

  public static final int NO_HTTP_STATUS = 0;

  public static CustomStateCardResult failure(Status status, int httpStatus, CardState errorState, Instant fetchedAt) {
    return new CustomStateCardResult(status, httpStatus, null, "", null, errorState, null, fetchedAt);
  }

  public boolean isOk() {
    return status == Status.OK;
  }
}
