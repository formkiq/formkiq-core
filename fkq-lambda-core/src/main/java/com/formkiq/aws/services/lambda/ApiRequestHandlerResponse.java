/**
 * MIT License
 * 
 * Copyright (c) 2018 - 2020 FormKiQ
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 * 
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package com.formkiq.aws.services.lambda;

import com.formkiq.aws.dynamodb.DynamoDbQueryException;
import com.formkiq.aws.services.lambda.exceptions.BadException;
import com.formkiq.aws.services.lambda.exceptions.ForbiddenException;
import com.formkiq.aws.services.lambda.exceptions.HasHttpStatusCode;
import com.formkiq.module.lambdaservices.logger.Logger;
import com.formkiq.validation.ResponseStatusValidationError;
import com.formkiq.validation.UnAuthorizedValidationError;
import com.formkiq.validation.ValidationError;
import com.formkiq.validation.ValidationException;
import software.amazon.awssdk.awscore.exception.AwsServiceException;
import software.amazon.awssdk.core.exception.SdkException;

import java.net.SocketTimeoutException;
import java.time.DateTimeException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.formkiq.aws.services.lambda.ApiResponseStatus.MOVED_PERMANENTLY;
import static com.formkiq.aws.services.lambda.ApiResponseStatus.SC_BAD_REQUEST;
import static com.formkiq.aws.services.lambda.ApiResponseStatus.SC_CREATED;
import static com.formkiq.aws.services.lambda.ApiResponseStatus.SC_ERROR;
import static com.formkiq.aws.services.lambda.ApiResponseStatus.SC_NOT_FOUND;
import static com.formkiq.aws.services.lambda.ApiResponseStatus.SC_OK;
import static com.formkiq.aws.services.lambda.ApiResponseStatus.SC_TEMPORARY_REDIRECT;
import static com.formkiq.aws.services.lambda.ApiResponseStatus.SC_TOO_MANY_REQUESTS;
import static com.formkiq.aws.services.lambda.ApiResponseStatus.SC_UNAUTHORIZED;
import static com.formkiq.strings.Strings.isEmpty;
import static com.formkiq.urls.HttpStatus.BAD_GATEWAY;
import static com.formkiq.urls.HttpStatus.GATEWAY_TIMEOUT;

/**
 * Immutable HTTP‐style response holder.
 */
public record ApiRequestHandlerResponse(int statusCode, Map<String, String> headers, Object body) {

  public static Builder builder() {
    return new Builder();
  }

  /**
   * Convert To {@link Map}.
   * 
   * @return Map
   */
  public Map<String, Object> toMap() {
    Map<String, Object> m = new HashMap<>();
    m.put("statusCode", statusCode);
    if (!headers.isEmpty()) {
      m.put("headers", headers);
    }

    if (body != null) {
      if (body instanceof Map map) {
        if (!map.isEmpty()) {
          m.put("body", GsonUtil.getInstance().toJson(body));
        }
      } else {
        m.put("body", GsonUtil.getInstance().toJson(body));
      }
    }

    return m;
  }

  public static final class Builder {
    /** DynamoDB retryable error codes. */
    private static final Set<String> DYNAMODB_RETRYABLE_ERROR_CODES = Set.of(
        "ProvisionedThroughputExceededException", "RequestLimitExceeded",
        "RequestLimitExceededException", "ThrottlingException", "TransactionInProgressException",
        "TransactionConflictException", "LimitExceededException");

    private static void debug(final Logger logger, final ForbiddenException e) {
      if (!isEmpty(e.getDebug())) {
        logger.trace(e.getDebug());
      }
    }

    /**
     * Is Bad Request Exception (Http Status 400).
     * 
     * @param exception {@link Exception}
     * @return boolean
     */
    private static boolean isBadRequestException(final Exception exception) {
      return exception instanceof BadException || exception instanceof IllegalArgumentException
          || exception instanceof DateTimeException;
    }

    private static boolean isRetryableDynamoDbException(final Exception exception) {
      if (exception instanceof AwsServiceException e && exception.getClass().getName()
          .startsWith("software.amazon.awssdk.services.dynamodb.")) {
        String errorCode = e.awsErrorDetails() != null ? e.awsErrorDetails().errorCode() : null;
        return DYNAMODB_RETRYABLE_ERROR_CODES.contains(errorCode);
      }

      return false;
    }

    /** Status Code. */
    private int statusCode = -1;

    /** Http Headers. */
    private final Map<String, String> headers = new HashMap<>();

    /** Http Body. */
    private final Map<String, Object> body = new HashMap<>();

    /** {@link Object}. */
    private Object object;

    /**
     * HTTP 400 Bad Request.
     * 
     * @return Builder
     */
    public Builder badRequest() {
      return status(SC_BAD_REQUEST.getStatusCode());
    }

    /**
     * Http Body.
     * 
     * @param map {@link Map}
     * @return Builder
     */
    public Builder body(final Map<String, Object> map) {
      this.body.putAll(map);
      return this;
    }

    /**
     * Http Body.
     * 
     * @param obj {@link Object}
     * @return Builder
     */
    public Builder body(final Object obj) {
      this.object = obj;
      return this;
    }

    /**
     * Http Body.
     * 
     * @param key {@link String}
     * @param value {@link Object}
     * @return Builder
     */
    public Builder body(final String key, final Object value) {
      this.body.put(key, value);
      return this;
    }

    /**
     * Builder {@link ApiRequestHandlerResponse}.
     * 
     * @return ApiRequestHandlerResponse
     */
    public ApiRequestHandlerResponse build() {
      Map<String, String> allHeaders = new HashMap<>(headers);

      if (statusCode != MOVED_PERMANENTLY.getStatusCode()
          && statusCode != SC_TEMPORARY_REDIRECT.getStatusCode()) {
        allHeaders.putAll(createJsonHeaders());
      }

      return new ApiRequestHandlerResponse(statusCode, allHeaders,
          this.object != null ? this.object : this.body);
    }

    private String buildErrorMessage(final Exception e) {

      return switch (e.getClass().getName()) {
        case "com.formkiq.aws.dynamodb.DynamoDbQueryException" -> {
          if (e instanceof DynamoDbQueryException ee) {
            yield switch (ee.getError()) {
              case INVALID_START_KEY -> "Invalid Next token";
              default -> "Invalid query";
            };
          }
          yield "Unknown error";
        }
        case "com.formkiq.aws.services.lambda.exceptions.NotFoundException",
            "com.formkiq.aws.services.lambda.exceptions.DocumentNotFoundException" ->
          e.getMessage();
        default -> "Internal Server Error";
      };
    }

    private ApiResponseStatus buildStatus(final Exception e) {
      return switch (e.getClass().getName()) {
        case "com.formkiq.aws.dynamodb.DynamoDbQueryException" -> SC_BAD_REQUEST;
        case "com.formkiq.aws.services.lambda.exceptions.NotFoundException",
            "com.formkiq.aws.services.lambda.exceptions.DocumentNotFoundException" ->
          SC_NOT_FOUND;
        default -> SC_ERROR;
      };
    }

    /**
     * HTTP 201 Created.
     * 
     * @return Builder
     */
    public Builder created() {
      return status(SC_CREATED.getStatusCode());
    }

    private Map<String, String> createJsonHeaders() {
      return Map.of("Access-Control-Allow-Headers",
          "Content-Type,X-Amz-Date,Authorization,X-Api-Key,"
              + ApiGatewayRequestEvent.DELEGATION_TOKEN_HEADER,
          "Access-Control-Allow-Methods", "*", "Access-Control-Allow-Origin", "*", "Content-Type",
          "application/json");
    }

    /**
     * Build with {@link Exception}.
     *
     * @param logger {@link Logger}
     * @param exception {@link Exception}
     * @return Builder
     */
    public Builder exception(final Logger logger, final Exception exception) {

      this.body.put("message", exception.getMessage());

      if (exception instanceof HasHttpStatusCode e) {
        this.statusCode = e.getStatusCode();

        if (exception instanceof ForbiddenException ex) {
          debug(logger, ex);
        }

      } else if (exception instanceof SocketTimeoutException) {
        this.statusCode = GATEWAY_TIMEOUT;
      } else if (isRetryableDynamoDbException(exception)) {
        this.statusCode = SC_TOO_MANY_REQUESTS.getStatusCode();
      } else if (exception instanceof AwsServiceException e) {
        this.statusCode = e.statusCode();
      } else if (exception instanceof SdkException) {
        this.statusCode = BAD_GATEWAY;
      } else if (exception instanceof ValidationException e) {
        handleValidationException(e);
      } else if (isBadRequestException(exception)) {
        this.statusCode = SC_BAD_REQUEST.getStatusCode();
      } else {
        this.statusCode = buildStatus(exception).getStatusCode();
        this.body.put("message", buildErrorMessage(exception));
      }

      return this;
    }

    private void handleValidationException(final ValidationException e) {
      if (e.errors().stream().anyMatch(ee -> ee instanceof UnAuthorizedValidationError)) {
        this.statusCode = SC_UNAUTHORIZED.getStatusCode();
      } else {

        Optional<ValidationError> o =
            e.errors().stream().filter(ee -> ee instanceof ResponseStatusValidationError).findAny();

        if (o.isPresent()) {
          this.statusCode = ((ResponseStatusValidationError) o.get()).getStatus();
          this.body.put("message", o.get().error());
        } else {
          this.body.remove("message");
          this.statusCode = SC_BAD_REQUEST.getStatusCode();
          this.body.put("errors", e.errors());
        }
      }
    }

    /**
     * Add Headers.
     *
     * @param map {@link Map}
     * @return Builder
     */
    public Builder header(final Map<String, String> map) {
      headers.putAll(map);
      return this;
    }

    /**
     * Add Header.
     * 
     * @param name {@link String}
     * @param value {@link String}
     * @return Builder
     */
    public Builder header(final String name, final String value) {
      headers.put(name, value);
      return this;
    }

    /**
     * Next Token.
     * 
     * @param nextToken {@link String}
     * @return Builder
     */
    public Builder next(final String nextToken) {
      this.body.put("next", nextToken);
      return this;
    }

    /**
     * HTTP 200 OK.
     * 
     * @return Builder
     */
    public Builder ok() {
      return status(SC_OK.getStatusCode());
    }

    /**
     * Previous Token.
     *
     * @param previousToken {@link String}
     * @return Builder
     */
    public Builder previous(final String previousToken) {
      this.body.put("previous", previousToken);
      return this;
    }

    /**
     * Set Status.
     * 
     * @param status {@link ApiResponseStatus}
     * @return Builder
     */
    public Builder status(final ApiResponseStatus status) {
      this.statusCode = status.getStatusCode();
      return this;
    }

    /**
     * Set Status.
     * 
     * @param status int
     * @return Builder
     */
    public Builder status(final int status) {
      this.statusCode = status;
      return this;
    }
  }
}
