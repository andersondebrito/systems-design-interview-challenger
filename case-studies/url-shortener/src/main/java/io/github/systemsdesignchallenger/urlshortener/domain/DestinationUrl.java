package io.github.systemsdesignchallenger.urlshortener.domain;

import java.net.URI;
import java.util.Locale;

public record DestinationUrl(String value, String host) {
  public static final int MAX_LENGTH = 2048;

  public DestinationUrl {
    if (value == null || host == null || host.isBlank()) {
      throw invalid("Destination is required");
    }
  }

  public static DestinationUrl parse(String raw) {
    if (raw == null || raw.isBlank()) {
      throw invalid("Destination is required");
    }
    if (raw.length() > MAX_LENGTH) {
      throw invalid("Destination exceeds " + MAX_LENGTH + " characters");
    }
    if (containsUnsafe(raw)) {
      throw invalid("Destination contains control characters or whitespace");
    }
    URI uri;
    try {
      uri = URI.create(raw);
    } catch (IllegalArgumentException ex) {
      throw invalid("Destination is not a valid URL");
    }
    String scheme = uri.getScheme();
    if (scheme == null) {
      throw invalid("Destination must use http or https");
    }
    String normalized = scheme.toLowerCase(Locale.ROOT);
    if (!normalized.equals("http") && !normalized.equals("https")) {
      throw invalid("Destination scheme is not allowed");
    }
    if (uri.getUserInfo() != null) {
      throw invalid("Destination must not contain user information");
    }
    String host = uri.getHost();
    if (host == null || host.isBlank() || host.length() > 253) {
      throw invalid("Destination host is required");
    }
    if (uri.getRawAuthority() != null && uri.getRawAuthority().contains("\\")) {
      throw invalid("Destination authority is invalid");
    }
    return new DestinationUrl(raw, host.toLowerCase(Locale.ROOT));
  }

  private static boolean containsUnsafe(String raw) {
    for (int i = 0; i < raw.length(); i++) {
      char c = raw.charAt(i);
      if (c <= 0x20 || c == 0x7F || c == '\\') {
        return true;
      }
    }
    return false;
  }

  private static UrlShortenerException invalid(String message) {
    return new UrlShortenerException(UrlShortenerException.Kind.INVALID_DESTINATION, message);
  }
}
