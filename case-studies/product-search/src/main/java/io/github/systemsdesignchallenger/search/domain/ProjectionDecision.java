package io.github.systemsdesignchallenger.search.domain;

public enum ProjectionDecision {
  APPLY,
  IGNORE_STALE,
  IGNORE_DUPLICATE,
  IGNORE_TOMBSTONE
}
