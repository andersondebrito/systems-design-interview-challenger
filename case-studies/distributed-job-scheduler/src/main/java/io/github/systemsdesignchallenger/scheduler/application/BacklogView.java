package io.github.systemsdesignchallenger.scheduler.application;

import java.util.Map;

public record BacklogView(Map<String, Long> jobs, Map<String, Long> runs, long dueJobs, long claimableRuns) {}
