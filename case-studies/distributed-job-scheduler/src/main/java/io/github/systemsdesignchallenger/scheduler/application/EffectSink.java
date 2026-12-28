package io.github.systemsdesignchallenger.scheduler.application;

import io.github.systemsdesignchallenger.scheduler.domain.SinkDecision;
import io.github.systemsdesignchallenger.scheduler.domain.WorkerId;
import java.time.Instant;
import java.util.UUID;

public interface EffectSink {
  SinkDecision apply(UUID runId, WorkerId workerId, long generation, Instant now, String digest);
}
