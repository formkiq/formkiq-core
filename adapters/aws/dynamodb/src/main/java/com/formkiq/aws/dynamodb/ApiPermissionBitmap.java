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
package com.formkiq.aws.dynamodb;

import java.util.Arrays;
import java.util.Base64;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Versioned permission bitmap codec using permanent indices and a fixed range per version. */
final class ApiPermissionBitmap {

  /** Published versions have immutable index ranges. */
  private enum Version {
    /** Original permission catalog. */
    V1("v1:", 66),
    /** Adds the permissions to resolve and revoke document short links. */
    V2("v2:", 68),
    /** Adds analytics search without reinterpreting a reserved bit in older grants. */
    V3("v3:", 69);

    /** Wire-format prefix. */
    private final String prefix;
    /** Largest valid index. */
    private final int maxIndex;
    /** Fixed number of bytes. */
    private final int byteCount;

    Version(final String versionPrefix, final int versionMaxIndex) {
      this.prefix = versionPrefix;
      this.maxIndex = versionMaxIndex;
      this.byteCount = (versionMaxIndex + BITS_PER_BYTE) / BITS_PER_BYTE;
    }
  }

  /** Bits per encoded byte. */
  private static final int BITS_PER_BYTE = Byte.SIZE;

  /** Permissions keyed by their permanent bitmap indices. */
  private static final Map<Integer, ApiPermission> PERMISSIONS =
      Arrays.stream(ApiPermission.values()).collect(
          Collectors.toUnmodifiableMap(ApiPermission::getBitmapIndex, Function.identity()));

  /**
   * Decode a versioned bitmap, rejecting malformed encodings and undefined bits.
   *
   * @param encoded versioned Base64URL bitmap
   * @return exact granted permissions
   * @throws IllegalArgumentException if the version, encoding, length or bits are invalid
   * @throws NullPointerException if the encoded value is null
   */
  static Set<ApiPermission> decode(final String encoded) {
    Objects.requireNonNull(encoded, "encoded permissions must not be null");
    Version version = Arrays.stream(Version.values()).filter(v -> encoded.startsWith(v.prefix))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Unsupported permission bitmap version"));
    String payload = encoded.substring(version.prefix.length());
    byte[] bitmap = Base64.getUrlDecoder().decode(payload);
    if (bitmap.length != version.byteCount
        || !Base64.getUrlEncoder().withoutPadding().encodeToString(bitmap).equals(payload)) {
      throw new IllegalArgumentException("Invalid permission bitmap encoding or length");
    }
    EnumSet<ApiPermission> permissions = EnumSet.noneOf(ApiPermission.class);
    for (int index = 0; index < bitmap.length * BITS_PER_BYTE; index++) {
      if ((bitmap[index / BITS_PER_BYTE] & (1 << (index % BITS_PER_BYTE))) != 0) {
        ApiPermission permission = PERMISSIONS.get(index);
        if (index > version.maxIndex || permission == null) {
          throw new IllegalArgumentException("Undefined permission bitmap bit");
        }
        permissions.add(permission);
      }
    }
    return permissions;
  }

  /**
   * Encode the exact permission set using the oldest bitmap version that supports its grants.
   *
   * @param permissions granted permissions
   * @return versioned Base64URL bitmap without padding
   * @throws IllegalArgumentException if a permission is absent from the supported catalogs
   * @throws NullPointerException if the set or a grant is null
   */
  static String encode(final Set<ApiPermission> permissions) {
    Objects.requireNonNull(permissions, "permissions must not be null");
    int[] indices =
        permissions.stream()
            .mapToInt(permission -> Objects
                .requireNonNull(permission, "permission must not be null").getBitmapIndex())
            .toArray();
    int highestIndex = Arrays.stream(indices).max().orElse(0);
    Version version = Arrays.stream(Version.values()).filter(v -> highestIndex <= v.maxIndex)
        .findFirst().orElseThrow(() -> new IllegalArgumentException(
            "Permission is absent from the supported bitmap catalogs"));
    byte[] bitmap = new byte[version.byteCount];
    for (int index : indices) {
      if (index < 0 || index > version.maxIndex) {
        throw new IllegalArgumentException(
            "Permission is absent from the supported bitmap catalogs");
      }
      bitmap[index / BITS_PER_BYTE] |= (byte) (1 << (index % BITS_PER_BYTE));
    }
    return version.prefix + Base64.getUrlEncoder().withoutPadding().encodeToString(bitmap);
  }

  /** Utility class constructor. */
  private ApiPermissionBitmap() {}
}

