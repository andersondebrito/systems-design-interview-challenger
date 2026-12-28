package io.github.systemsdesignchallenger.scheduler.domain;

import java.time.Instant;
import java.util.List;

public record MisfirePlan(List<Occurrence> due, Instant nextDue, boolean completed) {
  public MisfirePlan {
    due = List.copyOf(due);
  }
}
