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
package com.formkiq.stacks.api.handler.sites;

import static com.formkiq.strings.Strings.isEmpty;
import static com.formkiq.strings.Strings.trim;

import com.formkiq.aws.dynamodb.ApiAuthorization;
import com.formkiq.aws.dynamodb.ApiPermission;
import com.formkiq.aws.services.lambda.ApiGatewayRequestEvent;
import com.formkiq.aws.services.lambda.ApiGatewayRequestEventUtil;
import com.formkiq.aws.services.lambda.ApiGatewayRequestHandler;
import com.formkiq.aws.services.lambda.ApiRequestHandlerResponse;
import com.formkiq.aws.services.lambda.JsonToObject;
import com.formkiq.aws.services.lambda.exceptions.UnauthorizedException;
import com.formkiq.module.events.notification.NotificationTestEvent;
import com.formkiq.module.events.notification.NotificationTestResult.Code;
import com.formkiq.module.events.notification.NotificationTestResult;
import com.formkiq.module.http.HttpHeaders;
import com.formkiq.module.httpsigv4.HttpServiceSigv4;
import com.formkiq.module.lambdaservices.AwsServiceCache;
import com.formkiq.stacks.dynamodb.config.ConfigService;
import com.formkiq.stacks.dynamodb.config.SiteConfiguration;
import com.formkiq.stacks.dynamodb.config.SiteConfigurationNotification;
import com.formkiq.urls.HttpStatus;
import com.formkiq.validation.ValidationBuilder;
import com.formkiq.validation.ValidationException;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import software.amazon.awssdk.auth.credentials.AwsCredentials;

/** Handler for {@code POST /sites/{siteId}/configuration/notification/test}. */
public class ConfigurationNotificationTestRequestHandler
    implements ApiGatewayRequestHandler, ApiGatewayRequestEventUtil {

  /** Basic email address format accepted by the test endpoint. */
  private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

  @Override
  public void beforePost(final ApiGatewayRequestEvent event, final ApiAuthorization authorization,
      final AwsServiceCache awsServices) throws Exception {
    checkPermissions(event, authorization);
  }

  private void checkPermissions(final ApiGatewayRequestEvent event,
      final ApiAuthorization authorization) throws UnauthorizedException {
    String siteId = getPathParameterSiteId(event);
    if (!authorization.getPermissions(siteId).contains(ApiPermission.ADMIN)) {
      throw new UnauthorizedException("user is unauthorized");
    }
  }

  private String getProvider(final SiteConfiguration configuration) {
    SiteConfigurationNotification notification = configuration.notification();
    if (notification != null && notification.provider() != null) {
      return notification.provider().name();
    }
    return !isEmpty(trim(configuration.notificationEmail())) ? "SES" : null;
  }

  @Override
  public String getRequestUrl() {
    return "/sites/{siteId}/configuration/notification/test";
  }

  private NotificationTestResult invoke(final AwsServiceCache services,
      final NotificationTestEvent test) {
    String url = services.environment("DOCUMENT_ACTIONS_PROCESSOR_URL");
    String mode = services.environment("OPERATIONAL_MODE");
    if (isEmpty(url) || (mode != null && !"ACTIVE".equalsIgnoreCase(mode))) {
      return new NotificationTestResult(Code.INVOCATION_FAILED);
    }

    Gson gson = services.getExtension(Gson.class);
    HttpHeaders headers = new HttpHeaders().add("X-Amz-Invocation-Type", "RequestResponse")
        .add("Content-Type", "application/json");
    HttpServiceSigv4 http = new HttpServiceSigv4(services.region(),
        services.getExtension(AwsCredentials.class), "lambda");
    try {
      var reply = http.post(url, Optional.of(headers), Optional.empty(),
          gson.toJson(Map.of("notificationTest", test)));
      return parseReply(reply, gson);
    } catch (IOException | JsonParseException e) {
      return new NotificationTestResult(
          e instanceof HttpTimeoutException ? Code.SEND_TIMEOUT : Code.WORKER_ERROR);
    }
  }

  private NotificationTestResult parseReply(final HttpResponse<String> reply, final Gson gson) {
    if (reply.statusCode() == HttpStatus.GATEWAY_TIMEOUT) {
      return new NotificationTestResult(Code.SEND_TIMEOUT);
    }
    if (reply.statusCode() != HttpStatus.OK) {
      return new NotificationTestResult(Code.INVOCATION_FAILED);
    }
    if (reply.headers().firstValue("X-Amz-Function-Error").isPresent()) {
      return new NotificationTestResult(Code.WORKER_ERROR);
    }
    NotificationTestResult result = gson.fromJson(reply.body(), NotificationTestResult.class);
    return result != null && result.code() != null ? result
        : new NotificationTestResult(Code.WORKER_ERROR);
  }

  @Override
  public ApiRequestHandlerResponse post(final ApiGatewayRequestEvent event,
      final ApiAuthorization authorization, final AwsServiceCache awsservice) throws Exception {
    String siteId = getPathParameterSiteId(event);
    AddNotificationTestRequest request =
        JsonToObject.fromJson(awsservice, event, AddNotificationTestRequest.class);

    ConfigService configService = awsservice.getExtension(ConfigService.class);
    SiteConfiguration configuration = configService.getFresh(siteId);
    String provider = getProvider(configuration);
    validate(request, provider);

    var test = new NotificationTestEvent(siteId, trim(request.to()), authorization.getUsername());
    return response(invoke(awsservice, test));
  }

  private ApiRequestHandlerResponse response(final NotificationTestResult result) {
    Code code = result.code();
    var response = ApiRequestHandlerResponse.builder().body("message", code.message());
    if (code == Code.SES_ACCEPTED || code == Code.SMTP_ACCEPTED) {
      // Published SDKs reject additional fields on AddNotificationTestResponse.
      return response.ok().build();
    }
    int status = switch (code) {
      case SEND_TIMEOUT -> HttpStatus.GATEWAY_TIMEOUT;
      case INVOCATION_FAILED, WORKER_ERROR, SEND_UNKNOWN, SECRET_READ_FAILED, SES_SEND_FAILED ->
        HttpStatus.BAD_GATEWAY;
      default -> HttpStatus.UNPROCESSABLE_ENTITY;
    };
    boolean unknown =
        code == Code.SEND_TIMEOUT || code == Code.SEND_UNKNOWN || code == Code.WORKER_ERROR;
    response.status(status).body("status", unknown ? "UNKNOWN" : "FAILED").body("errorCode",
        code.name());
    if (result.smtpResponseCode() != null) {
      response.body("smtpResponseCode", result.smtpResponseCode());
    }
    return response.build();
  }

  private void validate(final AddNotificationTestRequest request, final String provider)
      throws ValidationException {
    ValidationBuilder validation = new ValidationBuilder();
    if (request == null || isEmpty(trim(request.to()))) {
      validation.addError("to", "'to' is required");
    } else if (!EMAIL_PATTERN.matcher(trim(request.to())).matches()) {
      validation.addError("to", "'to' must be a valid email address");
    }
    if (provider == null) {
      validation.addError("notification", "Site notification configuration is not set");
    }
    validation.check();
  }
}
