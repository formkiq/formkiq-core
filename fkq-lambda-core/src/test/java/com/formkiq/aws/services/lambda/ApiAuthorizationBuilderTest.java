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

import java.util.Locale;
import com.formkiq.aws.dynamodb.ApiPermissionRole;
import com.formkiq.aws.dynamodb.ApiPermissionRoleType;
import com.formkiq.aws.dynamodb.SiteApiPermissionRole;
import com.formkiq.aws.dynamodb.SiteApiPermissionRoles;
import org.junit.jupiter.api.function.Executable;
import com.formkiq.aws.services.lambda.exceptions.UnauthorizedException;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static com.formkiq.aws.dynamodb.SiteIdKeyGenerator.DEFAULT_SITE_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.fail;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import com.formkiq.aws.dynamodb.ApiAuthorization;
import com.formkiq.aws.dynamodb.ApiPermission;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.junit.jupiter.api.Test;

/**
 * 
 * Unit Test for {@link ApiAuthorization}.
 *
 */
class ApiAuthorizationBuilderTest {

  /** {@link Gson}. */
  private final Gson gson = new GsonBuilder().create();

  @Test
  void compactClaimsAloneDetermineGrantsAndDefaultSite() throws Exception {
    // given
    var legacy = Map.of("other", List.of("ADMIN"));
    var read = new SiteApiPermissionRoles(List.of(new SiteApiPermissionRole("finance",
        ApiPermissionRole.builder(ApiPermissionRoleType.READ).build())));
    for (String encoded : List.of(read.exportPermissionsAsString(), "{}")) {
      var event =
          getJwtEvent("Admins", Map.of("permissionsMap", legacy, "sitePermissions", encoded));

      // when
      var auth = new ApiAuthorizationBuilder().build(event);

      // then
      assertTrue(auth.getPermissions("other").isEmpty());
      if ("{}".equals(encoded)) {
        assertNull(auth.getSiteId());
        assertTrue(auth.getAllPermissions().isEmpty());
      } else {
        assertEquals("finance", auth.getSiteId());
        assertEquals(Set.of(ApiPermission.READ), auth.getAllPermissions());
      }
    }
  }

  @Test
  void emptyLegacyClaimsCannotRestoreAdmin() {
    // given
    var event = getJwtEvent("Admins", Map.of("permissionsMap", Map.of()));

    // when
    Executable operation = () -> new ApiAuthorizationBuilder().build(event);

    // then
    assertThrows(UnauthorizedException.class, operation);
  }

  /**
   * Get {@link ApiGatewayRequestEvent}.
   *
   * @return {@link ApiGatewayRequestEvent}
   */
  private ApiGatewayRequestEvent getApiKeyClaimsEvent() {
    ApiGatewayRequestEvent event = new ApiGatewayRequestEvent();
    ApiGatewayRequestContext content = new ApiGatewayRequestContext();

    Map<String, Object> claims = Map.of("cognito:groups", "[apitestsite API_KEY]",
        "cognito:username", "Test Read/Write/Delete Key", "permissions", "DELETE,READ,WRITE");

    Map<String, Object> authorizer = new HashMap<>(Map.of("apiKeyClaims", claims));
    authorizer.put("claims", null);
    content.setAuthorizer(authorizer);
    event.setRequestContext(content);

    return event;
  }

  /**
   * Get {@link ApiGatewayRequestEvent}.
   *
   * @param group {@link String}
   * @return {@link ApiGatewayRequestEvent}
   */
  private ApiGatewayRequestEvent getApiKeyJwtEvent(final String group) {
    ApiGatewayRequestEvent event = new ApiGatewayRequestEvent();
    ApiGatewayRequestContext content = new ApiGatewayRequestContext();
    content.setAuthorizer(
        Map.of("apiKeyClaims", Map.of("permissions", "read,write", "cognito:groups", group)));
    event.setRequestContext(content);
    return event;
  }

  /**
   * Get {@link ApiGatewayRequestEvent}.
   *
   * @param groups {@link List} {@link String}
   * @param permissions {@link Map}
   * @return {@link ApiGatewayRequestEvent}
   */
  private ApiGatewayRequestEvent getExplicitSitesJwtEvent(final List<String> groups,
      final Map<String, List<String>> permissions) {
    ApiGatewayRequestEvent event = new ApiGatewayRequestEvent();
    event.setPath("/mypath");
    ApiGatewayRequestContext content = new ApiGatewayRequestContext();

    var roles = permissions.entrySet().stream()
        .map(entry -> new SiteApiPermissionRole(entry.getKey(),
            ApiPermissionRole.builder(ApiPermissionRoleType.CUSTOM)
                .permissions(entry.getValue().stream()
                    .map(name -> ApiPermission.valueOf(name.toUpperCase(Locale.ROOT))).toList())
                .build()))
        .toList();
    String encoded = new SiteApiPermissionRoles(roles).exportPermissionsAsString();
    Map<String, Object> claims = Map.of("username", "oktaidp_test@formkiq.com", "sitesClaims", gson
        .toJson(Map.of("cognito:groups", String.join(" ", groups), "sitePermissions", encoded)));
    content.setAuthorizer(Map.of("claims", claims));
    event.setRequestContext(content);

    return event;
  }

  /**
   * Get {@link ApiGatewayRequestEvent}.
   * 
   * @param group group claim
   * @return {@link ApiGatewayRequestEvent}
   */
  private ApiGatewayRequestEvent getJwtEvent(final Object group) {
    return getJwtEvent(group, Map.of());
  }

  private ApiGatewayRequestEvent getJwtEvent(final Object group,
      final Map<String, Object> additionalClaims) {
    ApiGatewayRequestEvent event = new ApiGatewayRequestEvent();
    ApiGatewayRequestContext content = new ApiGatewayRequestContext();
    Map<String, Object> claims =
        new HashMap<>(Map.of("cognito:username", "myuser", "cognito:groups", group));
    claims.putAll(additionalClaims);
    content.setAuthorizer(Map.of("claims", claims));
    event.setRequestContext(content);
    return event;
  }

  /**
   * Get {@link ApiGatewayRequestEvent}.
   * 
   * @param userArn {@link String}
   * @return {@link ApiGatewayRequestEvent}
   */
  private ApiGatewayRequestEvent getUserArnEvent(final String userArn) {
    ApiGatewayRequestEvent event = new ApiGatewayRequestEvent();
    ApiGatewayRequestContext content = new ApiGatewayRequestContext();
    content.setIdentity(Map.of("userArn", userArn));
    event.setRequestContext(content);
    return event;
  }

  @Test
  void rejectsLegacyOnlySiteClaims() {
    // given
    var event = getJwtEvent("Admins", Map.of("sitesClaims", gson.toJson(Map.of("cognito:groups",
        "Admins", "permissionsMap", Map.of(DEFAULT_SITE_ID, List.of("READ"))))));

    // when
    Executable operation = () -> new ApiAuthorizationBuilder().build(event);

    // then
    assertThrows(UnauthorizedException.class, operation);
  }

  /**
   * Basic 'default'/SiteId access.
   */
  @Test
  void testApiAuthorizer01() throws Exception {
    // given
    String s0 = "[default]";
    String s1 = "[finance]";

    ApiGatewayRequestEvent event0 = getJwtEvent(s0);
    ApiGatewayRequestEvent event1 = getJwtEvent(s1);

    // when
    final ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);
    final ApiAuthorization api1 = new ApiAuthorizationBuilder().build(event1);

    // then
    assertEquals(DEFAULT_SITE_ID, api0.getSiteId());
    assertEquals(DEFAULT_SITE_ID, String.join(",", api0.getSiteIds()));
    assertEquals("DELETE,READ,WRITE", api0.getAllPermissions().stream().map(Enum::name).sorted()
        .collect(Collectors.joining(",")));
    assertEquals("groups: default (DELETE,READ,WRITE)", api0.getAccessSummary());
    assertEquals(DEFAULT_SITE_ID, String.join(",", api0.getRoles()));
    assertEquals("myuser", api0.getUsername());

    assertEquals("finance", api1.getSiteId());
    assertEquals("finance", String.join(",", api1.getSiteIds()));
    assertEquals("DELETE,READ,WRITE", api1.getAllPermissions().stream().map(Enum::name).sorted()
        .collect(Collectors.joining(",")));
    assertEquals("groups: finance (DELETE,READ,WRITE)", api1.getAccessSummary());
    assertEquals("finance", String.join(",", api1.getRoles()));
    assertEquals("myuser", api1.getUsername());
  }

  /**
   * Basic 'default_read' access.
   */
  @Test
  void testApiAuthorizer02() throws Exception {
    // given
    String s0 = "[default_read]";
    String s1 = "[finance_read]";
    ApiGatewayRequestEvent event0 = getJwtEvent(s0);
    ApiGatewayRequestEvent event1 = getJwtEvent(s1);

    // when
    final ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);
    final ApiAuthorization api1 = new ApiAuthorizationBuilder().build(event1);

    // then
    assertEquals(DEFAULT_SITE_ID, api0.getSiteId());
    assertEquals(DEFAULT_SITE_ID, String.join(",", api0.getSiteIds()));
    assertEquals("READ",
        api0.getAllPermissions().stream().map(Enum::name).collect(Collectors.joining(",")));
    assertEquals("groups: default (READ)", api0.getAccessSummary());
    assertEquals("default_read", String.join(",", api0.getRoles()));

    assertEquals("finance", api1.getSiteId());
    assertEquals("finance", String.join(",", api1.getSiteIds()));
    assertEquals("READ",
        api1.getAllPermissions().stream().map(Enum::name).collect(Collectors.joining(",")));
    assertEquals("groups: finance (READ)", api1.getAccessSummary());
    assertEquals("finance_read", String.join(",", api1.getRoles()));
  }

  /**
   * Basic 'Admin' access.
   */
  @Test
  void testApiAuthorizer03() throws Exception {
    // given
    String s0 = "[Admins default]";
    String s1 = "[Admins finance]";
    ApiGatewayRequestEvent event0 = getJwtEvent(s0);
    ApiGatewayRequestEvent event1 = getJwtEvent(s1);

    // when
    final ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);
    final ApiAuthorization api1 = new ApiAuthorizationBuilder().build(event1);

    // then
    assertEquals(DEFAULT_SITE_ID, api0.getSiteId());
    assertEquals(DEFAULT_SITE_ID, String.join(",", api0.getSiteIds()));
    assertEquals("ADMIN,DELETE,GOVERN,READ,WRITE", api0.getAllPermissions().stream().map(Enum::name)
        .sorted().collect(Collectors.joining(",")));
    assertEquals("groups: default (ADMIN,DELETE,GOVERN,READ,WRITE)", api0.getAccessSummary());
    assertEquals("default,Admins", String.join(",", api0.getRoles()));

    assertEquals("finance", api1.getSiteId());
    assertEquals("finance", String.join(",", api1.getSiteIds()));
    assertEquals("ADMIN,DELETE,GOVERN,READ,WRITE", api1.getAllPermissions().stream().map(Enum::name)
        .sorted().collect(Collectors.joining(",")));
    assertEquals("groups: finance (ADMIN,DELETE,GOVERN,READ,WRITE)", api1.getAccessSummary());
    assertEquals("Admins,finance", String.join(",", api1.getRoles()));
  }

  /**
   * Basic 'admin' access.
   */
  @Test
  void testApiAuthorizer04() throws Exception {
    // given
    String s0 = "[admins default]";
    String s1 = "[admins finance]";
    ApiGatewayRequestEvent event0 = getJwtEvent(s0);
    ApiGatewayRequestEvent event1 = getJwtEvent(s1);

    // when
    final ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);
    final ApiAuthorization api1 = new ApiAuthorizationBuilder().build(event1);

    // then
    assertEquals(DEFAULT_SITE_ID, api0.getSiteId());
    assertEquals(DEFAULT_SITE_ID, String.join(",", api0.getSiteIds()));
    assertEquals("ADMIN,DELETE,GOVERN,READ,WRITE", api0.getAllPermissions().stream().map(Enum::name)
        .sorted().collect(Collectors.joining(",")));
    assertEquals("groups: default (ADMIN,DELETE,GOVERN,READ,WRITE)", api0.getAccessSummary());
    assertEquals("default,admins", String.join(",", api0.getRoles()));

    assertEquals("finance", api1.getSiteId());
    assertEquals("finance", String.join(",", api1.getSiteIds()));
    assertEquals("ADMIN,DELETE,GOVERN,READ,WRITE", api1.getAllPermissions().stream().map(Enum::name)
        .sorted().collect(Collectors.joining(",")));
    assertEquals("groups: finance (ADMIN,DELETE,GOVERN,READ,WRITE)", api1.getAccessSummary());
    assertEquals("admins,finance", String.join(",", api1.getRoles()));
  }

  /**
   * Multiple SiteId access with 'siteId' query.
   */
  @Test
  void testApiAuthorizer05() throws Exception {
    // given
    String s0 = "[default other]";
    String s1 = "[finance other]";

    ApiGatewayRequestEvent event0 = getJwtEvent(s0);
    event0.setQueryStringParameters(Map.of("siteId", "other"));

    ApiGatewayRequestEvent event1 = getJwtEvent(s1);
    event1.setQueryStringParameters(Map.of("siteId", "other"));

    // when
    final ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);
    final ApiAuthorization api1 = new ApiAuthorizationBuilder().build(event1);

    // then
    assertEquals("other", api0.getSiteId());
    assertEquals("default,other", String.join(",", api0.getSiteIds()));
    assertEquals("DELETE,READ,WRITE", api0.getAllPermissions().stream().map(Enum::name).sorted()
        .collect(Collectors.joining(",")));
    assertEquals("groups: default (DELETE,READ,WRITE), other (DELETE,READ,WRITE)",
        api0.getAccessSummary());
    assertEquals("default,other", String.join(",", api0.getRoles()));

    assertEquals("other", api1.getSiteId());
    assertEquals("finance,other", String.join(",", api1.getSiteIds()));
    assertEquals("DELETE,READ,WRITE", api1.getAllPermissions().stream().map(Enum::name).sorted()
        .collect(Collectors.joining(",")));
    assertEquals("groups: finance (DELETE,READ,WRITE), other (DELETE,READ,WRITE)",
        api1.getAccessSummary());
    assertEquals("other,finance", String.join(",", api1.getRoles()));
  }

  /**
   * Multiple SiteId access without 'siteId' query.
   */
  @Test
  void testApiAuthorizer06() throws Exception {
    // given
    String s0 = "[default other]";

    ApiGatewayRequestEvent event = getJwtEvent(s0);

    // when
    ApiAuthorization api = new ApiAuthorizationBuilder().build(event);

    // then
    assertNull(api.getSiteId());
    assertEquals("default,other", String.join(",", api.getSiteIds()));
    assertEquals("DELETE,READ,WRITE",
        api.getAllPermissions().stream().map(Enum::name).sorted().collect(Collectors.joining(",")));
    assertEquals("DELETE,READ,WRITE", api.getPermissions(DEFAULT_SITE_ID).stream().map(Enum::name)
        .sorted().collect(Collectors.joining(",")));
    assertEquals("DELETE,READ,WRITE", api.getPermissions("other").stream().map(Enum::name).sorted()
        .collect(Collectors.joining(",")));
    assertEquals("groups: default (DELETE,READ,WRITE), other (DELETE,READ,WRITE)",
        api.getAccessSummary());
    assertEquals("default,other", String.join(",", api.getRoles()));
  }

  /**
   * UserArn assume-role / user:.
   */
  @Test
  void testApiAuthorizer07() throws Exception {
    // given
    String userArn0 = "arn:aws:sts::111111111111:assumed-role/formkiqIUK/ApiGatewayInvokeRole";
    String userArn1 = "arn:aws:iam::1111111111111111:user/" + UUID.randomUUID();

    for (String userArn : Arrays.asList(userArn0, userArn1)) {

      ApiGatewayRequestEvent event0 = getUserArnEvent(userArn);

      // when
      ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);

      // then
      assertEquals(DEFAULT_SITE_ID, api0.getSiteId());
      assertEquals(DEFAULT_SITE_ID, String.join(",", api0.getSiteIds()));
      assertEquals("ADMIN,DELETE,GOVERN,READ,WRITE", api0.getAllPermissions().stream()
          .map(Enum::name).sorted().collect(Collectors.joining(",")));
      assertEquals("groups: default (ADMIN,DELETE,GOVERN,READ,WRITE)", api0.getAccessSummary());
      assertEquals("", String.join(",", api0.getRoles()));

      // given
      ApiGatewayRequestEvent event1 = getUserArnEvent(userArn);
      event1.setQueryStringParameters(Map.of("siteId", "finance"));

      // when
      ApiAuthorization api1 = new ApiAuthorizationBuilder().build(event1);

      // then
      assertEquals("finance", api1.getSiteId());
      assertEquals("finance", String.join(",", api1.getSiteIds()));
      assertEquals("ADMIN,DELETE,GOVERN,READ,WRITE", api1.getAllPermissions().stream()
          .map(Enum::name).sorted().collect(Collectors.joining(",")));
      assertEquals("groups: finance (ADMIN,DELETE,GOVERN,READ,WRITE)", api1.getAccessSummary());
      assertEquals("", String.join(",", api1.getRoles()));
    }
  }

  /**
   * Invalid UserArn.
   */
  @Test
  void testApiAuthorizer08() throws Exception {
    // given
    String userArn = "arn:aws:sts::111111111111:another/formkiqIUK/ApiGatewayInvokeRole";

    ApiGatewayRequestEvent event = getUserArnEvent(userArn);

    // when
    ApiAuthorization api = new ApiAuthorizationBuilder().build(event);

    // then
    assertNull(api.getSiteId());
    assertEquals("", String.join(",", api.getSiteIds()));
    assertEquals("",
        api.getAllPermissions().stream().map(Enum::name).collect(Collectors.joining(",")));
    assertEquals("no groups", api.getAccessSummary());
    assertEquals("", String.join(",", api.getRoles()));
  }

  /**
   * multiple groups.
   */
  @Test
  void testApiAuthorizer09() throws Exception {
    // given
    String s = "[finance other]";

    ApiGatewayRequestEvent event = getJwtEvent(s);
    event.setQueryStringParameters(Map.of("siteId", "finance"));

    // when
    final ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event);

    // then
    assertEquals("finance", api0.getSiteId());
    assertEquals("finance,other", String.join(",", api0.getSiteIds()));
    assertEquals("DELETE,READ,WRITE", api0.getAllPermissions().stream().map(Enum::name).sorted()
        .collect(Collectors.joining(",")));
    assertEquals("groups: finance (DELETE,READ,WRITE), other (DELETE,READ,WRITE)",
        api0.getAccessSummary());
    assertEquals("other,finance", String.join(",", api0.getRoles()));
  }

  /**
   * User has 'default' & 'default_read'.
   */
  @Test
  void testApiAuthorizer10() throws Exception {
    // given
    String s0 = "[default default_read]";
    String s1 = "[finance finance_read]";

    ApiGatewayRequestEvent event0 = getJwtEvent(s0);
    ApiGatewayRequestEvent event1 = getJwtEvent(s1);

    // when
    final ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);
    final ApiAuthorization api1 = new ApiAuthorizationBuilder().build(event1);

    // then
    assertEquals(DEFAULT_SITE_ID, api0.getSiteId());
    assertEquals(DEFAULT_SITE_ID, String.join(",", api0.getSiteIds()));
    assertEquals("DELETE,READ,WRITE", api0.getAllPermissions().stream().map(Enum::name)
        .sorted(String::compareTo).collect(Collectors.joining(",")));
    assertEquals("groups: default (DELETE,READ,WRITE)", api0.getAccessSummary());
    assertEquals("default,default_read", String.join(",", api0.getRoles()));

    assertEquals("finance", api1.getSiteId());
    assertEquals("finance", String.join(",", api1.getSiteIds()));
    assertEquals("DELETE,READ,WRITE", api1.getAllPermissions().stream().map(Enum::name).sorted()
        .collect(Collectors.joining(",")));
    assertEquals("groups: finance (DELETE,READ,WRITE)", api1.getAccessSummary());
    assertEquals("finance,finance_read", String.join(",", api1.getRoles()));
  }

  /**
   * Basic API Key 'default'/SiteId access.
   */
  @Test
  void testApiAuthorizer11() throws Exception {
    // given
    ApiGatewayRequestEvent event0 = getApiKeyJwtEvent(DEFAULT_SITE_ID);
    ApiGatewayRequestEvent event1 = getApiKeyJwtEvent("finance");

    // when
    final ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);
    final ApiAuthorization api1 = new ApiAuthorizationBuilder().build(event1);

    // then
    assertEquals(DEFAULT_SITE_ID, api0.getSiteId());
    assertEquals(DEFAULT_SITE_ID, String.join(",", api0.getSiteIds()));
    assertEquals("READ,WRITE", api0.getAllPermissions().stream().map(Enum::name).sorted()
        .collect(Collectors.joining(",")));
    assertEquals("groups: default (READ,WRITE)", api0.getAccessSummary());
    assertEquals(DEFAULT_SITE_ID, String.join(",", api0.getRoles()));

    assertEquals("finance", api1.getSiteId());
    assertEquals("finance", String.join(",", api1.getSiteIds()));
    assertEquals("READ,WRITE", api1.getAllPermissions().stream().map(Enum::name).sorted()
        .collect(Collectors.joining(",")));
    assertEquals("groups: finance (READ,WRITE)", api1.getAccessSummary());
    assertEquals("finance", String.join(",", api1.getRoles()));
  }

  /**
   * Basic 'authentication_only' access.
   */
  @Test
  void testApiAuthorizer12() throws Exception {
    // given
    String s0 = "[authentication_only]";
    ApiGatewayRequestEvent event0 = getJwtEvent(s0);

    // when
    ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);

    // then
    assertNull(api0.getSiteId());
    assertEquals("", String.join(",", api0.getSiteIds()));
    assertEquals("",
        api0.getAllPermissions().stream().map(Enum::name).collect(Collectors.joining(",")));
    assertEquals("no groups", api0.getAccessSummary());
    assertEquals("authentication_only", String.join(",", api0.getRoles()));
  }

  /**
   * Basic 'authentication_only' access.
   */
  @Test
  void testApiAuthorizer13() throws Exception {
    // given
    String s0 = "[finance authentication_only]";
    ApiGatewayRequestEvent event0 = getJwtEvent(s0);

    // when
    ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);

    // then
    assertEquals("finance", api0.getSiteId());
    assertEquals("finance", String.join(",", api0.getSiteIds()));
    assertEquals("DELETE,READ,WRITE", api0.getAllPermissions().stream().map(Enum::name).sorted()
        .collect(Collectors.joining(",")));
    assertEquals("groups: finance (DELETE,READ,WRITE)", api0.getAccessSummary());
    assertEquals("authentication_only,finance", String.join(",", api0.getRoles()));
  }

  /**
   * Basic 'Admins' only access.
   */
  @Test
  void testApiAuthorizer14() throws Exception {
    // given
    String s0 = "[Admins]";
    ApiGatewayRequestEvent event0 = getJwtEvent(s0);

    // when
    ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);

    // then
    assertEquals(DEFAULT_SITE_ID, api0.getSiteId());
    assertEquals(DEFAULT_SITE_ID, String.join(",", api0.getSiteIds()));
    assertEquals("ADMIN,DELETE,GOVERN,READ,WRITE", api0.getAllPermissions().stream().map(Enum::name)
        .sorted().collect(Collectors.joining(",")));
    assertEquals("groups: default (ADMIN,DELETE,GOVERN,READ,WRITE)", api0.getAccessSummary());
    assertEquals("Admins", String.join(",", api0.getRoles()));
  }

  /**
   * Empty groups access.
   */
  @Test
  void testApiAuthorizer15() throws Exception {
    // given
    String s0 = "[]";
    ApiGatewayRequestEvent event0 = getJwtEvent(s0);

    // when
    ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);

    // then
    assertNull(api0.getSiteId());
    assertEquals("", String.join(",", api0.getSiteIds()));
    assertEquals("",
        api0.getAllPermissions().stream().map(Enum::name).collect(Collectors.joining(",")));
    assertEquals("no groups", api0.getAccessSummary());
    assertEquals("", String.join(",", api0.getRoles()));
  }

  /**
   * 'Admin' access across multiple sites.
   */
  @Test
  void testApiAuthorizer16() throws Exception {
    // given
    String s0 = "[Admins default sample]";
    ApiGatewayRequestEvent event0 = getJwtEvent(s0);

    // when
    final ApiAuthorization api = new ApiAuthorizationBuilder().build(event0);

    // then
    assertNull(api.getSiteId());
    assertEquals("default,sample", String.join(",", api.getSiteIds()));
    assertEquals("ADMIN,DELETE,GOVERN,READ,WRITE", api.getPermissions(DEFAULT_SITE_ID).stream()
        .map(Enum::name).sorted().collect(Collectors.joining(",")));
    assertEquals("ADMIN,DELETE,GOVERN,READ,WRITE", api.getPermissions("sample").stream()
        .map(Enum::name).sorted().collect(Collectors.joining(",")));
    assertEquals("ADMIN,DELETE,GOVERN,READ,WRITE", api.getPermissions("another").stream()
        .map(Enum::name).sorted().collect(Collectors.joining(",")));
    assertEquals("ADMIN,DELETE,GOVERN,READ,WRITE",
        api.getAllPermissions().stream().map(Enum::name).sorted().collect(Collectors.joining(",")));
    assertEquals(
        "groups: default (ADMIN,DELETE,GOVERN,READ,WRITE), sample (ADMIN,DELETE,GOVERN,READ,WRITE)",
        api.getAccessSummary());
    assertEquals("default,Admins,sample", String.join(",", api.getRoles()));
  }

  /**
   * multiple group with path parameter.
   */
  @Test
  void testApiAuthorizer17() throws Exception {
    // given
    String s = "[finance other]";

    ApiGatewayRequestEvent event = getJwtEvent(s);
    event.setPathParameters(Map.of("siteId", "finance"));

    // when
    final ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event);

    // then
    assertEquals("finance", api0.getSiteId());
    assertEquals("finance,other", String.join(",", api0.getSiteIds()));
    assertEquals("DELETE,READ,WRITE", api0.getAllPermissions().stream().map(Enum::name).sorted()
        .collect(Collectors.joining(",")));
    assertEquals("groups: finance (DELETE,READ,WRITE), other (DELETE,READ,WRITE)",
        api0.getAccessSummary());
    assertEquals("other,finance", String.join(",", api0.getRoles()));
  }

  /**
   * Multiple SiteId access with 'siteId' path parameter.
   */
  @Test
  void testApiAuthorizer18() throws Exception {
    // given
    String s0 = "[default other]";
    String s1 = "[finance other]";

    ApiGatewayRequestEvent event0 = getJwtEvent(s0);
    event0.setPathParameters(Map.of("siteId", "other"));

    ApiGatewayRequestEvent event1 = getJwtEvent(s1);
    event1.setPathParameters(Map.of("siteId", "other"));

    // when
    final ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);
    final ApiAuthorization api1 = new ApiAuthorizationBuilder().build(event1);

    // then
    assertEquals("other", api0.getSiteId());
    assertEquals("default,other", String.join(",", api0.getSiteIds()));
    assertEquals("DELETE,READ,WRITE", api0.getAllPermissions().stream().map(Enum::name).sorted()
        .collect(Collectors.joining(",")));
    assertEquals("groups: default (DELETE,READ,WRITE), other (DELETE,READ,WRITE)",
        api0.getAccessSummary());
    assertEquals("default,other", String.join(",", api0.getRoles()));

    assertEquals("other", api1.getSiteId());
    assertEquals("finance,other", String.join(",", api1.getSiteIds()));
    assertEquals("DELETE,READ,WRITE", api1.getAllPermissions().stream().map(Enum::name).sorted()
        .collect(Collectors.joining(",")));
    assertEquals("groups: finance (DELETE,READ,WRITE), other (DELETE,READ,WRITE)",
        api1.getAccessSummary());
    assertEquals("other,finance", String.join(",", api1.getRoles()));
  }

  /**
   * Compact site permissions.
   */
  @Test
  void testApiAuthorizer19() throws Exception {
    // given
    ApiGatewayRequestEvent event0 = getExplicitSitesJwtEvent(List.of(DEFAULT_SITE_ID, "test"),
        Map.of(DEFAULT_SITE_ID, List.of(ApiPermission.READ.name()), "test",
            List.of(ApiPermission.WRITE.name(), ApiPermission.DELETE.name())));

    // when
    final ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);

    // then
    assertNull(api0.getSiteId());
    assertEquals("default,test", String.join(",", api0.getSiteIds()));
    assertEquals("DELETE,READ,WRITE", api0.getAllPermissions().stream().map(Enum::name).sorted()
        .collect(Collectors.joining(",")));
    assertEquals("READ", api0.getPermissions(DEFAULT_SITE_ID).stream().map(Enum::name)
        .collect(Collectors.joining(",")));
    assertEquals("DELETE,WRITE",
        api0.getPermissions("test").stream().map(Enum::name).collect(Collectors.joining(",")));
    assertEquals("groups: default (READ), test (DELETE,WRITE)", api0.getAccessSummary());
    assertEquals("default,test", String.join(",", api0.getRoles()));
    assertEquals("oktaidp_test@formkiq.com", api0.getUsername());
  }

  /**
   * Compact site permissions missing permission for site.
   */
  @Test
  void testApiAuthorizer20() throws Exception {
    // given
    ApiGatewayRequestEvent event0 = getExplicitSitesJwtEvent(List.of(DEFAULT_SITE_ID, "test"),
        Map.of(DEFAULT_SITE_ID, List.of(ApiPermission.READ.name())));

    // when
    final ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);

    // then
    assertEquals(DEFAULT_SITE_ID, api0.getSiteId());
    assertEquals(DEFAULT_SITE_ID, String.join(",", api0.getSiteIds()));
    assertEquals("READ",
        api0.getAllPermissions().stream().map(Enum::name).collect(Collectors.joining(",")));
    assertEquals("READ", api0.getPermissions(DEFAULT_SITE_ID).stream().map(Enum::name)
        .collect(Collectors.joining(",")));
    assertEquals("",
        api0.getPermissions("test").stream().map(Enum::name).collect(Collectors.joining(",")));
    assertEquals("groups: default (READ)", api0.getAccessSummary());
    assertEquals("default,test", String.join(",", api0.getRoles()));
  }

  /**
   * Compact site permissions invalid permission for site.
   */
  @Test
  void testApiAuthorizer21() throws Exception {
    // given
    var event = getJwtEvent("Admins", Map.of("sitePermissions", "invalid", "permissionsMap",
        Map.of(DEFAULT_SITE_ID, List.of("READ"))));

    // when
    Executable operation = () -> new ApiAuthorizationBuilder().build(event);

    // then
    assertThrows(UnauthorizedException.class, operation);
  }

  /**
   * Compact site permissions with Admins.
   */
  @Test
  void testApiAuthorizer22() throws Exception {
    // given
    ApiGatewayRequestEvent event0 = getExplicitSitesJwtEvent(List.of("Admins"), Map.of());

    // when
    ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);

    // then
    assertNull(api0.getSiteId());
    assertEquals("", String.join(",", api0.getSiteIds()));
    assertEquals("", api0.getAllPermissions().stream().map(Enum::name).sorted()
        .collect(Collectors.joining(",")));
    assertEquals("no groups", api0.getAccessSummary());
    assertEquals("Admins", String.join(",", api0.getRoles()));
  }

  /**
   * Compact site permissions with user.
   */
  @Test
  void testApiAuthorizer23() throws Exception {
    // given
    ApiGatewayRequestEvent event0 =
        getExplicitSitesJwtEvent(List.of("student", "test", "joe"), Map.of("student",
            List.of("read", "write"), "test", List.of("delete"), "joe", List.of("govern")));

    // when
    final ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);

    // then
    assertNull(api0.getSiteId());
    assertEquals("joe,student,test", String.join(",", api0.getSiteIds()));
    assertEquals("DELETE,GOVERN,READ,WRITE", api0.getAllPermissions().stream().map(Enum::name)
        .sorted().collect(Collectors.joining(",")));
    assertEquals("READ,WRITE",
        api0.getPermissions("student").stream().map(Enum::name).collect(Collectors.joining(",")));
    assertEquals("DELETE",
        api0.getPermissions("test").stream().map(Enum::name).collect(Collectors.joining(",")));
    assertEquals("GOVERN",
        api0.getPermissions("joe").stream().map(Enum::name).collect(Collectors.joining(",")));
    assertEquals("groups: joe (GOVERN), student (READ,WRITE), test (DELETE)",
        api0.getAccessSummary());
    assertEquals("joe,test,student", String.join(",", api0.getRoles()));
  }

  /**
   * Basic 'default_govern' access.
   */
  @Test
  void testApiAuthorizer24() throws Exception {
    // given
    String s0 = "[default_govern]";
    String s1 = "[finance_govern]";
    ApiGatewayRequestEvent event0 = getJwtEvent(s0);
    ApiGatewayRequestEvent event1 = getJwtEvent(s1);

    // when
    final ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);
    final ApiAuthorization api1 = new ApiAuthorizationBuilder().build(event1);

    // then
    assertEquals(DEFAULT_SITE_ID, api0.getSiteId());
    assertEquals(DEFAULT_SITE_ID, String.join(",", api0.getSiteIds()));
    assertEquals("DELETE,GOVERN,READ,WRITE", api0.getAllPermissions().stream().map(Enum::name)
        .sorted().collect(Collectors.joining(",")));
    assertEquals("groups: default (DELETE,GOVERN,READ,WRITE)", api0.getAccessSummary());
    assertEquals("default_govern", String.join(",", api0.getRoles()));

    assertEquals("finance", api1.getSiteId());
    assertEquals("finance", String.join(",", api1.getSiteIds()));
    assertEquals("DELETE,GOVERN,READ,WRITE", api1.getAllPermissions().stream().map(Enum::name)
        .sorted().collect(Collectors.joining(",")));
    assertEquals("groups: finance (DELETE,GOVERN,READ,WRITE)", api1.getAccessSummary());
    assertEquals("finance_govern", String.join(",", api1.getRoles()));
  }

  /**
   * Compact site permissions with user in default group.
   */
  @Test
  void testApiAuthorizer25() throws Exception {
    // given
    ApiGatewayRequestEvent event0 =
        getExplicitSitesJwtEvent(List.of("default"), Map.of("default", List.of("read")));

    // when
    final ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);

    // then
    assertEquals("default", api0.getSiteId());
    assertEquals("default", String.join(",", api0.getSiteIds()));
    assertEquals("READ",
        api0.getAllPermissions().stream().map(Enum::name).collect(Collectors.joining(",")));
    assertEquals("READ",
        api0.getPermissions("default").stream().map(Enum::name).collect(Collectors.joining(",")));
    assertEquals("groups: default (READ)", api0.getAccessSummary());
    assertEquals("default", String.join(",", api0.getRoles()));
  }

  /**
   * Basic 'Admins' only access.
   */
  @Test
  void testApiAuthorizerAdminsWithRandomSiteId() throws Exception {
    // given
    String s0 = "[Admins]";
    ApiGatewayRequestEvent event0 = getJwtEvent(s0);
    event0.setPath("/random");
    event0.setQueryStringParameters(Map.of("siteId", "global"));

    // when
    ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);

    // then
    assertEquals("global", api0.getSiteId());
    assertEquals("global", String.join(",", api0.getSiteIds()));
    assertEquals("ADMIN,DELETE,GOVERN,READ,WRITE", api0.getAllPermissions().stream().map(Enum::name)
        .sorted().collect(Collectors.joining(",")));
    assertEquals("groups: global (ADMIN,DELETE,GOVERN,READ,WRITE)", api0.getAccessSummary());
    assertEquals("Admins", String.join(",", api0.getRoles()));
  }

  /**
   * Basic 'default'/SiteId access with API_KEY.
   */
  @Test
  void testApiAuthorizerApiKeyAutomatic() throws Exception {
    // given
    String s0 = "[default API_KEY]";
    String s1 = "[finance API_KEY]";

    ApiGatewayRequestEvent event0 = getJwtEvent(s0);
    ApiGatewayRequestEvent event1 = getJwtEvent(s1);

    // when
    final ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);
    final ApiAuthorization api1 = new ApiAuthorizationBuilder().build(event1);

    // then
    assertEquals(DEFAULT_SITE_ID, api0.getSiteId());
    assertEquals(DEFAULT_SITE_ID, String.join(",", api0.getSiteIds()));
    assertEquals("DELETE,READ,WRITE", api0.getAllPermissions().stream().map(Enum::name).sorted()
        .collect(Collectors.joining(",")));
    assertEquals("groups: default (DELETE,READ,WRITE)", api0.getAccessSummary());
    assertEquals(DEFAULT_SITE_ID + ",API_KEY", String.join(",", api0.getRoles()));
    assertEquals("myuser", api0.getUsername());

    assertEquals("finance", api1.getSiteId());
    assertEquals("finance", String.join(",", api1.getSiteIds()));
    assertEquals("DELETE,READ,WRITE", api1.getAllPermissions().stream().map(Enum::name).sorted()
        .collect(Collectors.joining(",")));
    assertEquals("groups: finance (DELETE,READ,WRITE)", api1.getAccessSummary());
    assertEquals("API_KEY,finance", String.join(",", api1.getRoles()));
    assertEquals("myuser", api1.getUsername());
  }

  /**
   * Compact site permissions with 'API_KEY'.
   */
  @Test
  void testApiAuthorizerApiKeyExplicit() throws Exception {
    // given
    ApiGatewayRequestEvent event0 =
        getExplicitSitesJwtEvent(List.of("API_KEY", "finance"), Map.of("finance", List.of("read")));

    // when
    final ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);

    // then
    assertEquals("finance", api0.getSiteId());
    assertEquals("finance", String.join(",", api0.getSiteIds()));
    assertEquals("READ",
        api0.getAllPermissions().stream().map(Enum::name).collect(Collectors.joining(",")));
    assertEquals("",
        api0.getPermissions("global").stream().map(Enum::name).collect(Collectors.joining(",")));
    assertEquals("groups: finance (READ)", api0.getAccessSummary());
    assertEquals("API_KEY,finance", String.join(",", api0.getRoles()));
    assertEquals("oktaidp_test@formkiq.com", api0.getUsername());
  }

  /**
   * Compact site permissions with 'API_KEY' with apiKeyClaims.
   */
  @Test
  void testApiAuthorizerApiKeyExplicitNoUsername() throws Exception {
    // given
    ApiGatewayRequestEvent event0 = getApiKeyClaimsEvent();

    // when
    final ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);

    // then
    assertEquals("apitestsite", api0.getSiteId());
    assertEquals("apitestsite", String.join(",", api0.getSiteIds()));
    assertEquals("DELETE,READ,WRITE", api0.getAllPermissions().stream().map(Enum::name).sorted()
        .collect(Collectors.joining(",")));
    assertEquals("",
        api0.getPermissions("global").stream().map(Enum::name).collect(Collectors.joining(",")));
    assertEquals("groups: apitestsite (DELETE,READ,WRITE)", api0.getAccessSummary());
    assertEquals("API_KEY,apitestsite", String.join(",", api0.getRoles()));
    assertEquals("Test Read/Write/Delete Key", api0.getUsername());
  }

  /**
   * Compact site permissions with 'global'.
   */
  @Test
  void testApiAuthorizerGlobal() throws Exception {
    // given
    ApiGatewayRequestEvent event0 = getExplicitSitesJwtEvent(List.of("global"), Map.of());

    // when
    final ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);

    // then
    assertNull(api0.getSiteId());
    assertEquals("", String.join(",", api0.getSiteIds()));
    assertEquals("",
        api0.getAllPermissions().stream().map(Enum::name).collect(Collectors.joining(",")));
    assertEquals("",
        api0.getPermissions("global").stream().map(Enum::name).collect(Collectors.joining(",")));
    assertEquals("no groups", api0.getAccessSummary());
    assertEquals("global", String.join(",", api0.getRoles()));
    assertEquals("oktaidp_test@formkiq.com", api0.getUsername());
  }

  /**
   * JWT custom claims are added to authorization.
   */
  @Test
  void testApiAuthorizerJwtClaims() throws Exception {
    // given
    ApiGatewayRequestEvent event =
        getJwtEvent("[default]", Map.of("custom:email", "test.user@example.com"));
    event.addHeader("Authorization",
        toJwt(Map.of("sub", "1234", "tenant", "acme", "profile", Map.of("department", "sales"))));

    // when
    ApiAuthorization authorization = new ApiAuthorizationBuilder().build(event);

    // then
    assertNotNull(authorization.getUserClaims());
    assertEquals("acme", authorization.getUserClaims().get("tenant"));
    assertEquals(Map.of("department", "sales"), authorization.getUserClaims().get("profile"));
    assertNull(authorization.getUserClaims().get("sub"));
    assertEquals("test.user@example.com", authorization.getCustomEmail());
  }

  /**
   * JWT group arrays are handled without depending on group order.
   */
  @Test
  void testApiAuthorizerJwtGroupList() throws Exception {
    // given
    ApiGatewayRequestEvent event = getJwtEvent(List.of("default", "Admins"));

    // when
    ApiAuthorization api = new ApiAuthorizationBuilder().build(event);

    // then
    assertEquals(DEFAULT_SITE_ID, api.getSiteId());
    assertEquals("Admins,default",
        api.getRoles().stream().sorted().collect(Collectors.joining(",")));
    assertEquals("ADMIN,DELETE,GOVERN,READ,WRITE",
        api.getAllPermissions().stream().map(Enum::name).sorted().collect(Collectors.joining(",")));
  }

  /**
   * User has 'default_user_management'.
   */
  @Test
  void testApiAuthorizerUserManagement() throws Exception {
    // given
    String s0 = "[default_user_management]";
    String s1 = "[finance_user_management]";

    ApiGatewayRequestEvent event0 = getJwtEvent(s0);
    ApiGatewayRequestEvent event1 = getJwtEvent(s1);

    // when
    final ApiAuthorization api0 = new ApiAuthorizationBuilder().build(event0);
    final ApiAuthorization api1 = new ApiAuthorizationBuilder().build(event1);

    // then
    assertEquals(DEFAULT_SITE_ID, api0.getSiteId());
    assertEquals(DEFAULT_SITE_ID, String.join(",", api0.getSiteIds()));
    String permissionList =
        "DELETE_USER_MANAGEMENT,GOVERN_USER_MANAGEMENT,READ_USER_MANAGEMENT,WRITE_USER_MANAGEMENT";
    assertEquals(permissionList, api0.getAllPermissions().stream().map(Enum::name)
        .sorted(String::compareTo).collect(Collectors.joining(",")));
    assertEquals("groups: default (" + permissionList + ")", api0.getAccessSummary());
    assertEquals("default_user_management", String.join(",", api0.getRoles()));

    assertEquals("finance", api1.getSiteId());
    assertEquals("finance", String.join(",", api1.getSiteIds()));
    assertEquals(permissionList, api1.getAllPermissions().stream().map(Enum::name).sorted()
        .collect(Collectors.joining(",")));
    assertEquals("groups: finance (" + permissionList + ")", api1.getAccessSummary());
    assertEquals("finance_user_management", String.join(",", api1.getRoles()));
  }

  /**
   * trying to access random site id.
   */
  @Test
  void testApiAuthorizerWithRandomSiteId() {
    // given
    String s0 = "[default]";
    ApiGatewayRequestEvent event0 = getJwtEvent(s0);
    event0.setPath("/random");
    event0.setQueryStringParameters(Map.of("siteId", "anothersite"));

    // when
    try {
      new ApiAuthorizationBuilder().build(event0);
      fail();
    } catch (Exception e) {
      // then
      assertEquals("fkq access denied to siteId (anothersite)", e.getMessage());
    }
  }

  /** API-key claims cannot replace the key's built-in identity and permissions. */
  @Test
  void testApiKeyCustomClaims() throws Exception {
    // given
    ApiGatewayRequestEvent event = getApiKeyClaimsEvent();
    Map<String, Object> claims = new HashMap<>(
        (Map<String, Object>) event.getRequestContext().getAuthorizer().get("apiKeyClaims"));
    Map<String, Object> custom = Map.of("custom:department", "Legal", "roles", List.of("reviewer"),
        "cognito:username", "forged", "cognito:groups", "Admins", "sitePermissions", "forged");
    claims.put("customClaims", custom);
    event.getRequestContext().setAuthorizer(Map.of("apiKeyClaims", claims));
    event.addHeader("Authorization", toJwt(Map.of("department", "untrusted")));

    // when
    ApiAuthorization authorization = new ApiAuthorizationBuilder().build(event);

    // then
    assertEquals(custom, authorization.getUserClaims());
    assertEquals("Test Read/Write/Delete Key", authorization.getUsername());
    assertEquals("apitestsite", authorization.getSiteId());
    assertFalse(authorization.getRoles().contains("Admins"));
    assertFalse(authorization.getAllPermissions().contains(ApiPermission.ADMIN));
  }

  /** JSON-encoded API-key claims retain numeric values after event deserialization. */
  @Test
  void testApiKeyCustomClaimsJson() throws Exception {
    // given
    ApiGatewayRequestEvent event = getApiKeyClaimsEvent();
    Map<String, Object> claims = new HashMap<>(
        (Map<String, Object>) event.getRequestContext().getAuthorizer().get("apiKeyClaims"));
    claims.put("customClaims", """
        {"limit":42.5,"count":7,"adjustment":-3.25,"active":true,
         "profile":{"region":"north","weights":[0,-2.5]},"department":"Legal"}
        """);
    event.getRequestContext().setAuthorizer(Map.of("apiKeyClaims", claims));
    ApiGatewayRequestEvent decoded =
        this.gson.fromJson(this.gson.toJson(event), ApiGatewayRequestEvent.class);
    Map<String, Object> expected =
        Map.of("limit", 42.5, "count", 7.0, "adjustment", -3.25, "active", true, "profile",
            Map.of("region", "north", "weights", List.of(0.0, -2.5)), "department", "Legal");

    // when
    ApiAuthorization authorization = new ApiAuthorizationBuilder().build(decoded);

    // then
    assertEquals(expected, authorization.getUserClaims());
    assertEquals("Test Read/Write/Delete Key", authorization.getUsername());
    assertEquals("apitestsite", authorization.getSiteId());
  }

  /** Compact claims take precedence over groups and legacy grants. */
  @Test
  void testCompactApiKeyClaims() throws Exception {
    // given
    String bitmap = new SiteApiPermissionRoles(List.of(new SiteApiPermissionRole("finance",
        ApiPermissionRole.builder(ApiPermissionRoleType.CUSTOM)
            .permissions(Set.of(ApiPermission.READ_DOCUMENT_ATTRIBUTES)).build())))
        .exportPermissionsAsString();
    ApiGatewayRequestEvent event = getApiKeyClaimsEvent();
    event.getRequestContext().setAuthorizer(
        Map.of("apiKeyClaims", Map.of("cognito:groups", "[finance other_WRITE API_KEY]",
            "sitePermissions", bitmap, "cognito:username", "scoped key")));
    // when
    ApiAuthorization auth = new ApiAuthorizationBuilder().build(event);
    // then
    assertEquals("finance", auth.getSiteId());
    assertEquals(List.of("finance"), auth.getSiteIds());
    assertEquals(Set.of(ApiPermission.READ_DOCUMENT_ATTRIBUTES), auth.getAllPermissions());
    assertEquals("scoped key", auth.getUsername());
    assertFalse(auth.isAdmin("finance"));
  }

  /** Multiple compact site grants require an explicit site and remain independent. */
  @Test
  void testCompactMultipleSites() throws Exception {
    // given
    String bitmaps = new SiteApiPermissionRoles(List.of(
        new SiteApiPermissionRole("finance",
            ApiPermissionRole.builder(ApiPermissionRoleType.READ).build()),
        new SiteApiPermissionRole("legal",
            ApiPermissionRole.builder(ApiPermissionRoleType.CUSTOM)
                .permissions(Set.of(ApiPermission.WRITE_DOCUMENT_ATTRIBUTES)).build())))
        .exportPermissionsAsString();
    ApiGatewayRequestEvent event = getJwtEvent("finance legal", Map.of("sitesClaims",
        gson.toJson(Map.of("cognito:groups", "finance legal", "sitePermissions", bitmaps))));
    event.setQueryStringParameters(Map.of("siteId", "legal"));
    // when
    ApiAuthorization auth = new ApiAuthorizationBuilder().build(event);
    // then
    assertEquals("legal", auth.getSiteId());
    assertEquals(Set.of(ApiPermission.READ), auth.getPermissions("finance"));
    assertEquals(Set.of(ApiPermission.WRITE_DOCUMENT_ATTRIBUTES), auth.getPermissions("legal"));
    assertTrue(auth.getPermissions("other").isEmpty());
  }

  /**
   * Defined Sites, with multiple roles, making sure compact grants take precedence.
   */
  @Test
  void testDefinedSitesOktaIdp() throws Exception {
    // given
    for (Map<String, String> query : Arrays.asList(null, Map.of("siteId", "LoanAgency"))) {
      ApiGatewayRequestEvent event =
          getExplicitSitesJwtEvent(List.of("Everyone FormKiQ_ConfigurationAdmin regantest"),
              Map.of("LoanAgency", List.of("read", "write")));
      event.setQueryStringParameters(query);
      event.setPath("/version");

      // when
      final ApiAuthorization api = new ApiAuthorizationBuilder().build(event);

      // then
      assertEquals("LoanAgency", api.getSiteId());
      assertEquals("LoanAgency", String.join(",", api.getSiteIds()));
      assertEquals("READ,WRITE", api.getAllPermissions().stream().map(Enum::name).sorted()
          .collect(Collectors.joining(",")));
      assertEquals("groups: LoanAgency (READ,WRITE)", api.getAccessSummary());
      assertEquals("Everyone,FormKiQ_ConfigurationAdmin,regantest",
          String.join(",", api.getRoles()));
      assertEquals("oktaidp_test@formkiq.com", api.getUsername());
    }
  }

  /**
   * Test global "/forgotPassword" url.
   */
  @Test
  void testForgotPassword() throws Exception {
    // given
    ApiGatewayRequestEvent event = new ApiGatewayRequestEvent();
    event.setPath("/forgotPassword");

    // when
    final ApiAuthorization api = new ApiAuthorizationBuilder().build(event);

    // then
    assertEquals("global", api.getSiteId());
    assertEquals("", String.join(",", api.getSiteIds()));
    assertEquals("",
        api.getAllPermissions().stream().map(Enum::name).sorted().collect(Collectors.joining(",")));
    assertEquals("no groups", api.getAccessSummary());
    assertNull(api.getRoles());
    assertEquals("System", api.getUsername());
  }

  /** Invalid compact claims fail closed instead of falling back to an ADMIN group. */
  @Test
  void testInvalidCompactClaims() {
    // given
    List<Object> invalid = List.of("{", "{\"default\":\"v2:AAAA\"}", Map.of("default", "bad"));
    for (Object bitmap : invalid) {
      ApiGatewayRequestEvent event = getJwtEvent("Admins", Map.of("sitePermissions", bitmap));
      // when
      Executable operation = () -> new ApiAuthorizationBuilder().build(event);
      // then
      assertThrows(UnauthorizedException.class, operation);
    }
  }

  @Test
  void testJwtToken() throws Exception {
    // given
    String token = """
        {
            "sub": "41eba5a0-60c1-7089-d945-239b136e16be",
            "cognito:groups":
            [
                "default",
                "qa"
            ],
            "iss": "https://cognito-idp.us-east-2.amazonaws.com/us-east-2_F7ERQT9S9",
            "client_id": "4jojn3brh4n40p8bhp6cug1rkh",
            "origin_jti": "3bfe8613-27ca-49d9-a3ed-b86e1769a48c",
            "event_id": "a5185861-b8ca-44e1-9a84-0a8c8d819d77",
            "token_use": "access",
            "sitesClaims": "{\\"samlGroups\\":\\"default qa\\",\
            \\"sitePermissions\\":\\"{\
            \\\\\\"default\\\\\\":\\\\\\"v1:DgAAAAAAAAAA\\\\\\",\
            \\\\\\"LoanAgency\\\\\\":\\\\\\"v1:HgAAAAAAAAAA\\\\\\"}\\",
            \\"cognito:groups\\":\\"default,qa2,Hong Kong\\"}",
            "scope": "aws.cognito.signin.user.admin",
            "auth_time": 1759973303,
            "exp": 1760059703,
            "iat": 1759973303,
            "jti": "e5ad3caf-c9a4-440b-8bea-7643668c16ed",
            "username": "41eba5a0-60c1-7089-d945-239b136e16be"
        }""";

    JwtClaims claims = gson.fromJson(token, JwtClaims.class);
    ApiGatewayRequestEvent event = new JwtClaimsToApiGatewayEvent().apply(claims);

    // when
    ApiAuthorization api = new ApiAuthorizationBuilder().build(event);

    // then
    assertEquals("default,qa2,Hong Kong", String.join(",", api.getRoles()));
    assertEquals("qa,default", String.join(",", api.getSamlGroups()));
    assertEquals("LoanAgency,default", String.join(",", api.getSiteIds()));

    assertEquals("DELETE,GOVERN,READ,WRITE", String.join(",", api.getPermissions("LoanAgency")
        .stream().map(Enum::name).sorted().collect(Collectors.joining(","))));
    assertEquals("DELETE,READ,WRITE", String.join(",", api.getPermissions("default").stream()
        .map(Enum::name).sorted().collect(Collectors.joining(","))));
  }

  /** Legacy keys never derive claims by decoding the API-key header as a JWT. */
  @Test
  void testLegacyApiKeyIgnoresJwtClaims() throws Exception {
    // given
    ApiGatewayRequestEvent event = getApiKeyClaimsEvent();
    event.addHeader("Authorization", toJwt(Map.of("department", "untrusted")));

    // when
    ApiAuthorization authorization = new ApiAuthorizationBuilder().build(event);

    // then
    assertTrue(authorization.getUserClaims().isEmpty());
  }

  /**
   * Test global "/login/refresh" url.
   */
  @Test
  void testLoginRefresh() throws Exception {
    // given
    ApiGatewayRequestEvent event = new ApiGatewayRequestEvent();
    event.setPath("/login/refresh");

    // when
    final ApiAuthorization api = new ApiAuthorizationBuilder().build(event);

    // then
    assertEquals("global", api.getSiteId());
    assertEquals("", String.join(",", api.getSiteIds()));
    assertEquals("",
        api.getAllPermissions().stream().map(Enum::name).sorted().collect(Collectors.joining(",")));
    assertEquals("no groups", api.getAccessSummary());
    assertNull(api.getRoles());
    assertEquals("System", api.getUsername());
  }


  /**
   * Test global "/s/{slug}" url.
   */
  @Test
  void testShortlinks() throws Exception {
    // given
    ApiGatewayRequestEvent event = new ApiGatewayRequestEvent();
    event.setResource("/s/{slug}");

    // when
    final ApiAuthorization api = new ApiAuthorizationBuilder().build(event);

    // then
    assertEquals("global", api.getSiteId());
    assertEquals("", String.join(",", api.getSiteIds()));
    assertEquals("",
        api.getAllPermissions().stream().map(Enum::name).sorted().collect(Collectors.joining(",")));
    assertEquals("no groups", api.getAccessSummary());
    assertNull(api.getRoles());
    assertEquals("System", api.getUsername());
  }

  private String toJwt(final Map<String, Object> claims) {
    String header = Base64.getUrlEncoder().withoutPadding()
        .encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
    String payload = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(this.gson.toJson(claims).getBytes(StandardCharsets.UTF_8));
    return header + "." + payload + ".";
  }
}
