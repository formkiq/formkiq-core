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
package com.formkiq.module.events.notification;

import com.formkiq.graalvm.annotations.Reflectable;

/**
 * The only diagnostic data exchanged with the API is a known outcome and an optional SMTP code.
 *
 * @param code outcome of the submission
 * @param smtpResponseCode numeric SMTP rejection code, if available
 */
@Reflectable
public record NotificationTestResult(Code code, Integer smtpResponseCode) {

  /** Fixed, public messages. Never forward exception messages or provider responses. */
  @Reflectable
  public enum Code {
    /** SMTP accepted the message. */
    SMTP_ACCEPTED("Email accepted by the SMTP server."),
    /** SES accepted the message. */
    SES_ACCEPTED("Email accepted by Amazon SES."),
    /** Missing provider configuration. */
    CONFIGURATION_INVALID("Check the saved notification provider and sender settings."),
    /** No secret. */
    SECRET_NOT_FOUND("The SMTP credentials secret was not found. Check the configured secret."),
    /** Cannot read the secret. */
    SECRET_ACCESS_DENIED("Check the worker's permission to read and decrypt the SMTP secret."),
    /** Invalid credentials document. */
    SECRET_INVALID_FORMAT(
        "The SMTP secret must be JSON with non-empty username and password strings."),
    /** Secret retrieval failure. */
    SECRET_READ_FAILED("Unable to read the SMTP credentials. Check Secrets Manager availability."),
    /** Login rejected. */
    SMTP_AUTHENTICATION_FAILED(
        "The SMTP server rejected the login. Verify the username and password "
            + "in the configured secret."),
    /** Host lookup failed. */
    SMTP_UNKNOWN_HOST("Unable to resolve the SMTP host. Check the hostname and DNS settings."),
    /** Connection failed. */
    SMTP_CONNECTION_FAILED(
        "Unable to connect to the SMTP server. Check the host, port and network access."),
    /** Transport security failed. */
    SMTP_TLS_FAILED(
        "SMTP TLS negotiation failed. Check the port, connection security and server certificate."),
    /** Address rejected. */
    SMTP_RECIPIENT_REJECTED("The SMTP server rejected the recipient. Check the recipient address."),
    /** Message rejected. */
    SMTP_MESSAGE_REJECTED(
        "The SMTP server rejected the message. Check the sender and relay policy."),
    /** SES rejection. */
    SES_MESSAGE_REJECTED(
        "Amazon SES rejected the message. Check sender and recipient verification in this region."),
    /** SES permission error. */
    SES_ACCESS_DENIED("Check the worker's permission to send email through Amazon SES."),
    /** SES service failure. */
    SES_SEND_FAILED(
        "Amazon SES could not send the email. Check account status and sending limits."),
    /** Invocation was rejected. */
    INVOCATION_FAILED(
        "Unable to invoke the notification worker. Check its configuration and invoke permissions."),
    /** Ambiguous invocation failure. */
    WORKER_ERROR("The worker did not return a valid result. Check for the email before retrying."),
    /** Timeout during submission. */
    SEND_TIMEOUT("The send timed out. The email may have been accepted. Check before retrying."),
    /** Uncertain provider outcome. */
    SEND_UNKNOWN("Could not confirm email submission. Check for the email before retrying.");

    /** Safe diagnostic text. */
    private final String message;

    Code(final String text) {
      this.message = text;
    }

    /**
     * Get the public message for this result.
     *
     * @return safe diagnostic text
     */
    public String message() {
      return message;
    }
  }

  /**
   * Construct an outcome with no SMTP reply code.
   *
   * @param result submission result
   */
  public NotificationTestResult(final Code result) {
    this(result, null);
  }
}
