package io.github.systemsdesignchallenger.recruitment.domain;

import java.util.regex.Pattern;

public record JobTitle(String value) {
  private static final Pattern PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]{2,63}$");

  public JobTitle {
    if (value == null || !PATTERN.matcher(value).matches()) {
      throw new RecruitmentException(RecruitmentException.Kind.INVALID_REQUEST, "Job title is invalid");
    }
  }

  public static JobTitle parse(String value) {
    return new JobTitle(value);
  }
}
