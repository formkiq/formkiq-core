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
package com.formkiq.plugins.useractivity;

import com.formkiq.aws.dynamodb.useractivities.UserActivityStatus;
import com.formkiq.aws.dynamodb.useractivities.UserActivityType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Date;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Tests snapshot emission defaults without an independently supplied document target. */
class UserActivitySnapshotPolicyTest {
  @Test
  void testBuilderDefaultsAndExplicitNullNormalizeToDefault() {
    // given
    final var builder = UserActivity.builder().resource("documents").type(UserActivityType.UPDATE)
        .status(UserActivityStatus.COMPLETE).insertedDate(Instant.EPOCH)
        .resourceIds(Map.of("documentId", "document")).changes(Map.of());

    // when
    final var unset = builder.build("site");
    final var explicitNull = builder.snapshotPolicy(null).build("site");
    final var explicitDefault =
        builder.snapshotPolicy(UserActivitySnapshotPolicy.DEFAULT).build("site");

    // then
    assertEquals(UserActivitySnapshotPolicy.DEFAULT, unset.snapshotPolicy());
    assertEquals(UserActivitySnapshotPolicy.DEFAULT, explicitNull.snapshotPolicy());
    assertEquals(UserActivitySnapshotPolicy.DEFAULT, explicitDefault.snapshotPolicy());
  }

  @Test
  void testCanonicalDefaultAndSkipPreserveResourceIdentity() {
    // given
    final Map<String, Object> ids = Map.of("documentId", "document", "artifactId", "artifact");

    // when
    final var canonical = new UserActivity("site", "documents", UserActivityType.UPDATE, "actor",
        null, null, Date.from(Instant.EPOCH), null, UserActivityStatus.COMPLETE, null, "HTTP", ids,
        null, Map.of(), null);
    final var skipped = UserActivity.builder().resource("documents").type(UserActivityType.UPDATE)
        .status(UserActivityStatus.COMPLETE).insertedDate(Instant.EPOCH).resourceIds(ids)
        .changes(Map.of()).snapshotPolicy(UserActivitySnapshotPolicy.SKIP).build("site");

    // then
    assertEquals(UserActivitySnapshotPolicy.DEFAULT, canonical.snapshotPolicy());
    assertEquals(UserActivitySnapshotPolicy.SKIP, skipped.snapshotPolicy());
    assertEquals(ids, skipped.resourceIds());
  }

  @Test
  void testPreparedPayloadDefaultAndSkip() {
    // given
    final Map<String, Object> ids = Map.of("documentId", "document");

    // when
    final var defaults = new UserActivityPayload(ids, null, "Safe failure", null);
    final var skipped =
        new UserActivityPayload(ids, null, "Safe failure", UserActivitySnapshotPolicy.SKIP);

    // then
    assertEquals(UserActivitySnapshotPolicy.DEFAULT, defaults.snapshotPolicy());
    assertEquals(UserActivitySnapshotPolicy.SKIP, skipped.snapshotPolicy());
    assertEquals(ids, skipped.resourceIds());
  }
}
