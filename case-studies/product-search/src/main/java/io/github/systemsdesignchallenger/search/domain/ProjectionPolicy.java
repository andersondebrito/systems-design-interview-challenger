package io.github.systemsdesignchallenger.search.domain;

public final class ProjectionPolicy {
  private ProjectionPolicy() {}

  public static ProjectionDecision decide(
      Long appliedVersion, boolean tombstone, long incomingVersion, boolean incomingDelete) {
    if (incomingVersion < 1) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Product version is invalid");
    }
    if (appliedVersion == null) {
      return ProjectionDecision.APPLY;
    }
    if (incomingVersion < appliedVersion) {
      return tombstone ? ProjectionDecision.IGNORE_TOMBSTONE : ProjectionDecision.IGNORE_STALE;
    }
    if (incomingVersion == appliedVersion) {
      return ProjectionDecision.IGNORE_DUPLICATE;
    }
    if (tombstone && !incomingDelete) {
      return ProjectionDecision.IGNORE_TOMBSTONE;
    }
    return ProjectionDecision.APPLY;
  }
}
