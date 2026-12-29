package io.github.systemsdesignchallenger.recruitment.domain;

public final class Pipeline {
  private Pipeline() {}

  public static boolean allowed(ApplicationStatus from, ApplicationStatus to) {
    if (from == null || to == null || from.terminal()) {
      return false;
    }
    return switch (from) {
      case APPLIED -> to == ApplicationStatus.REVIEW || to == ApplicationStatus.REJECTED;
      case REVIEW -> to == ApplicationStatus.INTERVIEW || to == ApplicationStatus.REJECTED;
      case INTERVIEW -> to == ApplicationStatus.OFFER || to == ApplicationStatus.REJECTED;
      case OFFER -> to == ApplicationStatus.HIRED || to == ApplicationStatus.REJECTED;
      case HIRED, REJECTED -> false;
    };
  }

  public static void require(ApplicationStatus from, ApplicationStatus to) {
    if (!allowed(from, to)) {
      throw new RecruitmentException(
          RecruitmentException.Kind.ILLEGAL_TRANSITION, "Pipeline transition is not allowed");
    }
  }
}
