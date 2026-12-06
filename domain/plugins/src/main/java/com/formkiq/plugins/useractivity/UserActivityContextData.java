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
import com.formkiq.aws.dynamodb.useractivities.ChangeRecord;
import com.formkiq.aws.dynamodb.useractivities.UserActivityType;

import java.util.Map;

/**
 * Represents a user activity event, capturing the type of activity and the associated change
 * records.
 */
public record UserActivityContextData(ActivityResourceType resourceType,
    UserActivityType activityType, Map<String, ChangeRecord> changeRecords,
    Map<String, Object> properties, UserActivityPayload payload) {
  /**
   * Creates a context using the existing HTTP-derived payload behavior.
   *
   * @param contextResource resource type
   * @param contextType activity type
   * @param contextChanges changes
   * @param contextProperties resource properties
   */
  public UserActivityContextData(final ActivityResourceType contextResource,
      final UserActivityType contextType, final Map<String, ChangeRecord> contextChanges,
      final Map<String, Object> contextProperties) {
    this(contextResource, contextType, contextChanges, contextProperties, null);
  }
}
