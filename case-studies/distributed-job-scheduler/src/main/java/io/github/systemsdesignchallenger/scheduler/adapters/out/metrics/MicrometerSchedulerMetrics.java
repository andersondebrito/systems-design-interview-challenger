package io.github.systemsdesignchallenger.scheduler.adapters.out.metrics;

import io.github.systemsdesignchallenger.scheduler.application.BacklogView;
import io.github.systemsdesignchallenger.scheduler.application.SchedulerMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.MultiGauge;
import io.micrometer.core.instrument.Tags;
import java.util.ArrayList;
import java.util.List;

public final class MicrometerSchedulerMetrics implements SchedulerMetrics {
  private final MeterRegistry registry;
  private final MultiGauge backlog;

  public MicrometerSchedulerMetrics(MeterRegistry registry) {
    this.registry = registry;
    this.backlog = MultiGauge.builder("scheduler_backlog").register(registry);
  }

  @Override
  public void record(String action, String outcome) {
    registry.counter("scheduler_operations", "action", action, "outcome", outcome).increment();
  }

  @Override
  public void refreshBacklog(BacklogView view) {
    List<MultiGauge.Row<?>> rows = new ArrayList<>();
    view.jobs().forEach((status, count) -> rows.add(MultiGauge.Row.of(Tags.of("kind", "job", "status", status), count)));
    view.runs().forEach((status, count) -> rows.add(MultiGauge.Row.of(Tags.of("kind", "run", "status", status), count)));
    rows.add(MultiGauge.Row.of(Tags.of("kind", "due", "status", "jobs"), view.dueJobs()));
    rows.add(MultiGauge.Row.of(Tags.of("kind", "due", "status", "runs"), view.claimableRuns()));
    backlog.register(rows, true);
  }
}
