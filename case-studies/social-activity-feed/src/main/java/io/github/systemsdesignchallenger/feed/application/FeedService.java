package io.github.systemsdesignchallenger.feed.application;

import io.github.systemsdesignchallenger.feed.domain.AccountVisibility;
import io.github.systemsdesignchallenger.feed.domain.FanoutMode;
import io.github.systemsdesignchallenger.feed.domain.FanoutPolicy;
import io.github.systemsdesignchallenger.feed.domain.FeedCursor;
import io.github.systemsdesignchallenger.feed.domain.FeedEvent;
import io.github.systemsdesignchallenger.feed.domain.FeedException;
import io.github.systemsdesignchallenger.feed.domain.FeedMerger;
import io.github.systemsdesignchallenger.feed.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.feed.domain.PageLimit;
import io.github.systemsdesignchallenger.feed.domain.PostText;
import io.github.systemsdesignchallenger.feed.domain.PostVisibility;
import io.github.systemsdesignchallenger.feed.domain.RankedPost;
import io.github.systemsdesignchallenger.feed.domain.UserId;
import io.github.systemsdesignchallenger.feed.domain.VisibilityPolicy;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import tools.jackson.databind.ObjectMapper;

public final class FeedService {
  private static final Logger log = LoggerFactory.getLogger(FeedService.class);

  private final FeedStore store;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final ObjectMapper mapper;
  private final FeedMetrics metrics;
  private final FeedCache cache;
  private final int celebrityThreshold;

  public FeedService(
      FeedStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      FeedMetrics metrics,
      FeedCache cache,
      int celebrityThreshold) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.mapper = mapper;
    this.metrics = metrics;
    this.cache = cache;
    this.celebrityThreshold = celebrityThreshold;
  }

  public FollowView follow(UserId actor, String targetRaw) {
    UserId target = UserId.parse(targetRaw);
    if (actor.equals(target)) {
      throw new FeedException(FeedException.Kind.INVALID_REQUEST, "A user cannot follow themselves");
    }
    return unitOfWork.call(() -> {
      requireAccount(target);
      boolean inserted = store.follow(actor, target, clock.instant());
      cache.evict(actor.value());
      metrics.record("follow", inserted ? "accepted" : "replay");
      return new FollowView(actor.value(), target.value(), true);
    });
  }

  public FollowView unfollow(UserId actor, String targetRaw) {
    UserId target = UserId.parse(targetRaw);
    return unitOfWork.call(() -> {
      requireAccount(target);
      store.unfollow(actor, target);
      store.bumpFeedVersion(actor);
      cache.evict(actor.value());
      metrics.record("unfollow", "accepted");
      return new FollowView(actor.value(), target.value(), false);
    });
  }

  public void block(UserId actor, String targetRaw) {
    UserId target = UserId.parse(targetRaw);
    if (actor.equals(target)) {
      throw new FeedException(FeedException.Kind.INVALID_REQUEST, "A user cannot block themselves");
    }
    unitOfWork.call(() -> {
      requireAccount(target);
      store.block(actor, target, clock.instant());
      store.bumpFeedVersion(actor);
      store.bumpFeedVersion(target);
      cache.evict(actor.value());
      cache.evict(target.value());
      metrics.record("block", "accepted");
      return null;
    });
  }

  public void unblock(UserId actor, String targetRaw) {
    UserId target = UserId.parse(targetRaw);
    unitOfWork.call(() -> {
      requireAccount(target);
      store.unblock(actor, target);
      store.bumpFeedVersion(actor);
      cache.evict(actor.value());
      metrics.record("unblock", "accepted");
      return null;
    });
  }

  public void setVisibility(UserId actor, String visibilityRaw) {
    AccountVisibility visibility = AccountVisibility.parse(visibilityRaw);
    unitOfWork.call(() -> {
      store.setAccountVisibility(actor, visibility);
      store.bumpFeedVersion(actor);
      cache.evict(actor.value());
      metrics.record("visibility", "accepted");
      return null;
    });
  }

  public PostView createPost(UserId actor, String textRaw, String visibilityRaw, String idempotencyRaw) {
    PostText text = new PostText(textRaw);
    PostVisibility visibility = PostVisibility.parse(visibilityRaw);
    IdempotencyKey key = IdempotencyKey.parse(idempotencyRaw);
    return unitOfWork.call(() -> store.findPostByIdempotency(actor, key.value())
        .map(existing -> {
          if (!existing.body().equals(text.value()) || existing.visibility() != visibility) {
            throw new FeedException(FeedException.Kind.CONFLICT, "Idempotency key reused with different content");
          }
          metrics.record("post", "replay");
          return view(existing);
        })
        .orElseGet(() -> {
          Instant now = clock.instant();
          FanoutMode mode = FanoutPolicy.modeFor(store.followerCount(actor), celebrityThreshold);
          FeedStore.StoredPost post = new FeedStore.StoredPost(
              UUID.randomUUID(), actor, text.value(), visibility, mode, now, null, key.value());
          if (!store.insertPost(post)) {
            FeedStore.StoredPost existing = store.findPostByIdempotency(actor, key.value())
                .orElseThrow(() -> new FeedException(FeedException.Kind.CONFLICT, "Idempotency key reused with different content"));
            if (!existing.body().equals(text.value()) || existing.visibility() != visibility) {
              throw new FeedException(FeedException.Kind.CONFLICT, "Idempotency key reused with different content");
            }
            metrics.record("post", "replay");
            return view(existing);
          }
          FeedEvent event = FeedEvent.created(now, correlationId(), post.id(), actor.value(), mode);
          store.insertOutbox(event, mapper.writeValueAsString(event));
          store.bumpFeedVersion(actor);
          cache.evict(actor.value());
          metrics.record("post", "accepted");
          log.info("Accepted post id={} author={} mode={}", post.id(), actor.value(), mode);
          return view(post);
        }));
  }

  public void deletePost(UserId actor, UUID postId) {
    unitOfWork.call(() -> {
      FeedStore.StoredPost post = store.findPost(postId)
          .orElseThrow(() -> new FeedException(FeedException.Kind.NOT_FOUND, "Post not found"));
      if (!post.authorId().equals(actor)) {
        throw new FeedException(FeedException.Kind.NOT_FOUND, "Post not found");
      }
      if (post.deletedAt() == null) {
        Instant now = clock.instant();
        store.markDeleted(postId, now);
        FeedEvent event = FeedEvent.deleted(now, correlationId(), postId, actor.value());
        store.insertOutbox(event, mapper.writeValueAsString(event));
        store.bumpFeedVersion(actor);
        cache.evict(actor.value());
      }
      metrics.record("delete", "accepted");
      return null;
    });
  }

  public FeedPage feed(UserId actor, String cursorRaw, Integer limitRaw) {
    FeedCursor cursor = FeedCursor.parse(cursorRaw);
    PageLimit limit = PageLimit.parse(limitRaw);
    return unitOfWork.call(() -> {
      long version = store.feedVersion(actor);
      boolean cacheHit = false;
      List<RankedPost> candidates = new ArrayList<>();
      if (cursor == null) {
        var cached = cache.get(actor.value());
        if (cached.isPresent() && cached.get().version() == version) {
          cacheHit = true;
          for (UUID postId : cached.get().postIds()) {
            store.findPost(postId).ifPresent(post -> candidates.add(
                new RankedPost(post.id(), post.authorId().value(), post.createdAt())));
          }
          metrics.record("cache", "hit");
        } else {
          metrics.record("cache", cached.isPresent() ? "stale" : "miss");
        }
      }
      if (!cacheHit) {
        int fetch = Math.max(limit.value() * 3, 30);
        candidates.addAll(store.inboxPage(actor, fetch));
        candidates.addAll(store.pullPosts(actor, fetch));
        candidates.addAll(store.ownPosts(actor, fetch));
      }
      List<RankedPost> authorized = new ArrayList<>();
      for (RankedPost ranked : candidates) {
        store.findPost(ranked.id()).ifPresent(post -> {
          if (visible(actor, post)) {
            authorized.add(ranked);
          }
        });
      }
      List<RankedPost> page = FeedMerger.merge(authorized, List.of(), cursor, limit.value() + 1);
      boolean more = page.size() > limit.value();
      List<RankedPost> visible = more ? page.subList(0, limit.value()) : page;
      List<PostView> views = new ArrayList<>();
      List<UUID> ids = new ArrayList<>();
      for (RankedPost ranked : visible) {
        store.findPost(ranked.id()).ifPresent(post -> {
          views.add(view(post));
          ids.add(post.id());
        });
      }
      if (cursor == null && !cacheHit) {
        cache.put(actor.value(), new FeedCache.CachedPage(version, ids));
      }
      String next = more && !visible.isEmpty()
          ? new FeedCursor(visible.getLast().createdAt(), visible.getLast().id()).encode()
          : null;
      metrics.record("feed", "ok");
      return new FeedPage(views, next, version, cacheHit);
    });
  }

  public static int statusOf(FeedException ex) {
    return switch (ex.kind()) {
      case INVALID_REQUEST -> 400;
      case NOT_FOUND -> 404;
      case CONFLICT -> 409;
      case FORBIDDEN -> 403;
    };
  }

  private boolean visible(UserId viewer, FeedStore.StoredPost post) {
    return VisibilityPolicy.canRead(
        viewer,
        post.authorId(),
        store.accountVisibility(post.authorId()),
        post.visibility(),
        post.deletedAt() != null,
        store.follows(viewer, post.authorId()),
        store.blockedEitherWay(viewer, post.authorId()));
  }

  private void requireAccount(UserId userId) {
    if (!store.accountExists(userId)) {
      throw new FeedException(FeedException.Kind.NOT_FOUND, "User not found");
    }
  }

  private static PostView view(FeedStore.StoredPost post) {
    return new PostView(
        post.id(),
        post.authorId().value(),
        post.body(),
        post.visibility().name(),
        post.fanoutMode().name(),
        post.createdAt());
  }

  private static String correlationId() {
    String current = MDC.get("correlationId");
    return current == null || current.isBlank() ? UUID.randomUUID().toString() : current;
  }
}
