package io.github.systemsdesignchallenger.urlshortener.domain;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

public record KeysetCursor(Instant createdAt, String code) {
  public KeysetCursor {
    if (createdAt == null || !ShortCode.isWellFormed(code)) {
      throw invalid();
    }
  }

  public String encode() {
    String raw = createdAt + "|" + code;
    return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
  }

  public static KeysetCursor decode(String cursor) {
    if (cursor == null || cursor.isBlank() || cursor.length() > 128) {
      throw invalid();
    }
    try {
      String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
      int split = raw.lastIndexOf('|');
      if (split <= 0 || split == raw.length() - 1) {
        throw invalid();
      }
      return new KeysetCursor(Instant.parse(raw.substring(0, split)), raw.substring(split + 1));
    } catch (RuntimeException ex) {
      if (ex instanceof UrlShortenerException known) {
        throw known;
      }
      throw invalid();
    }
  }

  private static UrlShortenerException invalid() {
    return new UrlShortenerException(UrlShortenerException.Kind.INVALID_CURSOR, "Cursor is invalid");
  }
}
