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
import com.formkiq.aws.dynamodb.useractivities.AttributeValuesToChangeRecordFunction;
import com.formkiq.aws.dynamodb.useractivities.ChangeRecord;
import com.formkiq.aws.dynamodb.useractivities.UserActivityType;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

import java.util.Collection;
import java.util.HashMap;
import java.util.Objects;
import java.util.Map;
import java.util.ArrayList;

/**
 * Thread-local container for holding user activity metadata as a DynamoDB map of AttributeValues.
 *
 * This class allows decoupling of service logic from where the user activity metadata is set,
 * enabling cross-cutting concerns like logging or auditing to access context safely.
 */
public class UserActivityContext {

  /** Thread Local Variable. */
  private static final ThreadLocal<Collection<UserActivityContextData>> CONTEXT =
      ThreadLocal.withInitial(ArrayList::new);

  /**
   * Clear the user activity context for the current thread. Call this at the end of request
   * processing to prevent leaks.
   */
  public static void clear() {
    CONTEXT.remove();
  }

  /**
   * Get the user activity context for the current thread.
   *
   * @return UserActivityContextData, or null if not set
   */
  public static Collection<UserActivityContextData> get() {
    return CONTEXT.get();
  }

  /**
   * Set the user activity context for the current thread.
   *
   * @param resourceType {@link ActivityResourceType}
   * @param type {@link UserActivityType}
   * @param data the DynamoDB attribute map
   * @param properties Extra property information
   */
  public static void set(final ActivityResourceType resourceType, final UserActivityType type,
      final Map<String, ChangeRecord> data, final Map<String, Object> properties) {

    if (!UserActivityType.UPDATE.equals(type)) {
      CONTEXT.get().add(new UserActivityContextData(resourceType, type, data, properties));
    } else {
      data.remove("insertedDate");
      data.remove("lastModifiedDate");
      if (!data.isEmpty()) {
        CONTEXT.get().add(new UserActivityContextData(resourceType, type, data, properties));
      }
    }
  }

  /**
   * Set the create user activity context for the current thread.
   *
   * @param resourceType {@link ActivityResourceType}
   * @param attributes the DynamoDB attribute map
   */
  public static void setCreate(final ActivityResourceType resourceType,
      final Map<String, AttributeValue> attributes) {
    setCreate(resourceType, attributes, Map.of());
  }

  /**
   * Set the create user activity context for the current thread.
   *
   * @param resourceType {@link ActivityResourceType}
   * @param attributes the DynamoDB attribute map
   * @param properties {@link Map}
   */
  public static void setCreate(final ActivityResourceType resourceType,
      final Map<String, AttributeValue> attributes, final Map<String, Object> properties) {

    setCreate(resourceType, attributes, properties, null);
  }

  /**
   * Appends a creation using the shared attribute conversion and optional prepared payload.
   *
   * @param resourceType activity resource
   * @param attributes safe creation metadata, not an unfiltered database record
   * @param properties properties for the existing request-derived mode
   * @param payload complete prepared payload, or null for existing request-derived behavior
   */
  public static void setCreate(final ActivityResourceType resourceType,
      final Map<String, AttributeValue> attributes, final Map<String, Object> properties,
      final UserActivityPayload payload) {
    Map<String, ChangeRecord> changes = new AttributeValuesToChangeRecordFunction(
        Map.of("documentId", resourceType.getDocumentIdParam())).apply(null, attributes);
    if (payload == null) {
      set(resourceType, UserActivityType.CREATE, changes, properties);
    } else {
      setPrepared(resourceType, UserActivityType.CREATE, changes, payload);
    }
  }

  /**
   * Set the delete user activity context for the current thread.
   *
   * @param resourceType {@link ActivityResourceType}
   * @param attributes the DynamoDB attribute map
   */
  public static void setDelete(final ActivityResourceType resourceType,
      final Map<String, AttributeValue> attributes) {
    setDelete(resourceType, attributes, Map.of());
  }


  /**
   * Set the delete user activity context for the current thread.
   *
   * @param resourceType {@link ActivityResourceType}
   * @param attributes the DynamoDB attribute map
   * @param properties {@link Map}
   */
  public static void setDelete(final ActivityResourceType resourceType,
      final Map<String, AttributeValue> attributes, final Map<String, Object> properties) {

    Map<String, ChangeRecord> changes = new AttributeValuesToChangeRecordFunction(
        Map.of("documentId", resourceType.getDocumentIdParam())).apply(attributes, null);
    set(resourceType, UserActivityType.DELETE, changes, properties);
  }

  /**
   * Appends a complete prepared activity without capturing request or response payloads.
   * 
   * @param resourceType resource type
   * @param type activity type
   * @param data producer-owned safe changes
   * @param payload complete safe payload and persistence effects
   */
  public static void setPrepared(final ActivityResourceType resourceType,
      final UserActivityType type, final Map<String, ChangeRecord> data,
      final UserActivityPayload payload) {
    Objects.requireNonNull(payload, "payload");
    Map<String, ChangeRecord> changes = new HashMap<>(data);
    if (UserActivityType.UPDATE.equals(type)) {
      changes.remove("insertedDate");
      changes.remove("lastModifiedDate");
    }
    if (!UserActivityType.UPDATE.equals(type) || !changes.isEmpty()) {
      CONTEXT.get().add(new UserActivityContextData(resourceType, type, Map.copyOf(changes),
          payload.resourceIds(), payload));
    }
  }

  /**
   * Set the update user activity context for the current thread.
   *
   * @param resourceType {@link ActivityResourceType}
   * @param oldAttributes the old DynamoDB attribute map
   * @param newAttributes the new DynamoDB attribute map
   */
  public static void setUpdate(final ActivityResourceType resourceType,
      final Map<String, AttributeValue> oldAttributes,
      final Map<String, AttributeValue> newAttributes) {
    setUpdate(resourceType, oldAttributes, newAttributes, Map.of());
  }

  /**
   * Set the update user activity context for the current thread.
   *
   * @param resourceType {@link ActivityResourceType}
   * @param oldAttributes the old DynamoDB attribute map
   * @param newAttributes the new DynamoDB attribute map
   * @param properties {@link Map}
   */
  public static void setUpdate(final ActivityResourceType resourceType,
      final Map<String, AttributeValue> oldAttributes,
      final Map<String, AttributeValue> newAttributes, final Map<String, Object> properties) {
    Map<String, ChangeRecord> changes = new AttributeValuesToChangeRecordFunction(
        Map.of("documentId", resourceType.getDocumentIdParam()))
        .apply(oldAttributes, newAttributes);
    set(resourceType, UserActivityType.UPDATE, changes, properties);
  }

  private UserActivityContext() {
    // Prevent instantiation
  }
}
