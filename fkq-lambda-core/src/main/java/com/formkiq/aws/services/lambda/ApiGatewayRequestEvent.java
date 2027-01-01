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

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import com.formkiq.aws.services.lambda.exceptions.BadException;
import com.formkiq.graalvm.annotations.Reflectable;
import software.amazon.awssdk.utils.StringUtils;

/**
 * Api Gateway Request Event.
 *
 */
@Reflectable
public class ApiGatewayRequestEvent {

  /** Header carrying a delegation token alongside the caller's authentication. */
  public static final String DELEGATION_TOKEN_HEADER = "x-formkiq-delegation-token";

  /** Request Resource. */
  private String resource;

  /** Request Path. */
  private String path;

  /** Request Method. */
  private String httpMethod;

  /** Request Headers. */
  private Map<String, String> headers;

  /** Request Query Parameters. */
  private Map<String, String> queryStringParameters;

  /** Request Path Parameters. */
  private Map<String, String> pathParameters;

  /** Request Context. */
  private ApiGatewayRequestContext requestContext;

  /** Request Body. */
  private String body;

  /** Is Request Body Base64 Encoded. */
  private Boolean isBase64Encoded;

  /**
   * constructor.
   */
  public ApiGatewayRequestEvent() {}

  /**
   * Add HTTP Header.
   *
   * @param key {@link String}
   * @param value {@link String}
   */
  public void addHeader(final String key, final String value) {
    if (this.headers == null) {
      this.headers = new HashMap<>();
    }

    this.headers.put(key, value);
  }

  /**
   * Add Query Parameter.
   * 
   * @param key {@link String}
   * @param value {@link String}
   */
  public void addQueryParameter(final String key, final String value) {
    Map<String, String> q =
        queryStringParameters != null ? new HashMap<>(queryStringParameters) : new HashMap<>();
    q.put(key, value);
    this.queryStringParameters = q;
  }

  /**
   * Create an internal request retaining the caller's headers and trusted authentication context.
   * The body and parameters of this request are not inherited.
   *
   * @param method HTTP method
   * @param requestResource target resource template
   * @param requestPathParameters target path parameters
   * @param requestQueryParameters target query parameters
   * @return independent request event
   */
  public ApiGatewayRequestEvent createRequest(final String method, final String requestResource,
      final Map<String, String> requestPathParameters,
      final Map<String, String> requestQueryParameters) {
    var request = new ApiGatewayRequestEvent();
    request.setHttpMethod(method);
    request.setResource(requestResource);
    String requestPath = requestResource;
    for (var entry : requestPathParameters.entrySet()) {
      requestPath = requestPath.replace("{" + entry.getKey() + "}", entry.getValue());
    }
    request.setPath(requestPath);
    request.setPathParameters(new HashMap<>(requestPathParameters));
    request.setQueryStringParameters(new HashMap<>(requestQueryParameters));
    request.setHeaders(this.headers != null ? new HashMap<>(this.headers) : null);
    request.setRequestContext(this.requestContext);
    return request;
  }

  /**
   * Get Request Body.
   *
   * @return {@link String}
   */
  public String getBody() {
    return this.body;
  }

  /**
   * Get Body as bytes.
   * 
   * @return byte[]
   */
  public byte[] getBodyAsBytes() {

    if (body == null) {
      throw new BadException("request body is required");
    }

    byte[] data = body.getBytes(StandardCharsets.UTF_8);

    if (Boolean.TRUE.equals(isBase64Encoded)) {
      data = Base64.getDecoder().decode(body);
    }

    return data;
  }

  /**
   * Get {@link ApiGatewayRequestEvent} body as {@link String}.
   *
   * @return {@link String}
   * @throws BadException BadException
   */
  public String getBodyAsString() throws BadException {

    if (body == null) {
      throw new BadException("request body is required");
    }

    String result = body;
    if (Boolean.TRUE.equals(isBase64Encoded)) {
      byte[] bytes = Base64.getDecoder().decode(body);
      result = new String(bytes, StandardCharsets.UTF_8);
    }

    if (StringUtils.isEmpty(result)) {
      throw new BadException("request body is required");
    }

    return result;
  }

  /**
   * Get Request Headers.
   *
   * @return {@link Map}
   */
  public Map<String, String> getHeaders() {
    return this.headers;
  }

  /**
   * Get Header Value.
   *
   * @param key {@link String}
   * @return String
   */
  public String getHeaderValue(final String key) {
    return this.headers != null ? this.headers.get(key) : null;
  }

  /**
   * Get Http Method.
   *
   * @return {@link String}
   */
  public String getHttpMethod() {
    return this.httpMethod;
  }

  /**
   * Is Request Base64 Encoded.
   *
   * @return {@link Boolean}
   */
  public Boolean getIsBase64Encoded() {
    return this.isBase64Encoded;
  }

  /**
   * Get Request Path.
   *
   * @return {@link String}
   */
  public String getPath() {
    return this.path;
  }

  /**
   * Get Path Parameter.
   *
   * @param key {@link String}
   * @return String
   */
  public String getPathParameter(final String key) {
    return this.pathParameters != null ? this.pathParameters.get(key) : null;
  }

  /**
   * Get Path Parameters.
   *
   * @return {@link Map}
   */
  public Map<String, String> getPathParameters() {
    return this.pathParameters;
  }

  /**
   * Get a boolean query parameter, defaulting to false when absent.
   *
   * @param key Query parameter name
   * @return Whether the value is true
   * @throws BadException If the value is neither true nor false
   */
  public boolean getQueryBooleanParameter(final String key) throws BadException {
    String value = getQueryStringParameter(key);
    if (value != null && !"true".equals(value) && !"false".equals(value)) {
      throw new BadException(key + " must be true or false");
    }
    return "true".equals(value);
  }

  /**
   * Get Query Parameter.
   *
   * @param key {@link String}
   * @return {@link String}
   */
  public String getQueryStringParameter(final String key) {
    return getQueryStringParameter(key, null);
  }

  /**
   * Get Query Parameter.
   *
   * @param key {@link String}
   * @param defaultValue {@link String}
   * @return {@link String}
   */
  public String getQueryStringParameter(final String key, final String defaultValue) {
    return getQueryStringParameters() != null
        ? getQueryStringParameters().getOrDefault(key, defaultValue)
        : defaultValue;
  }

  /**
   * Get Query String Parameters.
   *
   * @return {@link Map}
   */
  public Map<String, String> getQueryStringParameters() {
    return this.queryStringParameters;
  }

  /**
   * Get Request Context.
   *
   * @return {@link ApiGatewayRequestContext}
   */
  public ApiGatewayRequestContext getRequestContext() {
    return this.requestContext;
  }

  /**
   * Get Request Resource.
   *
   * @return {@link String}
   */
  public String getResource() {
    return this.resource;
  }

  /**
   * Set Request Body.
   *
   * @param requestBody {@link String}
   */
  public void setBody(final String requestBody) {
    this.body = requestBody;
  }

  /**
   * Set Request Headers.
   *
   * @param map {@link Map}
   */
  public void setHeaders(final Map<String, String> map) {
    this.headers = map;
  }

  /**
   * Set Http Method.
   *
   * @param method {@link String}
   */
  public void setHttpMethod(final String method) {
    this.httpMethod = method;
  }

  /**
   * Set Request Base64 Encoded.
   *
   * @param isBase64 {@link Boolean}
   */
  public void setIsBase64Encoded(final Boolean isBase64) {
    this.isBase64Encoded = isBase64;
  }

  /**
   * Set Request Path.
   *
   * @param requestPath {@link String}
   */
  public void setPath(final String requestPath) {
    this.path = requestPath;
  }

  /**
   * Set Path Parameters.
   *
   * @param map {@link Map}
   */
  public void setPathParameters(final Map<String, String> map) {
    this.pathParameters = map;
  }

  /**
   * Set Query String Parameters.
   *
   * @param map {@link Map}
   */
  public void setQueryStringParameters(final Map<String, String> map) {
    this.queryStringParameters = map;
  }

  /**
   * Set Request Context.
   *
   * @param context {@link ApiGatewayRequestContext}
   */
  public void setRequestContext(final ApiGatewayRequestContext context) {
    this.requestContext = context;
  }

  /**
   * Set Resource.
   *
   * @param requestResource {@link String}
   */
  public void setResource(final String requestResource) {
    this.resource = requestResource;
  }
}
