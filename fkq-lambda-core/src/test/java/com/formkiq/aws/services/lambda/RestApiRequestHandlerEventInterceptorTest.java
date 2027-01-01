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

import com.formkiq.aws.dynamodb.ApiPermissionRole;
import com.formkiq.aws.dynamodb.ApiPermissionRoleType;
import com.formkiq.aws.dynamodb.SiteApiPermissionRole;
import com.formkiq.aws.dynamodb.SiteApiPermissionRoles;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.function.Executable;

import com.formkiq.aws.dynamodb.ApiAuthorization;
import com.formkiq.aws.dynamodb.ApiPermission;
import com.formkiq.aws.dynamodb.useractivities.ActivityResourceType;
import com.formkiq.aws.dynamodb.useractivities.UserActivityType;
import com.formkiq.plugins.useractivity.UserActivityContext;
import com.formkiq.aws.sqs.events.SqsEventRecord;
import com.formkiq.module.lambdaservices.AwsServiceCache;
import com.formkiq.module.lambdaservices.ClassServiceExtension;
import com.formkiq.module.lambdaservices.logger.Logger;
import com.formkiq.module.lambdaservices.logger.LoggerRecorder;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

/** Unit tests for {@link AbstractRestApiRequestHandler}. */
class RestApiRequestHandlerEventInterceptorTest {

  private static class TestApiAuthorizationInterceptor implements ApiAuthorizationInterceptor {

    @Override
    public void afterBuildAuthorization(final ApiGatewayRequestEvent event,
        final ApiAuthorization authorization) {
      assertEquals("finance", event.getQueryStringParameter("siteId"));
    }

    @Override
    public void beforeBuildAuthorization(final ApiGatewayRequestEvent event) {
      event.addQueryParameter("siteId", "finance");
    }
  }

  private static class TestErrorRequestHandler implements ApiGatewayRequestHandler {

    @Override
    public ApiRequestHandlerResponse get(final ApiGatewayRequestEvent event,
        final ApiAuthorization authorization, final AwsServiceCache awsServices) {
      throw new AssertionError("original failure");
    }

    @Override
    public String getRequestUrl() {
      return "/test";
    }
  }

  private static class TestRequestHandler implements ApiGatewayRequestHandler {

    @Override
    public ApiRequestHandlerResponse get(final ApiGatewayRequestEvent event,
        final ApiAuthorization authorization, final AwsServiceCache awsServices) {
      return ApiRequestHandlerResponse.builder().ok().body("siteId", authorization.getSiteId())
          .body("requestSiteId", event.getQueryStringParameter("siteId")).build();
    }

    @Override
    public String getRequestUrl() {
      return "/test";
    }
  }

  private static class TestRestApiRequestHandler extends AbstractRestApiRequestHandler {

    /** {@link AwsServiceCache}. */
    private final AwsServiceCache services;
    /** Url Map. */
    private final Map<String, ApiGatewayRequestHandler> urlMap;

    TestRestApiRequestHandler(final AwsServiceCache awsServices) {
      this(awsServices, new TestRequestHandler());
    }

    TestRestApiRequestHandler(final AwsServiceCache awsServices,
        final ApiGatewayRequestHandler requestHandler) {
      this.services = awsServices;
      this.urlMap = Map.of("/test", requestHandler);
    }

    @Override
    public AwsServiceCache getAwsServices() {
      return this.services;
    }

    @Override
    public Map<String, ApiGatewayRequestHandler> getUrlMap() {
      return this.urlMap;
    }

    @Override
    public void handleSqsRequest(final Logger logger, final AwsServiceCache awsServices,
        final SqsEventRecord sqsEventRecord) {
      // not used
    }
  }

  /** {@link Gson}. */
  private final Gson gson = new GsonBuilder().create();

  /** Internal request construction retains identity while isolating body and parameters. */
  @Test
  void createRequestPreservesCallerIdentity() {
    // given
    var original = event();
    original.setBody("private-body");
    original.setHeaders(new HashMap<>(Map.of("Authorization", "original-token")));
    original.setQueryStringParameters(Map.of("format", "short", "siteId", "original"));

    // when
    var request = original.createRequest("GET", "/documents/{documentId}/url",
        Map.of("documentId", "document-123"), Map.of("siteId", "finance"));
    request.addHeader("Authorization", "changed-token");

    // then
    assertEquals("/documents/document-123/url", request.getPath());
    assertEquals(Map.of("siteId", "finance"), request.getQueryStringParameters());
    assertNull(request.getBody());
    assertSame(original.getRequestContext(), request.getRequestContext());
    assertNotSame(original.getHeaders(), request.getHeaders());
    assertEquals("original-token", original.getHeaderValue("Authorization"));
    assertEquals("original", original.getQueryStringParameter("siteId"));
  }

  private ApiGatewayRequestEvent event() {
    ApiGatewayRequestEvent event = new ApiGatewayRequestEvent();
    event.setHttpMethod("GET");
    event.setPath("/test");
    event.setResource("/test");

    ApiGatewayRequestContext context = new ApiGatewayRequestContext();
    context.setAuthorizer(Map.of("claims",
        Map.of("cognito:username", "user", "cognito:groups", "[default finance]")));
    context.setIdentity(Map.of("sourceIp", "127.0.0.1"));
    context.setProtocol("HTTP/1.1");
    context.setRequestId("requestId");
    context.setRequestTime("requestTime");
    event.setRequestContext(context);

    return event;
  }

  @Test
  void rejectsUnsupportedDelegationBeforeAuthorization() {
    // given
    var services = new AwsServiceCache().environment(Map.of()).setLogger(new LoggerRecorder());
    var handler = new TestRestApiRequestHandler(services, new TestErrorRequestHandler() {
      @Override
      public boolean supportsDelegation() {
        return false;
      }

      @Override
      public Optional<Boolean> isAuthorized(final AwsServiceCache cache, final String method,
          final ApiGatewayRequestEvent request, final ApiAuthorization authorization) {
        throw new AssertionError("Unsupported delegation reached handler authorization");
      }
    });
    var request = event();
    request.getRequestContext().setAuthorizer(Map.of("claims", Map.of("cognito:groups", "Admins")));
    request.setHeaders(Map.of("X-FormKiQ-Delegation-Token", "sample"));

    // when
    var response = handler.execute(request);

    // then
    assertEquals(401, response.statusCode());
    assertEquals(Map.of("message", "delegation is not supported"), response.body());
  }

  /**
   * Direct execution enforces the selected target site's permissions and authorization policy.
   *
   * @param access allowed or denied by a permission or policy
   * @param expectedStatus expected response status
   */
  @ParameterizedTest
  @CsvSource({"ALLOW, 200", "PERMISSION_DENIED, 401", "POLICY_DENIED, 401"})
  void executeChecksTargetAuthorization(final String access, final int expectedStatus) {
    // given
    var services = new AwsServiceCache().environment(Map.of()).setLogger(new LoggerRecorder());
    services.register(AuthorizationHandler.class,
        new ClassServiceExtension<>((AuthorizationHandler) (cache, request,
            authorization) -> Optional.of(!"POLICY_DENIED".equals(access))));
    var handler = new TestRestApiRequestHandler(services, new TestRequestHandler() {
      @Override
      public Optional<ApiPermission> getRequiredPermission(final String method) {
        return Optional.of(ApiPermission.READ_DOCUMENTS);
      }
    });
    var request = event();
    request.setQueryStringParameters(Map.of("siteId", "finance"));
    var finance = "PERMISSION_DENIED".equals(access) ? "WRITE_DOCUMENTS" : "READ_DOCUMENTS";
    request.getRequestContext()
        .setAuthorizer(Map.of("claims",
            Map.of("username", "reader", "sitesClaims",
                this.gson.toJson(Map.of("cognito:groups", "default finance", "sitePermissions",
                    new SiteApiPermissionRoles(List.of(
                        new SiteApiPermissionRole("default",
                            ApiPermissionRole.builder(ApiPermissionRoleType.CUSTOM)
                                .permissions(List.of(ApiPermission.READ_DOCUMENTS)).build()),
                        new SiteApiPermissionRole("finance",
                            ApiPermissionRole.builder(ApiPermissionRoleType.CUSTOM)
                                .permissions(List.of(ApiPermission.valueOf(finance))).build())))
                        .exportPermissionsAsString())))));

    // when
    var response = handler.execute(request);

    // then
    assertEquals(expectedStatus, response.statusCode());
    assertNull(ApiAuthorization.getCurrentAuthorization());
    assertTrue(UserActivityContext.get().isEmpty());
  }

  /** Direct execution restores the caller's context even when the handler throws an Error. */
  @Test
  void executeRestoresParentAfterError() {
    // given
    var services = new AwsServiceCache().environment(Map.of()).setLogger(new LoggerRecorder());
    services.registerAppend(ApiAuthorizationInterceptor.class,
        new ClassServiceExtension<>(new TestApiAuthorizationInterceptor()));
    var handler = new TestRestApiRequestHandler(services, new TestErrorRequestHandler());
    var parent = new ApiAuthorization().siteId("parent");
    ApiAuthorization.login(parent);
    UserActivityContext.set(ActivityResourceType.DOCUMENT, UserActivityType.CREATE, Map.of(),
        Map.of("scope", "parent"));
    var parentActivities = List.copyOf(UserActivityContext.get());

    // when
    Executable execute = () -> handler.execute(event());

    // then
    try {
      assertThrows(AssertionError.class, execute);
      assertSame(parent, ApiAuthorization.getCurrentAuthorization());
      assertEquals(parentActivities, List.copyOf(UserActivityContext.get()));
    } finally {
      ApiAuthorization.logout();
      UserActivityContext.clear();
    }
  }

  /**
   * Direct execution uses all normal hooks and restores the calling request's context.
   *
   * @param fail whether the inner handler throws an exception
   * @param expectedStatus expected mapped response status
   */
  @ParameterizedTest
  @CsvSource({"false, 200", "true, 500"})
  void executeRestoresParentContext(final boolean fail, final int expectedStatus) {
    // given
    final var calls = new ArrayList<String>();
    var services = new AwsServiceCache().environment(Map.of()).setLogger(new LoggerRecorder());
    services.registerAppend(ApiAuthorizationInterceptor.class,
        new ClassServiceExtension<>(new TestApiAuthorizationInterceptor() {
          @Override
          public void afterBuildAuthorization(final ApiGatewayRequestEvent request,
              final ApiAuthorization authorization) {
            calls.add("authorization-after");
            super.afterBuildAuthorization(request, authorization);
          }

          @Override
          public void beforeBuildAuthorization(final ApiGatewayRequestEvent request) {
            calls.add("authorization-before");
            super.beforeBuildAuthorization(request);
          }
        }));
    services.registerAppend(ApiRequestHandlerInterceptor.class,
        new ClassServiceExtension<>(recordingRequestInterceptor(calls)));
    var handler = new TestRestApiRequestHandler(services, new TestRequestHandler() {
      @Override
      public void beforeGet(final ApiGatewayRequestEvent request,
          final ApiAuthorization authorization, final AwsServiceCache awsServices) {
        calls.add("before-get");
      }

      @Override
      public ApiRequestHandlerResponse get(final ApiGatewayRequestEvent request,
          final ApiAuthorization authorization, final AwsServiceCache awsServices) {
        calls.add("get");
        if (fail) {
          throw new IllegalStateException("inner failure");
        }
        return super.get(request, authorization, awsServices);
      }
    });
    var parent = new ApiAuthorization().siteId("parent").username("parent-user");
    ApiAuthorization.login(parent);
    UserActivityContext.set(ActivityResourceType.DOCUMENT, UserActivityType.CREATE, Map.of(),
        Map.of("scope", "parent"));
    var parentActivities = List.copyOf(UserActivityContext.get());

    try {
      // when
      var response = handler.execute(event());

      // then
      assertEquals(expectedStatus, response.statusCode());
      assertEquals(List.of("authorization-before", "authorization-after", "request-before",
          "before-get", "get", fail ? "request-error" : "request-after"), calls);
      assertSame(parent, ApiAuthorization.getCurrentAuthorization());
      assertEquals(parentActivities, List.copyOf(UserActivityContext.get()));
      if (!fail) {
        assertEquals("true", response.headers().get("processed"));
        assertEquals("finance", ((Map<?, ?>) response.body()).get("siteId"));
      }
    } finally {
      ApiAuthorization.logout();
      UserActivityContext.clear();
    }
  }

  @Test
  void handleRequestLogsBodyWithoutHeaders() throws IOException {
    LoggerRecorder logger =
        logRequestBody("{\"PDFBytes\":\"private-pdf\",\"status\":\"sent\"}", false, null);
    assertFalse(logger.containsString("private-pdf"));
    assertTrue(logger.containsString("\"PDFBytes\":\"[REDACTED]\""));
    assertTrue(logger.containsString("\"status\":\"sent\""));
  }

  @Test
  void handleRequestLogsErrorWhenResponseIsNull() {
    // given
    LoggerRecorder logger = new LoggerRecorder();
    AwsServiceCache services = new AwsServiceCache().environment(Map.of()).setLogger(logger);
    services.registerAppend(ApiAuthorizationInterceptor.class,
        new ClassServiceExtension<>(new TestApiAuthorizationInterceptor()));
    TestRestApiRequestHandler handler =
        new TestRestApiRequestHandler(services, new TestErrorRequestHandler());
    ByteArrayOutputStream output = new ByteArrayOutputStream();

    // when
    AssertionError error = assertThrows(AssertionError.class,
        () -> handler.handleRequest(
            new ByteArrayInputStream(this.gson.toJson(event()).getBytes(StandardCharsets.UTF_8)),
            output, null));

    // then
    assertEquals("original failure", error.getMessage());
    assertTrue(logger.containsString("original failure"));
    assertTrue(logger.containsString("\"status\":500"));
  }

  @Test
  void handleRequestRedactsCallbackBodyWithoutChangingRequest() throws IOException {
    String body = """
        {"event":"envelope-completed","data":{"envelopeId":"envelope-123",
          "envelopeSummary":{"status":"completed","envelopeDocuments":[
            {"PDFBytes":"private-pdf-content","documentId":"1","name":"Agreement.pdf"},
            {"pdfBytes":"second-pdf-content","documentId":"2"}]}},
          "documents":[{"documentBase64":"outbound-pdf-content"}],
          "access_token":"access-token-secret","refresh_token":"refresh-token-secret"}
        """;
    for (boolean base64 : List.of(false, true)) {
      String requestBody =
          base64 ? Base64.getEncoder().encodeToString(body.getBytes(StandardCharsets.UTF_8)) : body;
      LoggerRecorder logger = logRequestBody(requestBody, base64,
          Map.of("Authorization", "authorization-secret", "X-Amz-Security-Token",
              "security-token-secret", "X-DocuSign-Signature-1", "test-signature"));
      for (String secret : List.of("private-pdf-content", "second-pdf-content",
          "outbound-pdf-content", "access-token-secret", "refresh-token-secret",
          "authorization-secret", "security-token-secret", requestBody)) {
        assertFalse(logger.containsString(secret));
      }
      for (String visible : List.of("envelope-123", "envelope-completed", "Agreement.pdf",
          "\"status\":\"completed\"", "\"documentId\":\"1\"", "/esignature/docusign/events",
          "\"PDFBytes\":\"[REDACTED]\"", "\"pdfBytes\":\"[REDACTED]\"",
          "\"documentBase64\":\"[REDACTED]\"", "\"access_token\":\"[REDACTED]\"",
          "\"refresh_token\":\"[REDACTED]\"")) {
        assertTrue(logger.containsString(visible), visible);
      }
    }
  }

  /**
   * Keep delegation credentials out of debug logs without altering the original request.
   *
   * @throws IOException if request processing fails
   */
  @Test
  void handleRequestRedactsDelegationHeader() throws IOException {
    // given
    var headers = Map.of("X-FormKiQ-Delegation-Token", "sample-delegation-value");

    // when
    var logger = logRequestBody("{}", false, headers);

    // then
    assertFalse(logger.containsString("sample-delegation-value"));
    assertTrue(logger.containsString("\"X-FormKiQ-Delegation-Token\":\"****\""));
  }

  @Test
  void handleRequestRedactsMalformedBodiesWithoutChangingRequest() throws IOException {
    for (boolean base64 : List.of(false, true)) {
      LoggerRecorder logger = logRequestBody("{malformed-private-body", base64, null);
      assertFalse(logger.containsString("malformed-private-body"));
      assertTrue(
          logger.containsString(base64 ? "body=\"[INVALID BASE64 BODY]\"" : "body=[REDACTED]"));
    }
  }

  /**
   * Nested query filters and page tokens are redacted in DEBUG logs for plain and encoded bodies.
   *
   * @throws IOException if the request cannot be processed
   */
  @Test
  void handleRequestRedactsQueryValues() throws IOException {
    // given
    String body = """
        {"table":"documents","where":{"eq":{"path":"sample-filter"}},
         "having":{"eq":{"name":"sample-group"}},"page":{"continuationToken":"sample-token"}}
        """;
    for (boolean base64 : List.of(false, true)) {
      String requestBody =
          base64 ? Base64.getEncoder().encodeToString(body.getBytes(StandardCharsets.UTF_8)) : body;

      // when
      LoggerRecorder logger = logRequestBody(requestBody, base64, null);

      // then
      assertTrue(logger.containsString("documents"));
      assertFalse(logger.containsString("private-cursor"));
      assertTrue(logger.containsString("limit"));
      assertFalse(logger.containsString("sample-token"));
      assertFalse(logger.containsString("sample-filter"));
      assertFalse(logger.containsString("sample-group"));
      assertFalse(logger.containsString(requestBody));
    }
  }

  @Test
  void handleRequestRedactsSensitiveHeadersFromDebugLog() throws IOException {
    // given
    LoggerRecorder logger = new LoggerRecorder();
    AwsServiceCache services = new AwsServiceCache().environment(Map.of()).setLogger(logger);
    services.registerAppend(ApiAuthorizationInterceptor.class,
        new ClassServiceExtension<>(new TestApiAuthorizationInterceptor()));
    TestRestApiRequestHandler handler = new TestRestApiRequestHandler(services);
    ApiGatewayRequestEvent event = event();
    event.setHeaders(Map.of("Authorization", "authorization-secret", "X-Amz-Security-Token",
        "security-token-secret", "X-Custom-Header", "visible-value"));
    ByteArrayOutputStream output = new ByteArrayOutputStream();

    // when
    handler.handleRequest(
        new ByteArrayInputStream(this.gson.toJson(event).getBytes(StandardCharsets.UTF_8)), output,
        null);

    // then
    assertTrue(logger.containsString("\"Authorization\":\"****\""));
    assertTrue(logger.containsString("\"X-Amz-Security-Token\":\"****\""));
    assertTrue(logger.containsString("\"X-Custom-Header\":\"visible-value\""));
    assertFalse(logger.containsString("authorization-secret"));
    assertFalse(logger.containsString("security-token-secret"));
  }

  @Test
  void handleRequestRunsBeforeBuildAuthorizationInterceptor() throws IOException {
    // given
    AwsServiceCache services =
        new AwsServiceCache().environment(Map.of()).setLogger("INFO", "TEXT");
    services.registerAppend(ApiAuthorizationInterceptor.class,
        new ClassServiceExtension<>(new TestApiAuthorizationInterceptor()));
    TestRestApiRequestHandler handler = new TestRestApiRequestHandler(services);
    ByteArrayOutputStream output = new ByteArrayOutputStream();

    // when
    handler.handleRequest(
        new ByteArrayInputStream(this.gson.toJson(event()).getBytes(StandardCharsets.UTF_8)),
        output, null);

    // then
    Map<String, Object> response =
        this.gson.fromJson(output.toString(StandardCharsets.UTF_8), Map.class);
    assertEquals(200, ((Number) response.get("statusCode")).intValue());

    Map<String, Object> body = this.gson.fromJson((String) response.get("body"), Map.class);
    assertEquals("finance", body.get("siteId"));
    assertEquals("finance", body.get("requestSiteId"));
  }

  private LoggerRecorder logRequestBody(final String body, final boolean base64,
      final Map<String, String> headers) throws IOException {
    LoggerRecorder logger = new LoggerRecorder();
    AwsServiceCache services = new AwsServiceCache().environment(Map.of()).setLogger(logger);
    services.registerAppend(ApiAuthorizationInterceptor.class,
        new ClassServiceExtension<>(new TestApiAuthorizationInterceptor()));
    final TestRestApiRequestHandler handler =
        new TestRestApiRequestHandler(services, new TestRequestHandler() {
          @Override
          public ApiRequestHandlerResponse post(final ApiGatewayRequestEvent request,
              final ApiAuthorization authorization, final AwsServiceCache awsServices) {
            assertEquals("private-cursor", request.getQueryStringParameter("next"));
            assertEquals(body, request.getBody());
            assertEquals(base64, request.getIsBase64Encoded());
            assertEquals(headers, request.getHeaders());
            return ApiRequestHandlerResponse.builder().ok().build();
          }
        });
    ApiGatewayRequestEvent event = event();
    event.setPath("/esignature/docusign/events");
    event.setHttpMethod("POST");
    event.setHeaders(headers);
    event.setQueryStringParameters(Map.of("next", "private-cursor", "limit", "25"));
    event.setBody(body);
    event.setIsBase64Encoded(base64);
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    handler.handleRequest(
        new ByteArrayInputStream(this.gson.toJson(event).getBytes(StandardCharsets.UTF_8)), output,
        null);
    Map<?, ?> response = this.gson.fromJson(output.toString(StandardCharsets.UTF_8), Map.class);
    assertEquals(200, ((Number) response.get("statusCode")).intValue());
    return logger;
  }

  private ApiRequestHandlerInterceptor recordingRequestInterceptor(final List<String> calls) {
    return new ApiRequestHandlerInterceptor() {
      @Override
      public ApiRequestHandlerResponse afterProcessRequest(final ApiGatewayRequestEvent request,
          final ApiAuthorization authorization, final ApiRequestHandlerResponse response) {
        calls.add("request-after");
        return ApiRequestHandlerResponse.builder().status(response.statusCode())
            .body(response.body()).header("processed", "true").build();
      }

      @Override
      public void beforeProcessRequest(final ApiGatewayRequestEvent request,
          final ApiAuthorization authorization) {
        calls.add("request-before");
        assertSame(authorization, ApiAuthorization.getCurrentAuthorization());
        assertTrue(UserActivityContext.get().isEmpty());
        UserActivityContext.set(ActivityResourceType.DOCUMENT, UserActivityType.VIEW, Map.of(),
            Map.of("scope", "child"));
      }

      @Override
      public void onProcessRequestException(final ApiGatewayRequestEvent request,
          final ApiAuthorization authorization, final ApiRequestHandlerResponse response,
          final Exception exception) {
        calls.add("request-error");
      }
    };
  }
}
