package io.github.systemsdesignchallenger.recruitment.domain;

import java.util.regex.Pattern;

public record TenantId(String value) {
  private static final Pattern PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]{0,31}$");

  public TenantId {
    if (value == null || !PATTERN.matcher(value).matches()) {
      throw new RecruitmentException(RecruitmentException.Kind.INVALID_REQUEST, "Tenant id is invalid");
    }
  }

  public static TenantId parse(String value) {
    return new TenantId(value);
  }
}
