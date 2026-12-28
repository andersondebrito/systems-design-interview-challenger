package io.github.systemsdesignchallenger.scheduler.application;

import io.github.systemsdesignchallenger.scheduler.domain.Job;
import io.github.systemsdesignchallenger.scheduler.domain.JobEvent;
import io.github.systemsdesignchallenger.scheduler.domain.JobRun;
import io.github.systemsdesignchallenger.scheduler.domain.OwnerId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface JobStore {
  void insert(Job job);

  void update(Job job);

  Optional<Job> find(UUID id);

  List<Job> lockDueJobs(Instant now, int limit);

  void insertRun(JobRun run);

  void updateRun(JobRun run);

  Optional<JobRun> findRun(UUID id);

  Optional<JobRun> lockRun(UUID id);

  List<JobRun> runsFor(UUID jobId);

  List<UUID> lockClaimable(Instant now, int limit);

  Optional<StoredResponse> findIdempotency(OwnerId owner, String action, String key);

  void saveIdempotency(OwnerId owner, String action, String key, StoredResponse response, Instant now);

  void insertEvent(JobEvent event);

  BacklogView backlog(Instant now);

  int effectCount(UUID runId);

  int runCount(UUID jobId);
}
