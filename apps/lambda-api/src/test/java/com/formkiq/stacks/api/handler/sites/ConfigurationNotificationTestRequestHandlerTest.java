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
package com.formkiq.stacks.api.handler.sites;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.formkiq.aws.dynamodb.ApiAuthorization;
import com.formkiq.aws.dynamodb.ApiPermissionRole;
import com.formkiq.aws.dynamodb.ApiPermissionRoleType;
import com.formkiq.aws.dynamodb.SiteApiPermissionRole;
import com.formkiq.aws.services.lambda.ApiGatewayRequestContext;
import com.formkiq.aws.services.lambda.ApiGatewayRequestEvent;
import com.formkiq.module.lambdaservices.AwsServiceCache;
import com.formkiq.module.lambdaservices.ClassServiceExtension;
import com.formkiq.stacks.dynamodb.config.ConfigService;
import com.formkiq.stacks.dynamodb.config.SiteConfiguration;
import com.formkiq.stacks.dynamodb.config.SiteConfigurationNotification;
import com.formkiq.stacks.dynamodb.config.SiteConfigurationNotificationProvider;
import com.formkiq.validation.ValidationException;
import com.google.gson.Gson;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mockserver.integration.ClientAndServer;
import org.mockserver.model.HttpRequest;
import org.mockserver.model.HttpResponse;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentials;
import software.amazon.awssdk.regions.Region;

/** Tests for {@link ConfigurationNotificationTestRequestHandler}. */
class ConfigurationNotificationTestRequestHandlerTest {

  /** Fixed configuration service. */
  private static final class TestConfigService implements ConfigService {
    /** Configuration. */
    private final SiteConfiguration configuration;

    private TestConfigService(final SiteConfiguration config) {
      this.configuration = config;
    }

    @Override
    public void delete(final String siteId) {
      throw new UnsupportedOperationException();
    }

    @Override
    public SiteConfiguration get(final String siteId) {
      return configuration;
    }

    @Override
    public long getIncrement(final String siteId, final String key) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Map<String, Long> getIncrements(final String siteId) {
      throw new UnsupportedOperationException();
    }

    @Override
    public long increment(final String siteId, final String key) {
      throw new UnsupportedOperationException();
    }

    @Override
    public boolean save(final String siteId, final SiteConfiguration config) {
      throw new UnsupportedOperationException();
    }
  }

  /** Site identifier used by tests. */
  private static final String SITE_ID = "site123";

  /** Local Lambda Invoke endpoint. */
  private static ClientAndServer lambda;

  @BeforeAll
  static void startServer() {
    lambda = ClientAndServer.startClientAndServer(0);
  }

  @AfterAll
  static void stopServer() {
    lambda.stop();
  }

  private ApiAuthorization authorization() {
    var apiPermissionRole = ApiPermissionRole.builder(ApiPermissionRoleType.ADMIN).build();
    return new ApiAuthorization().username("admin@example.com")
        .addPermission(new SiteApiPermissionRole(SITE_ID, apiPermissionRole));
  }

  private AwsServiceCache cache() {
    SiteConfigurationNotification notification = new SiteConfigurationNotification(
        "from@example.com", SiteConfigurationNotificationProvider.SES, null);
    SiteConfiguration configuration =
        SiteConfiguration.builder().notification(notification).build(SITE_ID);
    AwsServiceCache cache = new AwsServiceCache().region(Region.US_EAST_1)
        .environment(Map.of("DOCUMENT_ACTIONS_PROCESSOR_URL",
            "http://localhost:" + lambda.getLocalPort() + "/invocations"));
    cache.register(AwsCredentials.class,
        new ClassServiceExtension<>(AwsBasicCredentials.create("test", "test")));
    cache.register(Gson.class, new ClassServiceExtension<>(new Gson()));
    cache.register(ConfigService.class,
        new ClassServiceExtension<>(new TestConfigService(configuration)));
    return cache;
  }

  private HttpRequest invocation() {
    return HttpRequest.request().withMethod("POST").withPath("/invocations");
  }

  private ApiGatewayRequestEvent request(final String body) {
    ApiGatewayRequestEvent event = new ApiGatewayRequestEvent();
    event.setBody(body);
    event.setPathParameters(Map.of("siteId", SITE_ID));
    return event;
  }

  @BeforeEach
  void resetServer() {
    lambda.reset();
  }

  @Test
  void testDirectInvocation() throws Exception {
    // given
    lambda.when(invocation())
        .respond(HttpResponse.response().withBody("{\"code\":\"SMTP_ACCEPTED\"}"));
    final var request = request("{\"to\":\" recipient@example.com \"}");
    // An old API Gateway timestamp must not prevent the worker invocation.
    var context = new ApiGatewayRequestContext();
    context.setRequestTimeEpoch(1L);
    request.setRequestContext(context);
    var auth = authorization();
    var services = cache();
    var handler = new ConfigurationNotificationTestRequestHandler();

    // when
    handler.beforePost(request, auth, services);
    var response = handler.post(request, auth, services);

    // then
    assertEquals(200, response.statusCode());
    assertEquals(Map.of("message", "Email accepted by the SMTP server."), response.body());
    var calls = lambda.retrieveRecordedRequests(invocation());
    assertEquals(1, calls.length);
    assertEquals("RequestResponse", calls[0].getFirstHeader("X-Amz-Invocation-Type"));
    assertTrue(calls[0].getFirstHeader("Authorization").contains("/us-east-1/lambda/aws4_request"));
    var input = new Gson().fromJson(calls[0].getBodyAsString(), Map.class);
    assertEquals(Map.of("type", "testNotification", "siteId", SITE_ID, "to",
        "recipient@example.com", "userId", "admin@example.com"), input.get("notificationTest"));
  }

  @Test
  void testInvocationDenied() throws Exception {
    // given
    lambda.when(invocation())
        .respond(HttpResponse.response().withStatusCode(403).withBody("internal AWS details"));
    var handler = new ConfigurationNotificationTestRequestHandler();

    // when
    var response = handler.post(request("{\"to\":\"to@example.com\"}"), authorization(), cache());

    // then
    assertEquals(502, response.statusCode());
    var body = (Map<?, ?>) response.body();
    assertEquals("INVOCATION_FAILED", body.get("errorCode"));
    assertEquals("FAILED", body.get("status"));
    assertFalse(body.toString().contains("internal AWS details"));
  }

  @Test
  void testInvocationTimeoutIsNotRetried() throws Exception {
    // given
    var handler = new ConfigurationNotificationTestRequestHandler();
    lambda.when(invocation()).respond(HttpResponse.response().withStatusCode(504));
    var request = request("{\"to\":\"to@example.com\"}");

    // when
    var response = handler.post(request, authorization(), cache());

    // then
    assertEquals(504, response.statusCode());
    var body = (Map<?, ?>) response.body();
    assertEquals("SEND_TIMEOUT", body.get("errorCode"));
    assertEquals("UNKNOWN", body.get("status"));
    assertEquals(1, lambda.retrieveRecordedRequests(invocation()).length);
  }

  @Test
  void testLambdaFunctionErrorOverridesBody() throws Exception {
    // given
    lambda.when(invocation())
        .respond(HttpResponse.response().withHeader("X-Amz-Function-Error", "Unhandled")
            .withBody("{\"code\":\"SES_ACCEPTED\",\"errorMessage\":\"secret\"}"));
    var handler = new ConfigurationNotificationTestRequestHandler();

    // when
    var response = handler.post(request("{\"to\":\"to@example.com\"}"), authorization(), cache());

    // then
    assertEquals(502, response.statusCode());
    var body = (Map<?, ?>) response.body();
    assertEquals("WORKER_ERROR", body.get("errorCode"));
    assertEquals("UNKNOWN", body.get("status"));
    assertFalse(body.toString().contains("secret"));
    assertEquals(1, lambda.retrieveRecordedRequests(invocation()).length);
  }

  @Test
  void testMalformedResult() throws Exception {
    // given
    lambda.when(invocation()).respond(HttpResponse.response().withBody("{invalid"));
    var handler = new ConfigurationNotificationTestRequestHandler();

    // when
    var response = handler.post(request("{\"to\":\"to@example.com\"}"), authorization(), cache());

    // then
    assertEquals(502, response.statusCode());
    assertEquals("WORKER_ERROR", ((Map<?, ?>) response.body()).get("errorCode"));
  }

  @Test
  void testPostRejectsInvalidRecipient() {
    // given
    var handler = new ConfigurationNotificationTestRequestHandler();

    // when
    Executable call =
        () -> handler.post(request("{\"to\":\"not-an-email\"}"), authorization(), cache());

    // then
    assertThrows(ValidationException.class, call);
    assertEquals(0, lambda.retrieveRecordedRequests(invocation()).length);
  }

  @Test
  void testSanitizedRejection() throws Exception {
    // given
    lambda.when(invocation()).respond(HttpResponse.response().withBody("""
        {"code":"SMTP_AUTHENTICATION_FAILED","smtpResponseCode":535,"message":"raw credential"}
        """));
    var handler = new ConfigurationNotificationTestRequestHandler();

    // when
    var response = handler.post(request("{\"to\":\"to@example.com\"}"), authorization(), cache());

    // then
    assertEquals(422, response.statusCode());
    assertEquals(Map.of("status", "FAILED", "errorCode", "SMTP_AUTHENTICATION_FAILED",
        "smtpResponseCode", 535, "message", "The SMTP server rejected the login. "
            + "Verify the username and password in the configured secret."),
        response.body());
  }
}
