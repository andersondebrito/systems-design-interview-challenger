package io.github.systemsdesignchallenger.recruitment.domain;

public enum Role {
  RECRUITER,
  HIRING_MANAGER,
  TENANT_ADMIN;

  public static Role parse(String value) {
    if (value == null || value.isBlank()) {
      throw new RecruitmentException(RecruitmentException.Kind.INVALID_REQUEST, "Role is invalid");
    }
    try {
      return Role.valueOf(value);
    } catch (IllegalArgumentException ex) {
      throw new RecruitmentException(RecruitmentException.Kind.INVALID_REQUEST, "Role is invalid");
    }
  }
}
