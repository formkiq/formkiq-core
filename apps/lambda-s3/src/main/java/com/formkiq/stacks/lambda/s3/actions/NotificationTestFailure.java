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
package com.formkiq.stacks.lambda.s3.actions;

import com.formkiq.module.events.notification.NotificationTestResult.Code;
import com.formkiq.module.events.notification.NotificationTestResult;
import com.google.gson.JsonParseException;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import java.io.InvalidObjectException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.SSLException;
import software.amazon.awssdk.awscore.exception.AwsServiceException;
import software.amazon.awssdk.core.exception.ApiCallTimeoutException;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.secretsmanager.model.ResourceNotFoundException;
import software.amazon.awssdk.services.secretsmanager.model.SecretsManagerException;
import software.amazon.awssdk.services.ses.model.MessageRejectedException;
import software.amazon.awssdk.services.ses.model.SesException;

/** Classify send failures without returning raw SMTP replies, secret data or AWS error text. */
final class NotificationTestFailure {

  /** Jakarta Mail includes the server reply in authentication and submission exceptions. */
  private static final Pattern SMTP_REPLY = Pattern.compile("^([45][0-9]{2})(?:[ -]|$)");

  static NotificationTestResult classify(final Exception failure, final boolean smtp) {
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      Code code = switch (cause) {
        case InvalidObjectException e -> Code.SECRET_INVALID_FORMAT;
        case JsonParseException e -> Code.SECRET_INVALID_FORMAT;
        case SecretsManagerException e -> secretError(e);
        case MessageRejectedException e -> Code.SES_MESSAGE_REJECTED;
        case SesException e -> denied(e) ? Code.SES_ACCESS_DENIED : Code.SES_SEND_FAILED;
        case SdkClientException e when smtp -> Code.SECRET_READ_FAILED;
        case SSLException e when smtp -> Code.SMTP_TLS_FAILED;
        case UnknownHostException e when smtp -> Code.SMTP_UNKNOWN_HOST;
        case ConnectException e when smtp -> Code.SMTP_CONNECTION_FAILED;
        case SocketTimeoutException e -> Code.SEND_TIMEOUT;
        case ApiCallTimeoutException e -> Code.SEND_TIMEOUT;
        case AuthenticationFailedException e -> Code.SMTP_AUTHENTICATION_FAILED;
        case SendFailedException e when e.getInvalidAddresses() != null
            && e.getInvalidAddresses().length > 0 ->
          Code.SMTP_RECIPIENT_REJECTED;
        case MessagingException e when e.getMessage() != null
            && e.getMessage().contains("STARTTLS") ->
          Code.SMTP_TLS_FAILED;
        case MessagingException e when replyCode(e) != null -> Code.SMTP_MESSAGE_REJECTED;
        default -> null;
      };
      if (code != null) {
        Integer reply = cause instanceof MessagingException e ? replyCode(e) : null;
        return new NotificationTestResult(code, reply);
      }
    }
    return new NotificationTestResult(Code.SEND_UNKNOWN);
  }

  private static boolean denied(final AwsServiceException e) {
    return e.statusCode() == java.net.HttpURLConnection.HTTP_FORBIDDEN
        || (e.awsErrorDetails() != null && ("AccessDenied".equals(e.awsErrorDetails().errorCode())
            || "AccessDeniedException".equals(e.awsErrorDetails().errorCode())));
  }

  private static Integer replyCode(final MessagingException e) {
    Matcher match = SMTP_REPLY.matcher(e.getMessage() != null ? e.getMessage() : "");
    return match.find() ? Integer.valueOf(match.group(1)) : null;
  }

  private static Code secretError(final SecretsManagerException e) {
    if (e instanceof ResourceNotFoundException) {
      return Code.SECRET_NOT_FOUND;
    }
    return denied(e) ? Code.SECRET_ACCESS_DENIED : Code.SECRET_READ_FAILED;
  }

  private NotificationTestFailure() {}
}
