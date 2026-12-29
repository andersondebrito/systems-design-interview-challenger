package io.github.systemsdesignchallenger.recruitment.domain;

public enum ApplicationStatus {
  APPLIED,
  REVIEW,
  INTERVIEW,
  OFFER,
  HIRED,
  REJECTED;

  public boolean terminal() {
    return this == HIRED || this == REJECTED;
  }

  public static ApplicationStatus parse(String value) {
    if (value == null || value.isBlank()) {
      throw new RecruitmentException(RecruitmentException.Kind.INVALID_REQUEST, "Status is invalid");
    }
    try {
      return ApplicationStatus.valueOf(value);
    } catch (IllegalArgumentException ex) {
      throw new RecruitmentException(RecruitmentException.Kind.INVALID_REQUEST, "Status is invalid");
    }
  }
}
