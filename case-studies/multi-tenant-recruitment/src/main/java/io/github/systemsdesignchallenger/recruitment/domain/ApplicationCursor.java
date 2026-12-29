package io.github.systemsdesignchallenger.recruitment.domain;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

public record ApplicationCursor(Instant createdAt, UUID applicationId) {
  public String encode() {
    String raw = createdAt.toString() + "|" + applicationId;
    return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
  }

  public static ApplicationCursor parse(String value) {
    if (value == null || value.isBlank()) {
      throw new RecruitmentException(RecruitmentException.Kind.INVALID_REQUEST, "Cursor is invalid");
    }
    try {
      String raw = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
      int split = raw.lastIndexOf('|');
      if (split <= 0) {
        throw new IllegalArgumentException("missing separator");
      }
      return new ApplicationCursor(Instant.parse(raw.substring(0, split)), UUID.fromString(raw.substring(split + 1)));
    } catch (RuntimeException ex) {
      throw new RecruitmentException(RecruitmentException.Kind.INVALID_REQUEST, "Cursor is invalid");
    }
  }
}
