package io.github.systemsdesignchallenger.urlshortener.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

public final class RequestFingerprint {
  private RequestFingerprint() {}

  public static String of(DestinationUrl destination, Alias alias, Instant expiresAt) {
    String material = destination.value()
        + "\n"
        + (alias == null ? "" : alias.value())
        + "\n"
        + (expiresAt == null ? "" : expiresAt.toString());
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(material.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 is required", ex);
    }
  }
}
