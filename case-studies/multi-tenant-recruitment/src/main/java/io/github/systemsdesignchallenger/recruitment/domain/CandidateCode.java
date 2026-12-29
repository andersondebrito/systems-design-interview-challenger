package io.github.systemsdesignchallenger.recruitment.domain;

import java.util.regex.Pattern;

public record CandidateCode(String value) {
  private static final Pattern PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]{2,31}$");

  public CandidateCode {
    if (value == null || !PATTERN.matcher(value).matches()) {
      throw new RecruitmentException(RecruitmentException.Kind.INVALID_REQUEST, "Candidate code is invalid");
    }
  }

  public static CandidateCode parse(String value) {
    return new CandidateCode(value);
  }
}
