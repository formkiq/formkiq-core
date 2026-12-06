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

import com.formkiq.aws.dynamodb.useractivities.ActivityResourceType;
import com.formkiq.aws.dynamodb.useractivities.UserActivityType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/** Tests shared create conversion with both existing and prepared payload modes. */
class UserActivityCreateContextTest {
  @BeforeEach
  void clearContext() {
    UserActivityContext.clear();
  }

  @Test
  void testExistingThreeArgumentCreateRemainsRequestDerived() {
    // given
    final var attributes = Map.of("documentId", AttributeValue.fromS("document"), "path",
        AttributeValue.fromS("document.txt"));
    final Map<String, Object> properties = Map.of("documentId", "document");

    // when
    UserActivityContext.setCreate(ActivityResourceType.DOCUMENT, attributes, properties);
    final var context = UserActivityContext.get().iterator().next();

    // then
    assertEquals(UserActivityType.CREATE, context.activityType());
    assertEquals("document.txt", context.changeRecords().get("path").newValue());
    assertEquals(properties, context.properties());
    assertNull(context.payload());
  }

  @Test
  void testPreparedCreateUsesSharedConversionAndPreservesSafeOptions() {
    // given
    final var attributes =
        Map.of("documentId", AttributeValue.fromS("document"), "slug", AttributeValue.fromS("link"),
            "maxUses", AttributeValue.fromN("3"), "PK", AttributeValue.fromS("database-key"));
    final Map<String, Object> ids = Map.of("documentId", "document", "slug", "link");
    final var payload =
        new UserActivityPayload(ids, null, "Safe failure", UserActivitySnapshotPolicy.SKIP);

    // when
    UserActivityContext.setCreate(ActivityResourceType.DOCUMENT, attributes, ids, payload);
    final var context = UserActivityContext.get().iterator().next();

    // then
    assertEquals(UserActivityType.CREATE, context.activityType());
    assertEquals("link", context.changeRecords().get("slug").newValue());
    assertEquals(3.0, ((Number) context.changeRecords().get("maxUses").newValue()).doubleValue());
    assertFalse(context.changeRecords().containsKey("PK"));
    assertSame(payload, context.payload());
    assertEquals(UserActivitySnapshotPolicy.SKIP, context.payload().snapshotPolicy());
    assertEquals("Safe failure", context.payload().failureMessage());
    assertNull(context.payload().body());
  }
}
