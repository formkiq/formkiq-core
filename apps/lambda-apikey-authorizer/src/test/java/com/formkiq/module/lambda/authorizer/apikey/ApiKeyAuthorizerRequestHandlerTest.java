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
package com.formkiq.module.lambda.authorizer.apikey;

import com.formkiq.module.lambdaservices.logger.LoggerRecorder;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static com.formkiq.testutils.aws.DynamoDbExtension.DOCUMENTS_TABLE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.amazonaws.services.lambda.runtime.events.APIGatewayV2CustomAuthorizerEvent;
import com.formkiq.aws.dynamodb.ID;
import com.formkiq.aws.dynamodb.ApiAuthorization;
import com.formkiq.aws.services.lambda.ApiAuthorizationBuilder;
import com.formkiq.aws.services.lambda.ApiGatewayRequestEvent;
import com.formkiq.aws.services.lambda.ApiGatewayRequestContext;
import com.formkiq.aws.dynamodb.SiteApiPermissionRoles;
import com.formkiq.aws.dynamodb.ApiPermissionRole;
import com.formkiq.aws.dynamodb.ApiPermissionRoleType;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import com.amazonaws.services.lambda.runtime.Context;
import com.formkiq.aws.dynamodb.DynamoDbAwsServiceRegistry;
import com.formkiq.aws.dynamodb.objects.Strings;
import com.formkiq.module.lambdaservices.AwsServiceCache;
import com.formkiq.module.lambdaservices.AwsServiceCacheBuilder;
import com.formkiq.aws.dynamodb.ApiPermission;
import com.formkiq.stacks.dynamodb.ApiKeysService;
import com.formkiq.testutils.aws.DynamoDbExtension;
import com.formkiq.testutils.aws.LambdaContextRecorder;
import com.formkiq.testutils.aws.TestServices;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;

/**
 * 
 * Unit Tests {@link ApiKeyAuthorizerRequestHandler}.
 *
 */
@ExtendWith(DynamoDbExtension.class)
class ApiKeyAuthorizerRequestHandlerTest {

  /** Services for the local authorizer. */
  private static AwsServiceCache awsServices;

  /** {@link ApiKeysService}. */
  private static ApiKeysService apiKeysService;

  /** {@link ApiKeyAuthorizerRequestHandler}. */
  private static ApiKeyAuthorizerRequestHandler processor;

  /**
   * Before Class.
   *
   */
  @BeforeAll
  public static void beforeClass() {

    Map<String, String> env = new HashMap<>();
    env.put("AWS_REGION", Region.US_EAST_1.id());
    env.put("DOCUMENTS_TABLE", DOCUMENTS_TABLE);

    AwsCredentials creds = AwsBasicCredentials.create("aaa", "bbb");
    StaticCredentialsProvider credentialsProvider = StaticCredentialsProvider.create(creds);

    awsServices =
        new AwsServiceCacheBuilder(env, TestServices.getEndpointMap(), credentialsProvider)
            .addService(new DynamoDbAwsServiceRegistry()).build();

    processor = new ApiKeyAuthorizerRequestHandler(awsServices);
    apiKeysService = awsServices.getExtension(ApiKeysService.class);
  }

  /** {@link Context}. */
  private final Context context = new LambdaContextRecorder();

  @Test
  void excludesDelegationHeaderFromDebugLogs() {
    // given
    var original = awsServices.getLogger();
    var logs = new LoggerRecorder();
    var event = getInput(null);
    event.setHeaders(Map.of("X-FormKiQ-Delegation-Token", "synthetic-delegation-marker"));
    awsServices.setLogger(logs);
    try {
      // when
      var result = processor.handleRequest(event, this.context);

      // then
      assertEquals(false, result.get("isAuthorized"));
      assertFalse(logs.containsString("synthetic-delegation-marker"));
    } finally {
      awsServices.setLogger(original);
    }
  }

  private APIGatewayV2CustomAuthorizerEvent getInput(final String apiKey) {
    List<String> identitySource = apiKey != null ? List.of(apiKey) : Collections.emptyList();
    return APIGatewayV2CustomAuthorizerEvent.builder().withType("REQUEST")
        .withIdentitySource(identitySource).build();
  }

  /** Stored custom claims reach authorization without leaking between API keys. */
  @Test
  void testCustomClaimsAuthorization() throws Exception {
    // given
    String siteId = ID.uuid();
    ApiPermissionRole role = ApiPermissionRole.builder(ApiPermissionRoleType.READ).build();
    Map<String, Object> firstClaims = Map.of("department", "Legal", "roles", List.of("reviewer"),
        "active", true, "limit", 42.5, "count", 7.0, "adjustment", -3.25, "profile",
        Map.of("region", "north", "weights", List.of(0.0, -2.5)));
    Map<String, Object> secondClaims = Map.of("department", "Sales");
    String first = apiKeysService.createApiKey(siteId, "first", role, List.of(), firstClaims);
    String second = apiKeysService.createApiKey(siteId, "second", role, List.of(), secondClaims);

    // when
    Map<String, Object> firstResult = processor.handleRequest(getInput(first), this.context);
    Map<String, Object> secondResult = processor.handleRequest(getInput(second), this.context);
    ApiGatewayRequestEvent event = new ApiGatewayRequestEvent();
    ApiGatewayRequestContext requestContext = new ApiGatewayRequestContext();
    requestContext.setAuthorizer((Map<String, Object>) firstResult.get("context"));
    event.setRequestContext(requestContext);
    ApiAuthorization authorization = new ApiAuthorizationBuilder().build(event);
    Map<String, Object> secondContext = (Map<String, Object>) secondResult.get("context");
    final Map<String, Object> secondKeyClaims =
        (Map<String, Object>) secondContext.get("apiKeyClaims");

    // then
    assertEquals(Boolean.TRUE, firstResult.get("isAuthorized"));
    assertEquals(Boolean.TRUE, secondResult.get("isAuthorized"));
    assertEquals(firstClaims, authorization.getUserClaims());
    assertEquals("{\"department\":\"Sales\"}", secondKeyClaims.get("customClaims"));
    Map<String, Object> firstContext = (Map<String, Object>) firstResult.get("context");
    Map<String, Object> firstKeyClaims = (Map<String, Object>) firstContext.get("apiKeyClaims");
    assertInstanceOf(String.class, firstKeyClaims.get("customClaims"));
    assertEquals("first", authorization.getUsername());
    assertEquals(siteId, authorization.getSiteId());
    assertEquals(role.getPermissions(), authorization.getAllPermissions());
  }

  /**
   * Test Invalid API Key.
   *
   */
  @Test
  void testInvalidApiKey() {
    // given
    String apiKey = ID.uuid();

    APIGatewayV2CustomAuthorizerEvent is = getInput(apiKey);

    // when
    Map<String, Object> map = processor.handleRequest(is, this.context);

    // then
    assertEquals(Boolean.FALSE, map.get("isAuthorized"));
    Map<String, Object> ctx = (Map<String, Object>) map.get("context");
    Map<String, Object> claims = (Map<String, Object>) ctx.get("apiKeyClaims");
    assertEquals("{}", claims.get("customClaims"));
    assertEquals("[API_KEY]", claims.get("cognito:groups"));
    assertEquals("", claims.get("cognito:username"));
    assertEquals(new SiteApiPermissionRoles(List.of()).exportPermissionsAsString(),
        claims.get("sitePermissions"));
  }

  /**
   * Test Invalid very long API Key.
   *
   */
  @Test
  void testInvalidVeryLongApiKey() {
    // given
    final int len = 2000;
    String apiKey = Strings.generateRandomString(len);

    APIGatewayV2CustomAuthorizerEvent is = getInput(apiKey);

    // when
    Map<String, Object> map = processor.handleRequest(is, this.context);

    // then
    assertEquals(Boolean.FALSE, map.get("isAuthorized"));
    Map<String, Object> ctx = (Map<String, Object>) map.get("context");
    Map<String, Object> claims = (Map<String, Object>) ctx.get("apiKeyClaims");
    assertEquals("{}", claims.get("customClaims"));
    assertEquals("[API_KEY]", claims.get("cognito:groups"));
    assertEquals("", claims.get("cognito:username"));
    assertEquals(new SiteApiPermissionRoles(List.of()).exportPermissionsAsString(),
        claims.get("sitePermissions"));
  }

  /**
   * Test missing API Key.
   *
   */
  @Test
  void testMissingApiKey() {
    // given
    APIGatewayV2CustomAuthorizerEvent is = getInput(null);

    // when
    Map<String, Object> map = processor.handleRequest(is, this.context);

    // then
    assertEquals(Boolean.FALSE, map.get("isAuthorized"));

    Map<String, Object> ctx = (Map<String, Object>) map.get("context");
    Map<String, Object> claims = (Map<String, Object>) ctx.get("apiKeyClaims");
    assertEquals("{}", claims.get("customClaims"));
    assertEquals("[API_KEY]", claims.get("cognito:groups"));
    assertEquals("", claims.get("cognito:username"));
    assertEquals(new SiteApiPermissionRoles(List.of()).exportPermissionsAsString(),
        claims.get("sitePermissions"));
  }

  /** Scoped keys export their exact grant and stored site. */
  @Test
  void testScopedApiKey() {
    // given
    String siteId = ID.uuid();
    ApiPermissionRole role = ApiPermissionRole.builder(ApiPermissionRoleType.CUSTOM)
        .permissions(Set.of(ApiPermission.READ_DOCUMENT_ATTRIBUTES)).build();
    String key =
        apiKeysService.createApiKey(siteId, "scoped", role, List.of("other_WRITE"), Map.of());
    // when
    Map<String, Object> response = processor.handleRequest(getInput(key), this.context);
    Map<String, Object> claims =
        (Map<String, Object>) ((Map<String, Object>) response.get("context")).get("apiKeyClaims");
    SiteApiPermissionRoles decoded =
        SiteApiPermissionRoles.importPermissions((String) claims.get("sitePermissions"));
    // then
    assertEquals(Boolean.TRUE, response.get("isAuthorized"));
    assertEquals(1, decoded.roles().size());
    assertEquals(siteId, decoded.roles().iterator().next().siteId());
    assertEquals(role.getPermissions(), decoded.roles().iterator().next().role().getPermissions());
  }

  /**
   * Test VALID API Key.
   *
   */
  @Test
  void testValidApiKey() {
    // given
    for (String siteId : Arrays.asList(null, ID.uuid())) {

      String name = ID.uuid();

      ApiPermissionRole role = ApiPermissionRole.builder(ApiPermissionRoleType.CUSTOM)
          .permissions(Set.of(ApiPermission.READ, ApiPermission.WRITE, ApiPermission.DELETE))
          .build();
      String apiKey = apiKeysService.createApiKey(siteId, name, role, List.of(), Map.of());

      APIGatewayV2CustomAuthorizerEvent is = getInput(apiKey);

      // when
      Map<String, Object> map = processor.handleRequest(is, this.context);

      // then
      assertEquals(Boolean.TRUE, map.get("isAuthorized"));

      Map<String, Object> ctx = (Map<String, Object>) map.get("context");
      Map<String, Object> claims = (Map<String, Object>) ctx.get("apiKeyClaims");

      if (siteId != null) {
        assertEquals("[" + siteId + " API_KEY]", claims.get("cognito:groups"));
      } else {
        assertEquals("[default API_KEY]", claims.get("cognito:groups"));
      }

      assertEquals(name, claims.get("cognito:username"));
      assertEquals(Set.of(ApiPermission.DELETE, ApiPermission.READ, ApiPermission.WRITE),
          SiteApiPermissionRoles.importPermissions((String) claims.get("sitePermissions")).roles()
              .iterator().next().role().getPermissions());
    }
  }


  /**
   * Test VALID API Key with groups.
   *
   */
  @Test
  void testValidApiKeyWithGroups() {
    // given
    for (String siteId : Arrays.asList(null, ID.uuid())) {

      String name = ID.uuid();

      ApiPermissionRole role = ApiPermissionRole.builder(ApiPermissionRoleType.CUSTOM)
          .permissions(Set.of(ApiPermission.READ, ApiPermission.WRITE, ApiPermission.DELETE))
          .build();
      String apiKey =
          apiKeysService.createApiKey(siteId, name, role, List.of("test1", "test2"), Map.of());

      APIGatewayV2CustomAuthorizerEvent is = getInput(apiKey);

      // when
      Map<String, Object> map = processor.handleRequest(is, this.context);

      // then
      assertEquals(Boolean.TRUE, map.get("isAuthorized"));

      Map<String, Object> ctx = (Map<String, Object>) map.get("context");
      Map<String, Object> claims = (Map<String, Object>) ctx.get("apiKeyClaims");

      if (siteId != null) {
        assertEquals("[" + siteId + " test1 test2 API_KEY]", claims.get("cognito:groups"));
      } else {
        assertEquals("[default test1 test2 API_KEY]", claims.get("cognito:groups"));
      }

      assertEquals(name, claims.get("cognito:username"));
      assertEquals(Set.of(ApiPermission.DELETE, ApiPermission.READ, ApiPermission.WRITE),
          SiteApiPermissionRoles.importPermissions((String) claims.get("sitePermissions")).roles()
              .iterator().next().role().getPermissions());
    }
  }
}
