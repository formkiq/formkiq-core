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
package com.formkiq.stacks.api.handler.documents;

import static com.formkiq.aws.dynamodb.SiteIdKeyGenerator.createS3Key;
import static com.formkiq.aws.dynamodb.objects.Objects.throwIfNull;
import static com.formkiq.aws.services.lambda.ApiResponseStatus.SC_NOT_FOUND;
import static com.formkiq.aws.services.lambda.ApiResponseStatus.SC_OK;
import static software.amazon.awssdk.utils.StringUtils.isEmpty;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.formkiq.aws.dynamodb.base64.StringToBase64Encoder;
import com.formkiq.aws.dynamodb.documents.DocumentArtifact;
import com.formkiq.aws.dynamodb.documents.DocumentCacheKey;
import com.formkiq.aws.dynamodb.documents.DocumentRecord;
import com.formkiq.aws.dynamodb.objects.MimeType;
import com.formkiq.aws.dynamodb.objects.Strings;
import com.formkiq.aws.s3.PresignGetUrlConfig;
import com.formkiq.aws.s3.S3PresignerService;
import com.formkiq.aws.dynamodb.ApiAuthorization;
import com.formkiq.aws.dynamodb.ApiAuthorizationRecord;
import com.formkiq.aws.dynamodb.DynamoDbKey;
import com.formkiq.aws.dynamodb.DynamoDbService;
import com.formkiq.aws.dynamodb.ID;
import com.formkiq.aws.dynamodb.ApiPermission;
import com.formkiq.aws.s3.S3Service;
import com.formkiq.aws.services.lambda.ApiGatewayRequestEvent;
import com.formkiq.aws.services.lambda.ApiGatewayRequestEventUtil;
import com.formkiq.aws.services.lambda.ApiGatewayRequestHandler;
import com.formkiq.aws.services.lambda.ApiRequestHandlerResponse;
import com.formkiq.aws.services.lambda.exceptions.BadException;
import com.formkiq.aws.services.lambda.exceptions.DocumentNotFoundException;
import com.formkiq.aws.services.lambda.exceptions.UnauthorizedException;
import com.formkiq.module.httpsigv4.SignUrl;
import com.formkiq.module.lambdaservices.AwsServiceCache;
import com.formkiq.plugins.useractivity.UserActivityPlugin;
import com.formkiq.stacks.dynamodb.DocumentService;
import com.formkiq.stacks.dynamodb.DocumentVersionService;
import com.formkiq.aws.dynamodb.documentattributes.DocumentAttributeValueType;
import com.formkiq.validation.ValidationBuilder;
import com.formkiq.validation.ValidationErrorImpl;
import com.formkiq.validation.ValidationException;
import software.amazon.awssdk.auth.credentials.AwsCredentials;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.utils.http.SdkHttpUtils;

/** {@link ApiGatewayRequestHandler} for "/documents/{documentId}/url". */
public class DocumentIdUrlRequestHandler
    implements ApiGatewayRequestHandler, ApiGatewayRequestEventUtil {

  /** A document URL and its FormKiQ-managed expiration, when available. */
  private record DocumentUrl(URL url, Instant expiresAt) {
  }

  /** S3 Prefix. */
  private static final String S3_PREFIX = "s3://";
  /** S3 Pattern. */
  private static final Pattern S3_PATTERN = Pattern.compile("s3://([^/]+)/(.*)");

  /** Short URL Format. */
  private static final String URL_FORMAT_SHORT = "short";

  /**
   * constructor.
   *
   */
  public DocumentIdUrlRequestHandler() {}

  private String findContentType(final DocumentRecord item) {
    String contentType = item.contentType();
    if (isEmpty(contentType)) {

      String path = !isEmpty(item.deepLinkPath()) ? item.deepLinkPath() : item.path();

      MimeType mimeType = MimeType.findByPath(path);
      contentType = mimeType.getContentType();
    }

    return contentType;
  }

  @Override
  public ApiRequestHandlerResponse get(final ApiGatewayRequestEvent event,
      final ApiAuthorization authorization, final AwsServiceCache awsservice) throws Exception {

    String documentId = event.getPathParameter("documentId");
    String artifactId = event.getQueryStringParameter("artifactId");
    DocumentArtifact document = new DocumentArtifact(documentId, artifactId);
    String siteId = authorization.getSiteId();
    String versionKey = getVersionKey(event);
    boolean shortFormat = isShortFormat(event);

    validateShortFormat(event, awsservice, shortFormat);

    Map<String, AttributeValue> versionAttributes =
        getVersionAttributes(awsservice, siteId, document, versionKey);
    final String versionId = getVersionId(awsservice, versionAttributes, versionKey);
    DocumentRecord item =
        getDocumentRecord(awsservice, siteId, document, versionKey, versionAttributes);

    if (isPromotedArtifactRequest(document, item, versionKey)) {
      document = new DocumentArtifact(documentId, item.promotedArtifactId());
      versionAttributes = getVersionAttributes(awsservice, siteId, document, versionKey);
      item = getDocumentRecord(awsservice, siteId, document, versionKey, versionAttributes);
    }

    boolean inline = "true".equals(getParameter(event, "inline"));
    boolean bypassWatermark = isBypassWatermark(event, authorization, siteId);
    authorization.addCacheObject(DocumentCacheKey.CACHE_DOCUMENT.name(), item);

    DocumentUrl documentUrl =
        getS3Url(authorization, awsservice, event, item, versionId, inline, bypassWatermark);
    URL url = documentUrl.url();

    if (url != null) {
      if (awsservice.containsExtension(UserActivityPlugin.class)) {
        UserActivityPlugin plugin = awsservice.getExtension(UserActivityPlugin.class);
        plugin.addDocumentViewActivity(siteId, document, versionKey, inline);
      }
    }

    var response = ApiRequestHandlerResponse.builder().status(url != null ? SC_OK : SC_NOT_FOUND)
        .body("url", url != null ? url.toString() : null).body("documentId", documentId)
        .body("artifactId", document.artifactId());
    if (documentUrl.expiresAt() != null) {
      response.body("expiresAt", documentUrl.expiresAt().toString());
    }
    return response.build();
  }

  private DocumentRecord getDocumentRecord(final AwsServiceCache awsservice, final String siteId,
      final DocumentArtifact document, final String versionKey,
      final Map<String, AttributeValue> versionAttributes) throws Exception {

    DocumentVersionService versionService = awsservice.getExtension(DocumentVersionService.class);
    DocumentService documentService = awsservice.getExtension(DocumentService.class);

    DocumentRecord item = versionService.getDocumentRecord(documentService, siteId, document,
        versionKey, versionAttributes);
    throwIfNull(item, new DocumentNotFoundException(document.documentId()));
    return item;
  }

  /**
   * Look at {@link ApiGatewayRequestEvent} for "duration".
   * 
   * @param event {@link ApiGatewayRequestEvent}
   * @return int
   */
  private int getDurationHours(final ApiGatewayRequestEvent event) {
    final int defaultDurationHours = 48;

    Map<String, String> map =
        event.getQueryStringParameters() != null ? event.getQueryStringParameters()
            : new HashMap<>();
    String durationHours = map.getOrDefault("duration", "" + defaultDurationHours);

    try {
      return Integer.parseInt(durationHours);
    } catch (NumberFormatException e) {
      return defaultDurationHours;
    }
  }

  private String getFilename(final DocumentRecord item) {

    MimeType mt = MimeType.fromContentType(item.contentType());

    String ext = mt.getExtension();
    String filename = item.documentId();
    if (!isEmpty(ext)) {
      filename += "." + ext;
    }

    if (item.path() != null) {
      filename = Strings.getFilename(item.path());
    }

    return filename;
  }

  @Override
  public String getRequestUrl() {
    return "/documents/{documentId}/url";
  }

  @Override
  public Optional<ApiPermission> getRequiredPermission(final String method) {
    return "get".equalsIgnoreCase(method) ? Optional.of(ApiPermission.READ_DOCUMENTS)
        : ApiGatewayRequestHandler.super.getRequiredPermission(method);
  }

  /**
   * Get S3 URL.
   *
   * @param authorization {@link ApiAuthorization}
   * @param awsservice {@link AwsServiceCache}
   * @param event {@link ApiGatewayRequestEvent}
   * @param item {@link DocumentRecord}
   * @param versionId {@link String}
   * @param inline boolean
   * @param bypassWatermark boolean
   * @return document URL and its expiration
   * @throws MalformedURLException MalformedURLException
   */
  private DocumentUrl getS3Url(final ApiAuthorization authorization,
      final AwsServiceCache awsservice, final ApiGatewayRequestEvent event,
      final DocumentRecord item, final String versionId, final boolean inline,
      final boolean bypassWatermark)
      throws MalformedURLException, UnauthorizedException, BadException {

    String siteId = authorization.getSiteId();
    String documentId = item.documentId();

    awsservice.getLogger().trace(
        "Finding S3 Url for document '" + item.documentId() + "' version = '" + versionId + "'");

    boolean accelerate = event.getQueryBooleanParameter("accelerate");
    DocumentUrl url;

    String deepLinkPath = item.deepLinkPath() != null ? item.deepLinkPath() : "";

    if (isDeepLink(deepLinkPath)) {
      if (accelerate) {
        throw new BadException("S3 transfer acceleration is not supported for external URLs");
      }
      url = new DocumentUrl(URI.create(item.deepLinkPath()).toURL(), null);
    } else {

      final String filename = getFilename(item);
      String s3Bucket = awsservice.environment("DOCUMENTS_S3_BUCKET");
      String s3Key = createS3Key(siteId, documentId, item.artifactId());
      final DocumentArtifact document = new DocumentArtifact(documentId, item.artifactId());

      Matcher matcher = S3_PATTERN.matcher(deepLinkPath);
      if (matcher.matches()) {
        s3Bucket = matcher.group(1);
        s3Key = matcher.group(2);
      }

      boolean hasWatermark = hasWatermark(awsservice, siteId, document, bypassWatermark);
      if (accelerate) {
        if (hasWatermark) {
          throw new BadException(
              "S3 transfer acceleration is not supported for watermarked downloads");
        }
      }

      PresignGetUrlConfig config = new PresignGetUrlConfig().accelerate(accelerate);
      config.contentType(findContentType(item));
      config.contentDispositionByPath(filename, inline);

      int hours = getDurationHours(event);
      Duration duration = Duration.ofHours(hours);
      DynamoDbKey authorizationKey =
          hasWatermark ? new DynamoDbKey("watermark#" + ID.ulid(), "apiAuthorization") : null;
      if (authorizationKey != null) {
        config.queryParameters(Map.of("authKey", authorizationKey.pk()));
      }
      url = getUrl(awsservice, item, versionId, s3Bucket, s3Key, duration, config);

      if (hasWatermark) {
        url = getWatermarkUrl(awsservice, authorization, url, authorizationKey);
      }
    }

    return url;
  }

  private DocumentUrl getUrl(final AwsServiceCache awsservice, final DocumentRecord item,
      final String versionId, final String s3Bucket, final String s3key, final Duration duration,
      final PresignGetUrlConfig config) throws UnauthorizedException {
    S3Service s3 = awsservice.getExtension(S3Service.class);

    try {
      if (!s3.exists(s3Bucket, s3key)) {
        throw new DocumentNotFoundException(item.documentId());
      }

      S3PresignerService s3Service = awsservice.getExtension(S3PresignerService.class);
      var signed =
          s3Service.presignGetUrlWithExpiration(s3Bucket, s3key, duration, versionId, config);
      return new DocumentUrl(signed.url(), signed.expiresAt());
    } catch (S3Exception e) {
      throw new UnauthorizedException(
          "Unable to access bucket: '" + s3Bucket + "' and key '" + s3key + "'");
    }
  }

  private Map<String, AttributeValue> getVersionAttributes(final AwsServiceCache awsservice,
      final String siteId, final DocumentArtifact document, final String versionKey) {
    DocumentVersionService versionService = awsservice.getExtension(DocumentVersionService.class);
    return versionService.get(siteId, document, versionKey);
  }

  private String getVersionId(final AwsServiceCache awsservice,
      final Map<String, AttributeValue> versionAttributes, final String versionKey)
      throws Exception {

    String versionId = null;
    if (versionKey != null) {

      DocumentVersionService versionService = awsservice.getExtension(DocumentVersionService.class);
      versionId = versionService.getVersionId(versionAttributes);

      throwIfNull(versionId, new BadException("invalid versionKey '" + versionKey + "'"));
    }

    return versionId;
  }

  private String getVersionKey(final ApiGatewayRequestEvent event) {
    String versionKey = getParameter(event, "versionKey");
    if (!isEmpty(versionKey) && !versionKey.startsWith("document#")) {
      versionKey = URLDecoder.decode(versionKey, StandardCharsets.UTF_8);
    }
    return versionKey;
  }

  private DocumentUrl getWatermarkUrl(final AwsServiceCache awsservice,
      final ApiAuthorization authorization, final DocumentUrl sourceUrl, final DynamoDbKey key)
      throws MalformedURLException {
    long expiration = sourceUrl.expiresAt().getEpochSecond();
    ApiAuthorizationRecord record =
        ApiAuthorizationRecord.fromApiAuthorization(authorization, key, expiration);
    DynamoDbService db = awsservice.getExtension(DynamoDbService.class);
    db.putItem(record.getAttributes());

    String source = new StringToBase64Encoder().apply(sourceUrl.url().toString());
    String url =
        awsservice.environment("WATERMARK_FUNCTION_URL") + "?url=" + SdkHttpUtils.urlEncode(source);
    AwsCredentials credentials = awsservice.getExtension(AwsCredentials.class);
    String signedUrl = new SignUrl("lambda", awsservice.region(), credentials).apply(url);
    return new DocumentUrl(URI.create(signedUrl).toURL(), sourceUrl.expiresAt());
  }

  private boolean hasWatermark(final AwsServiceCache awsservice, final String siteId,
      final DocumentArtifact document, final boolean bypassWatermark) {

    String watermarkUrl = awsservice.environment("WATERMARK_FUNCTION_URL");
    DocumentService documentService = awsservice.getExtension(DocumentService.class);

    return !bypassWatermark && !isEmpty(watermarkUrl)
        && !documentService.findDocumentAttributesByType(siteId, document,
            DocumentAttributeValueType.WATERMARK, null, 1).getResults().isEmpty();
  }

  private boolean isBypassWatermark(final ApiGatewayRequestEvent event,
      final ApiAuthorization authorization, final String siteId) throws ValidationException {

    boolean isBypassWatermark = "true".equals(getParameter(event, "bypassWatermark"));

    if (isBypassWatermark) {

      if (!authorization.isAdminOrGovern(siteId)) {
        throw new ValidationException(List
            .of(new ValidationErrorImpl().error("user requires 'admin' or 'govern' permission")));
      }
    }

    return isBypassWatermark;
  }

  private boolean isDeepLink(final String deepLinkPath) {
    return !isEmpty(deepLinkPath) && !deepLinkPath.startsWith(S3_PREFIX);
  }

  private boolean isPromotedArtifactRequest(final DocumentArtifact document,
      final DocumentRecord item, final String versionKey) {
    return versionKey == null && document.artifactId() == null
        && !isEmpty(item.promotedArtifactId());
  }

  private boolean isShortFormat(final ApiGatewayRequestEvent event) {
    return URL_FORMAT_SHORT.equals(getParameter(event, "format"));
  }

  private void validateShortFormat(final ApiGatewayRequestEvent event,
      final AwsServiceCache awsservice, final boolean shortFormat) throws ValidationException {

    ValidationBuilder vb = new ValidationBuilder();

    if (!shortFormat && event.getQueryStringParameter("maxUses") != null) {
      vb.addError("maxUses", "maxUses requires format=short");
    }

    if (shortFormat && !"true".equalsIgnoreCase(awsservice.environment("MODULE_shortlinks"))) {
      vb.addError("format", "format=short is not supported");
    }

    vb.check();
  }
}
