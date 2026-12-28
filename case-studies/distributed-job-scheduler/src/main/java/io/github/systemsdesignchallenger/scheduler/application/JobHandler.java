package io.github.systemsdesignchallenger.scheduler.application;

import io.github.systemsdesignchallenger.scheduler.domain.Job;
import io.github.systemsdesignchallenger.scheduler.domain.JobRun;
import io.github.systemsdesignchallenger.scheduler.domain.WorkerId;

public interface JobHandler {
  void execute(Job job, JobRun run, WorkerId workerId);
}
