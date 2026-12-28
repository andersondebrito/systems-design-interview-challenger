package io.github.systemsdesignchallenger.feed.application;

import io.github.systemsdesignchallenger.feed.domain.FanoutMode;
import io.github.systemsdesignchallenger.feed.domain.FeedEvent;
import io.github.systemsdesignchallenger.feed.domain.UserId;
import java.time.Clock;
import java.util.List;
import tools.jackson.databind.ObjectMapper;

public final class FanoutService {
  private final FeedStore store;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final ObjectMapper mapper;
  private final FeedMetrics metrics;
  private final FeedCache cache;
  private final FanoutCrashSwitch crashSwitch;
  private final int batchSize;

  public FanoutService(
      FeedStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      FeedMetrics metrics,
      FeedCache cache,
      FanoutCrashSwitch crashSwitch,
      int batchSize) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.mapper = mapper;
    this.metrics = metrics;
    this.cache = cache;
    this.crashSwitch = crashSwitch;
    this.batchSize = batchSize;
  }

  public void apply(String payload) {
    FeedEvent event = mapper.readValue(payload, FeedEvent.class);
    if (event.eventVersion() != FeedEvent.VERSION) {
      metrics.record("fanout", "ignored");
      return;
    }
    unitOfWork.call(() -> {
      if (store.inboxContains(event.eventId())) {
        metrics.record("fanout", "duplicate");
        return null;
      }
      if (FeedEvent.CREATED.equals(event.eventType())
          && FanoutMode.PUSH.name().equals(event.fanoutMode())) {
        store.insertFanoutJob(event.postId(), UserId.parse(event.authorId()), clock.instant());
      }
      store.insertInbox(event.eventId(), clock.instant());
      metrics.record("fanout", "accepted");
      return null;
    });
  }

  public int processJobs(int maxJobs) {
    int processed = 0;
    for (int i = 0; i < maxJobs; i++) {
      var claimed = unitOfWork.call(store::claimFanoutJob);
      if (claimed.isEmpty()) {
        break;
      }
      processOne(claimed.get());
      processed++;
    }
    return processed;
  }

  private void processOne(FeedStore.FanoutJob job) {
    var post = store.findPost(job.postId()).orElse(null);
    if (post == null || post.deletedAt() != null) {
      unitOfWork.call(() -> {
        store.updateFanoutJob(job.postId(), job.cursorFollower(), "DONE", clock.instant());
        return null;
      });
      return;
    }
    List<UserId> followers = store.followersAfter(job.authorId(), job.cursorFollower(), batchSize);
    unitOfWork.call(() -> {
      for (UserId follower : followers) {
        store.insertFeedInbox(follower, post);
        store.bumpFeedVersion(follower);
        cache.evict(follower.value());
      }
      String nextCursor = followers.isEmpty() ? job.cursorFollower() : followers.getLast().value();
      String status = followers.size() < batchSize ? "DONE" : "PENDING";
      store.updateFanoutJob(job.postId(), nextCursor, status, clock.instant());
      metrics.record("fanout", status.equals("DONE") ? "completed" : "batch");
      return null;
    });
    crashSwitch.tripIfArmed();
  }
}
