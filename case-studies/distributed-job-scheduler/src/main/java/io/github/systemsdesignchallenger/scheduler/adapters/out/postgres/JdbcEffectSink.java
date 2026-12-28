package io.github.systemsdesignchallenger.scheduler.adapters.out.postgres;

import io.github.systemsdesignchallenger.scheduler.application.EffectSink;
import io.github.systemsdesignchallenger.scheduler.application.UnitOfWork;
import io.github.systemsdesignchallenger.scheduler.domain.JobRun;
import io.github.systemsdesignchallenger.scheduler.domain.SinkDecision;
import io.github.systemsdesignchallenger.scheduler.domain.WorkerId;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcEffectSink implements EffectSink {
  private final JdbcClient jdbc;
  private final UnitOfWork unitOfWork;
  private final io.github.systemsdesignchallenger.scheduler.application.JobStore store;

  public JdbcEffectSink(
      JdbcClient jdbc, UnitOfWork unitOfWork, io.github.systemsdesignchallenger.scheduler.application.JobStore store) {
    this.jdbc = jdbc;
    this.unitOfWork = unitOfWork;
    this.store = store;
  }

  @Override
  public SinkDecision apply(UUID runId, WorkerId workerId, long generation, Instant now, String digest) {
    return unitOfWork.call(() -> {
      Optional<JobRun> locked = store.lockRun(runId);
      if (locked.isEmpty()) {
        return SinkDecision.REJECTED_STALE;
      }
      JobRun run = locked.get();
      try {
        run.requireLease(workerId, generation, now);
      } catch (RuntimeException ex) {
        return SinkDecision.REJECTED_STALE;
      }
      Integer existing = jdbc.sql("SELECT COUNT(*) FROM job_effects WHERE run_id = :id")
          .param("id", runId)
          .query(Integer.class)
          .single();
      if (existing != null && existing > 0) {
        return SinkDecision.ALREADY_APPLIED;
      }
      jdbc.sql("""
          INSERT INTO job_effects (run_id, job_id, fencing_generation, worker_id, result_digest, created_at)
          VALUES (:runId, :jobId, :generation, :worker, :digest, :created)
          """)
          .param("runId", runId)
          .param("jobId", run.jobId())
          .param("generation", generation)
          .param("worker", workerId.value())
          .param("digest", digest)
          .param("created", Timestamp.from(now))
          .update();
      return SinkDecision.APPLIED;
    });
  }
}
