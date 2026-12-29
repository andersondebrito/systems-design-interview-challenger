package io.github.systemsdesignchallenger.recruitment.domain;

public final class AccessRules {
  private AccessRules() {}

  public static boolean canCreateJob(Role role) {
    return role == Role.RECRUITER || role == Role.TENANT_ADMIN;
  }

  public static boolean canApply(Role role) {
    return role == Role.RECRUITER || role == Role.TENANT_ADMIN;
  }

  public static boolean canRead(Role role) {
    return role != null;
  }

  public static boolean canReadAudit(Role role) {
    return role == Role.TENANT_ADMIN;
  }

  public static boolean canRetain(Role role) {
    return role == Role.TENANT_ADMIN;
  }

  public static boolean canTransition(Role role, ApplicationStatus from, ApplicationStatus to) {
    if (!Pipeline.allowed(from, to)) {
      return false;
    }
    if (role == Role.TENANT_ADMIN) {
      return true;
    }
    if (role == Role.RECRUITER) {
      return from == ApplicationStatus.APPLIED || from == ApplicationStatus.REVIEW;
    }
    if (role == Role.HIRING_MANAGER) {
      return from == ApplicationStatus.INTERVIEW || from == ApplicationStatus.OFFER;
    }
    return false;
  }

  public static void requireCreateJob(Role role) {
    if (!canCreateJob(role)) {
      throw new RecruitmentException(RecruitmentException.Kind.FORBIDDEN, "Role cannot create a job");
    }
  }

  public static void requireApply(Role role) {
    if (!canApply(role)) {
      throw new RecruitmentException(RecruitmentException.Kind.FORBIDDEN, "Role cannot add an application");
    }
  }

  public static void requireReadAudit(Role role) {
    if (!canReadAudit(role)) {
      throw new RecruitmentException(RecruitmentException.Kind.FORBIDDEN, "Role cannot read audit");
    }
  }

  public static void requireRetain(Role role) {
    if (!canRetain(role)) {
      throw new RecruitmentException(RecruitmentException.Kind.FORBIDDEN, "Role cannot run retention");
    }
  }

  public static void requireTransition(Role role, ApplicationStatus from, ApplicationStatus to) {
    Pipeline.require(from, to);
    if (!canTransition(role, from, to)) {
      throw new RecruitmentException(RecruitmentException.Kind.FORBIDDEN, "Role cannot apply this transition");
    }
  }
}
