package io.github.systemsdesignchallenger.search.domain;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

public record SearchCursor(String pitId, double score, String productId) {
  public SearchCursor {
    if (pitId == null || pitId.isBlank() || pitId.length() > 2048) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Cursor is invalid");
    }
    if (productId == null || productId.isBlank() || productId.length() > 64) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Cursor is invalid");
    }
    if (Double.isNaN(score) || Double.isInfinite(score)) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Cursor is invalid");
    }
  }

  public String encode() {
    String raw = pitId + "|" + score + "|" + productId;
    return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
  }

  public static SearchCursor parse(String raw) {
    if (raw == null || raw.isBlank()) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Cursor is invalid");
    }
    try {
      String decoded = new String(Base64.getUrlDecoder().decode(raw), StandardCharsets.UTF_8);
      String[] parts = decoded.split("\\|", 3);
      if (parts.length != 3) {
        throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Cursor is invalid");
      }
      return new SearchCursor(parts[0], Double.parseDouble(parts[1]), parts[2]);
    } catch (RuntimeException ex) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Cursor is invalid");
    }
  }
}
