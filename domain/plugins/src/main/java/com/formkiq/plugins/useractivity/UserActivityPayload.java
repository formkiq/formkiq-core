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

import java.util.Map;
import java.util.Objects;

/** Complete producer-owned payload that must never be enriched from raw HTTP data. */
public record UserActivityPayload(Map<String, Object> resourceIds, String body,
    String failureMessage, UserActivitySnapshotPolicy snapshotPolicy) {
  /** Copies resource identifiers and defaults an omitted snapshot policy. */
  public UserActivityPayload {
    resourceIds = Map.copyOf(resourceIds);
    Objects.requireNonNull(failureMessage, "failureMessage");
    snapshotPolicy = snapshotPolicy != null ? snapshotPolicy : UserActivitySnapshotPolicy.DEFAULT;
  }
}
