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
package com.formkiq.stacks.lambda.s3;

import com.formkiq.module.lambdaservices.logger.LogLevel;
import com.formkiq.module.lambdaservices.logger.LoggerRecorder;
import com.google.gson.Gson;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.lang.reflect.Field;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Actual SQS/S3 event routing without S3, database, or compression services. */
class StagingS3BulkImportTest {
  private static Stream<Arguments> bulkObjects() {
    return Stream.of("output/AWSDynamoDB/BulkOperation/account:operation/manifest-files.json",
        "output/errors/output-000001.json.gz", "input/part-000001.jsonl.gz",
        "metadata/upload.manifest").flatMap(suffix -> {
          String key = "bulk-imports/import-id/upload-id/" + suffix;
          return Stream.of(Arguments.of(key, key),
              Arguments.of(URLEncoder.encode(key, StandardCharsets.UTF_8), key));
        });
  }

  /** Save the shared handler logger for other tests. */
  private Object previousLogger;
  /** Logger injection is scoped to this test and restored afterwards. */
  private Field loggerField;

  /** Fail the test if the handler attempts document processing and logs its failure. */
  private final LoggerRecorder logger = new LoggerRecorder() {
    @Override
    public void log(final LogLevel level, final Throwable error) {
      throw new AssertionError("Bulk staging object was processed as a document", error);
    }
  };

  @AfterEach
  void afterEach() throws Exception {
    loggerField.set(null, previousLogger);
  }

  @BeforeEach
  void beforeEach() throws Exception {
    loggerField = StagingS3Create.class.getDeclaredField("logger");
    loggerField.setAccessible(true);
    previousLogger = loggerField.get(null);
    loggerField.set(null, logger);
  }

  @ParameterizedTest
  @MethodSource("bulkObjects")
  void skipsBulkInputsAndAwsGeneratedCompletionManifests(final String encoded, final String key) {
    // given
    Map<String, Object> event = Map.of("eventName", "ObjectCreated:Put", "s3",
        Map.of("bucket", Map.of("name", "staging"), "object", Map.of("key", encoded)));
    String body = new Gson().toJson(Map.of("Records", List.of(event)));
    Map<String, Object> request = Map.of("Records", List.of(Map.of("body", body)));

    // when
    Void result = new StagingS3Create().handleRequest(request, null);

    // then
    assertNull(result);
    assertTrue(logger.containsString("Skipping bulk import staging object " + key));
  }
}
