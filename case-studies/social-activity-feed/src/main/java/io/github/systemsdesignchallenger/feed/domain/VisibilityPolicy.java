package io.github.systemsdesignchallenger.feed.domain;

public final class VisibilityPolicy {
  private VisibilityPolicy() {}

  public static boolean canRead(
      UserId viewer,
      UserId author,
      AccountVisibility accountVisibility,
      PostVisibility postVisibility,
      boolean deleted,
      boolean follows,
      boolean blockedEitherWay) {
    if (deleted || blockedEitherWay) {
      return false;
    }
    if (viewer.equals(author)) {
      return true;
    }
    if (accountVisibility == AccountVisibility.PRIVATE && !follows) {
      return false;
    }
    if (postVisibility == PostVisibility.FOLLOWERS && !follows) {
      return false;
    }
    return follows;
  }
}
