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
package com.formkiq.stacks.api.handler;

import com.formkiq.aws.dynamodb.ID;
import com.formkiq.client.api.SystemManagementApi;
import com.formkiq.client.invoker.ApiException;
import com.formkiq.client.model.GetVersionResponse;
import com.formkiq.testutils.api.SetBearer;
import com.formkiq.testutils.api.SetBearerSitePermissions;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static com.formkiq.aws.dynamodb.SiteIdKeyGenerator.DEFAULT_SITE_ID;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Unit Tests for request /version. */
public class VersionRequestTest extends AbstractApiClientRequestTest {

  /**
   * GET /version.
   *
   */
  @Test
  public void testGetVersion() throws ApiException {
    // given
    for (String siteId : Arrays.asList(DEFAULT_SITE_ID, ID.uuid())) {

      new SetBearer().apply(client, siteId);
      SystemManagementApi api = new SystemManagementApi(client);

      // when
      GetVersionResponse version = api.getVersion();

      // then
      assertNotNull(version.getVersion());
    }
  }

  /**
   * GET /version With compact site permissions.
   *
   */
  @Test
  public void testGetVersionWithPermissionMap() throws ApiException {
    // given
    new SetBearerSitePermissions().apply(client, List.of("default", "qa"),
        Map.of("default", List.of("write", "read", "delete"), "LoanAgency",
            List.of("write", "read", "delete", "govern")),
        Map.of());
    SystemManagementApi api = new SystemManagementApi(client);

    // when
    GetVersionResponse version = api.getVersion();

    // then
    assertNotNull(version.getVersion());
  }

  /**
   * GET /version With compact site permissions with single group.
   *
   */
  @Test
  public void testGetVersionWithSingleGroupPermissionMap() throws ApiException {
    // given
    new SetBearerSitePermissions().apply(client, List.of("SRSGroup"),
        Map.of("mergesacquisitions", List.of("write", "read", "delete"), "LoanAgency",
            List.of("write", "read", "delete", "govern")),
        Map.of());
    SystemManagementApi api = new SystemManagementApi(client);

    // when
    GetVersionResponse version = api.getVersion();

    // then
    assertNotNull(version.getVersion());
  }
}
