package io.github.systemsdesignchallenger.scheduler.adapters.in.schedule;

import io.github.systemsdesignchallenger.scheduler.application.JobService;
import io.github.systemsdesignchallenger.scheduler.application.WorkerService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.worker", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SchedulerWorkers {
  private final WorkerService workers;
  private final JobService jobs;

  public SchedulerWorkers(WorkerService workers, JobService jobs) {
    this.workers = workers;
    this.jobs = jobs;
  }

  @Scheduled(fixedDelayString = "${app.worker.poll-delay-ms:500}")
  public void poll() {
    workers.poll();
    jobs.backlog();
  }
}
