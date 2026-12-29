package io.github.systemsdesignchallenger.dispatch.domain;

public final class RideLifecycle {
  private RideLifecycle() {}

  public static boolean allowed(RideStatus from, RideStatus to) {
    if (from == null || to == null || from.terminal()) {
      return false;
    }
    return switch (from) {
      case REQUESTED -> to == RideStatus.OFFERED || to == RideStatus.CANCELLED || to == RideStatus.EXPIRED;
      case OFFERED -> to == RideStatus.ASSIGNED
          || to == RideStatus.REQUESTED
          || to == RideStatus.CANCELLED
          || to == RideStatus.EXPIRED;
      case ASSIGNED -> to == RideStatus.COMPLETED || to == RideStatus.CANCELLED;
      case COMPLETED, CANCELLED, EXPIRED -> false;
    };
  }

  public static void require(RideStatus from, RideStatus to) {
    if (!allowed(from, to)) {
      throw new DispatchException(DispatchException.Kind.ILLEGAL_TRANSITION, "Ride transition is not allowed");
    }
  }
}
