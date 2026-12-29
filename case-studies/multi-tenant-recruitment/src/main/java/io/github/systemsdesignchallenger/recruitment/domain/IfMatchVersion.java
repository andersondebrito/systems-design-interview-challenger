package io.github.systemsdesignchallenger.recruitment.domain;

public record IfMatchVersion(long value) {
  public IfMatchVersion {
    if (value < 1) {
      throw new RecruitmentException(RecruitmentException.Kind.INVALID_REQUEST, "If-Match version is invalid");
    }
  }

  public static IfMatchVersion parse(String header) {
    if (header == null || header.isBlank()) {
      throw new RecruitmentException(RecruitmentException.Kind.INVALID_REQUEST, "If-Match is required");
    }
    String raw = header.trim();
    if (raw.startsWith("\"") && raw.endsWith("\"") && raw.length() >= 2) {
      raw = raw.substring(1, raw.length() - 1);
    }
    try {
      return new IfMatchVersion(Long.parseLong(raw));
    } catch (NumberFormatException ex) {
      throw new RecruitmentException(RecruitmentException.Kind.INVALID_REQUEST, "If-Match version is invalid");
    }
  }
}
