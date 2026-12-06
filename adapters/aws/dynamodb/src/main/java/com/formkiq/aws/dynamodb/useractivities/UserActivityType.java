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
package com.formkiq.aws.dynamodb.useractivities;

import com.formkiq.graalvm.annotations.Reflectable;

/**
 * Activity Type.
 */
@Reflectable
public enum UserActivityType {
  /** View Activity. */
  VIEW,
  /** Download Activity. */
  DOWNLOAD,
  /** Create Activity. */
  CREATE,
  /** Update Activity. */
  UPDATE,
  /** Delete Activity. */
  DELETE,
  /** Soft Delete Activity. */
  SOFT_DELETE,
  /** Restore Activity. */
  RESTORE,
  /** New Version. */
  NEW_VERSION,
  /** Update Version. */
  UPDATE_VERSION,
  /** SSO Token Grant. */
  SSO_TOKEN_GRANT
}

