package io.github.systemsdesignchallenger.scheduler.adapters.out.handler;

import io.github.systemsdesignchallenger.scheduler.application.EffectSink;
import io.github.systemsdesignchallenger.scheduler.application.JobHandler;
import io.github.systemsdesignchallenger.scheduler.domain.Job;
import io.github.systemsdesignchallenger.scheduler.domain.JobRun;
import io.github.systemsdesignchallenger.scheduler.domain.JobType;
import io.github.systemsdesignchallenger.scheduler.domain.RequestFingerprint;
import io.github.systemsdesignchallenger.scheduler.domain.SchedulerException;
import io.github.systemsdesignchallenger.scheduler.domain.SinkDecision;
import io.github.systemsdesignchallenger.scheduler.domain.WorkerId;
import java.time.Clock;

public final class SyntheticReportHandler implements JobHandler {
  private final EffectSink sink;
  private final Clock clock;

  public SyntheticReportHandler(EffectSink sink, Clock clock) {
    this.sink = sink;
    this.clock = clock;
  }

  @Override
  public void execute(Job job, JobRun run, WorkerId workerId) {
    if (job.jobType() != JobType.SYNTHETIC_REPORT) {
      throw new SchedulerException(SchedulerException.Kind.PERMANENT_FAILURE, "Job type is not allowlisted");
    }
    String failMode = job.payload().failMode();
    if ("permanent".equals(failMode)) {
      throw new SchedulerException(SchedulerException.Kind.PERMANENT_FAILURE, "Synthetic permanent failure");
    }
    if ("transient".equals(failMode) && run.attempt() < 2) {
      throw new SchedulerException(SchedulerException.Kind.TRANSIENT_FAILURE, "Synthetic transient failure");
    }
    String digest = RequestFingerprint.of(job.id().toString(), Integer.toString(run.occurrenceNumber()), job.payload().canonical());
    SinkDecision decision = sink.apply(run.id(), workerId, run.fencingGeneration(), clock.instant(), digest);
    if (decision == SinkDecision.REJECTED_STALE) {
      throw new SchedulerException(SchedulerException.Kind.STALE_LEASE, "Effect sink rejected a stale worker");
    }
  }
}
