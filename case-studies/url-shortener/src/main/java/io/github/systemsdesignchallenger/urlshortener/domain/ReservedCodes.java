package io.github.systemsdesignchallenger.urlshortener.domain;

import java.util.Locale;
import java.util.Set;

public final class ReservedCodes {
  private static final Set<String> RESERVED = Set.of(
      "api", "r", "actuator", "health", "livez", "readyz", "swagger", "swagger-ui",
      "v3", "metrics", "prometheus", "openapi");

  private ReservedCodes() {}

  public static boolean isReserved(String code) {
    return code != null && RESERVED.contains(code.toLowerCase(Locale.ROOT));
  }
}
