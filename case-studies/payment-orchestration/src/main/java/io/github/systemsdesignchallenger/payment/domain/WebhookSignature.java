package io.github.systemsdesignchallenger.payment.domain;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class WebhookSignature {
  private WebhookSignature() {}

  public static String sign(String secret, String timestamp, String body) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
      throw new IllegalStateException("HMAC-SHA256 is required", ex);
    }
  }

  public static void verify(
      String secret, String timestamp, String signature, String body, Instant now, Duration tolerance) {
    if (secret == null || secret.isBlank() || timestamp == null || signature == null || body == null) {
      throw new PaymentException(PaymentException.Kind.UNAUTHORIZED_WEBHOOK, "Webhook signature is invalid");
    }
    Instant sent;
    try {
      sent = Instant.ofEpochSecond(Long.parseLong(timestamp));
    } catch (RuntimeException ex) {
      throw new PaymentException(PaymentException.Kind.UNAUTHORIZED_WEBHOOK, "Webhook timestamp is invalid");
    }
    Duration skew = Duration.between(sent, now).abs();
    if (skew.compareTo(tolerance) > 0) {
      throw new PaymentException(PaymentException.Kind.UNAUTHORIZED_WEBHOOK, "Webhook timestamp is outside tolerance");
    }
    byte[] expected = sign(secret, timestamp, body).getBytes(StandardCharsets.US_ASCII);
    byte[] actual = signature.getBytes(StandardCharsets.US_ASCII);
    if (expected.length != actual.length || !MessageDigest.isEqual(expected, actual)) {
      throw new PaymentException(PaymentException.Kind.UNAUTHORIZED_WEBHOOK, "Webhook signature is invalid");
    }
  }
}
