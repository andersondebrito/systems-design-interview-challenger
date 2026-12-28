package io.github.systemsdesignchallenger.feed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.redis.testcontainers.RedisContainer;
import io.github.systemsdesignchallenger.feed.application.FanoutCrashSwitch;
import io.github.systemsdesignchallenger.feed.application.FanoutService;
import io.github.systemsdesignchallenger.feed.application.FeedService;
import io.github.systemsdesignchallenger.feed.application.FeedStore;
import io.github.systemsdesignchallenger.feed.application.OutboxRelay;
import io.github.systemsdesignchallenger.feed.application.PostView;
import io.github.systemsdesignchallenger.feed.domain.UserId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class SocialActivityFeedIT {
  @Container
  @ServiceConnection
  static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7");

  @Container
  @ServiceConnection
  static final KafkaContainer kafka = new KafkaContainer("apache/kafka:4.4.0");

  @Container
  @ServiceConnection
  static final RedisContainer redis = new RedisContainer("redis:8.10.5");

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ObjectMapper mapper;

  @Autowired
  private JdbcClient jdbc;

  @Autowired
  private OutboxRelay relay;

  @Autowired
  private FanoutService fanout;

  @Autowired
  private FeedStore store;

  @Autowired
  private FanoutCrashSwitch crashSwitch;

  @Autowired
  private FeedService feedService;

  @BeforeEach
  void reset() {
    crashSwitch.disarm();
    jdbc.sql("DELETE FROM feed_inbox").update();
    jdbc.sql("DELETE FROM fanout_jobs").update();
    jdbc.sql("DELETE FROM consumer_inbox").update();
    jdbc.sql("DELETE FROM outbox").update();
    jdbc.sql("DELETE FROM posts").update();
    jdbc.sql("DELETE FROM follows").update();
    jdbc.sql("DELETE FROM blocks").update();
    jdbc.sql("DELETE FROM accounts WHERE user_id LIKE 'fan-%' OR user_id LIKE 'cel-%'").update();
    jdbc.sql("UPDATE accounts SET visibility = 'PUBLIC', follower_count = 0, feed_version = 0").update();
  }

  @Test
  void pushFanoutAppearsInFollowerFeed() throws Exception {
    follow("client-b", "client-a");
    JsonNode post = createPost("client-a", "post-key-a1", "hello feed");
    drain();
    mockMvc.perform(get("/api/v1/feed").with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.posts[0].id").value(post.get("id").asText()));
    assertEquals(1, store.inboxCount(UUID.fromString(post.get("id").asText())));
  }

  @Test
  void duplicateAndReorderedEventsStayIdempotent() throws Exception {
    follow("client-b", "client-a");
    JsonNode post = createPost("client-a", "post-key-dup", "dup");
    String payload = jdbc.sql("SELECT payload FROM outbox").query(String.class).single();
    fanout.apply(payload);
    fanout.apply(payload);
    drainJobs();
    Integer inbox = jdbc.sql("SELECT COUNT(*) FROM consumer_inbox").query(Integer.class).single();
    assertEquals(1, inbox);
    assertEquals(1, store.inboxCount(UUID.fromString(post.get("id").asText())));
    mockMvc.perform(delete("/api/v1/posts/" + post.get("id").asText())
            .with(httpBasic("client-a", "test-client-a-password")))
        .andExpect(status().isNoContent());
    String deleted = jdbc.sql("SELECT payload FROM outbox WHERE payload LIKE '%post.deleted%'")
        .query(String.class)
        .single();
    fanout.apply(deleted);
    fanout.apply(payload);
    drainJobs();
    mockMvc.perform(get("/api/v1/feed").with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.posts.length()").value(0));
  }

  @Test
  void fanoutRetryCompletesAfterInjectedFailure() throws Exception {
    seedFollowers("client-a", 12);
    JsonNode post = createPost("client-a", "post-key-retry", "retry");
    fanout.apply(jdbc.sql("SELECT payload FROM outbox").query(String.class).single());
    crashSwitch.arm();
    try {
      fanout.processJobs(1);
    } catch (IllegalStateException ignored) {
      // The first batch committed, then the injected crash fired.
    }
    assertTrue(store.inboxCount(UUID.fromString(post.get("id").asText())) <= 5);
    drainJobs();
    assertEquals(12, store.inboxCount(UUID.fromString(post.get("id").asText())));
    assertEquals(0, store.pendingFanoutJobs());
  }

  @Test
  void mergedOrderAndCursorStayStableUnderInserts() throws Exception {
    follow("client-b", "client-a");
    follow("client-b", "celebrity");
    seedFollowers("celebrity", 30);
    List<String> original = new ArrayList<>();
    for (int i = 1; i <= 3; i++) {
      original.add(createPost("client-a", "post-key-m" + i, "a" + i).get("id").asText());
    }
    original.add(createPost("celebrity", "post-key-c1", "celeb").get("id").asText());
    drain();
    List<String> seen = new ArrayList<>();
    String cursor = null;
    boolean inserted = false;
    for (int page = 0; page < 6; page++) {
      String url = "/api/v1/feed?limit=2" + (cursor == null ? "" : "&cursor=" + cursor);
      MvcResult result = mockMvc.perform(get(url).with(httpBasic("client-b", "test-client-b-password")))
          .andExpect(status().isOk())
          .andReturn();
      JsonNode body = mapper.readTree(result.getResponse().getContentAsString());
      for (JsonNode item : body.get("posts")) {
        seen.add(item.get("id").asText());
      }
      cursor = body.get("nextCursor").isNull() ? null : body.get("nextCursor").asText();
      if (!inserted) {
        createPost("client-a", "post-key-new", "newer");
        drain();
        inserted = true;
      }
      if (cursor == null) {
        break;
      }
    }
    assertEquals(original.size(), new HashSet<>(seen.stream().filter(original::contains).toList()).size());
    assertTrue(seen.containsAll(original));
  }

  @Test
  void deleteUnfollowAndPrivacyExcludePosts() throws Exception {
    follow("client-b", "client-a");
    JsonNode post = createPost("client-a", "post-key-vis", "secret");
    drain();
    mockMvc.perform(get("/api/v1/feed").with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(jsonPath("$.posts.length()").value(1));
    mockMvc.perform(delete("/api/v1/follows/client-a").with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(status().isOk());
    mockMvc.perform(get("/api/v1/feed").with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(jsonPath("$.posts.length()").value(0));
    follow("client-b", "client-a");
    mockMvc.perform(post("/api/v1/blocks/client-a").with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(status().isNoContent());
    mockMvc.perform(get("/api/v1/feed").with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(jsonPath("$.posts.length()").value(0));
    mockMvc.perform(delete("/api/v1/blocks/client-a").with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(status().isNoContent());
    mockMvc.perform(post("/api/v1/me/visibility")
            .with(httpBasic("client-a", "test-client-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"visibility\":\"PRIVATE\"}"))
        .andExpect(status().isNoContent());
    mockMvc.perform(delete("/api/v1/follows/client-a").with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(status().isOk());
    mockMvc.perform(get("/api/v1/feed").with(httpBasic("client-c", "test-client-c-password")))
        .andExpect(jsonPath("$.posts.length()").value(0));
    mockMvc.perform(delete("/api/v1/posts/" + post.get("id").asText())
            .with(httpBasic("client-a", "test-client-a-password")))
        .andExpect(status().isNoContent());
    follow("client-b", "client-a");
    mockMvc.perform(get("/api/v1/feed").with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(jsonPath("$.posts.length()").value(0));
  }

  @Test
  void celebrityUsesPullFanout() throws Exception {
    seedFollowers("celebrity", 30);
    follow("client-b", "celebrity");
    JsonNode post = createPost("celebrity", "post-key-pull", "pull");
    assertEquals("PULL", post.get("fanoutMode").asText());
    drain();
    assertEquals(0, store.inboxCount(UUID.fromString(post.get("id").asText())));
    mockMvc.perform(get("/api/v1/feed").with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(jsonPath("$.posts[0].id").value(post.get("id").asText()));
  }

  @Test
  void largeFollowerSetRespectsBatchBounds() throws Exception {
    seedFollowers("client-a", 25);
    JsonNode post = createPost("client-a", "post-key-large", "large");
    assertEquals("PUSH", post.get("fanoutMode").asText());
    fanout.apply(jdbc.sql("SELECT payload FROM outbox").query(String.class).single());
    fanout.processJobs(1);
    int afterOne = store.inboxCount(UUID.fromString(post.get("id").asText()));
    assertTrue(afterOne <= 5);
    drainJobs();
    assertEquals(25, store.inboxCount(UUID.fromString(post.get("id").asText())));
  }

  @Test
  void concurrentFollowsAndIdempotentPostsStayUnique() throws Exception {
    CyclicBarrier followBarrier = new CyclicBarrier(2);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      Future<?> firstFollow = pool.submit(() -> {
        followBarrier.await();
        feedService.follow(UserId.parse("client-b"), "client-a");
        return null;
      });
      Future<?> secondFollow = pool.submit(() -> {
        followBarrier.await();
        feedService.follow(UserId.parse("client-c"), "client-a");
        return null;
      });
      firstFollow.get();
      secondFollow.get();
      assertEquals(2, store.followerCount(UserId.parse("client-a")));
      Integer follows = jdbc.sql("SELECT COUNT(*) FROM follows WHERE followee_id = 'client-a'")
          .query(Integer.class)
          .single();
      assertEquals(2, follows);

      CyclicBarrier postBarrier = new CyclicBarrier(2);
      Future<PostView> firstPost = pool.submit(() -> {
        postBarrier.await();
        return feedService.createPost(UserId.parse("client-a"), "same", "PUBLIC", "post-key-race");
      });
      Future<PostView> secondPost = pool.submit(() -> {
        postBarrier.await();
        return feedService.createPost(UserId.parse("client-a"), "same", "PUBLIC", "post-key-race");
      });
      Set<UUID> ids = new HashSet<>();
      ids.add(firstPost.get().id());
      ids.add(secondPost.get().id());
      assertEquals(1, ids.size());
      Integer posts = jdbc.sql("SELECT COUNT(*) FROM posts WHERE author_id = 'client-a'")
          .query(Integer.class)
          .single();
      assertEquals(1, posts);
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void nonAuthorDeleteIsHiddenAndRetryIsIdempotent() throws Exception {
    JsonNode first = createPost("client-a", "post-key-idemp", "same");
    JsonNode retry = createPost("client-a", "post-key-idemp", "same");
    assertEquals(first.get("id").asText(), retry.get("id").asText());
    mockMvc.perform(delete("/api/v1/posts/" + first.get("id").asText())
            .with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(status().isNotFound());
    mockMvc.perform(post("/api/v1/posts")
            .with(httpBasic("client-a", "test-client-a-password"))
            .header("Idempotency-Key", "post-key-idemp")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"text\":\"changed\"}"))
        .andExpect(status().isConflict());
  }

  private void follow(String follower, String followee) throws Exception {
    mockMvc.perform(post("/api/v1/follows/" + followee).with(httpBasic(follower, password(follower))))
        .andExpect(status().isCreated());
  }

  private JsonNode createPost(String user, String key, String text) throws Exception {
    MvcResult result = mockMvc.perform(post("/api/v1/posts")
            .with(httpBasic(user, password(user)))
            .header("Idempotency-Key", key)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"text\":\"" + text + "\"}"))
        .andExpect(status().isCreated())
        .andReturn();
    return mapper.readTree(result.getResponse().getContentAsString());
  }

  private void drain() {
    relay.publishBatch();
    awaitConsumed();
    drainJobs();
  }

  private void drainJobs() {
    for (int i = 0; i < 20; i++) {
      if (fanout.processJobs(10) == 0 && store.pendingFanoutJobs() == 0) {
        return;
      }
    }
    throw new AssertionError("Fan-out jobs did not drain");
  }

  private void awaitConsumed() {
    long deadline = System.nanoTime() + 10_000_000_000L;
    while (System.nanoTime() < deadline) {
      Integer unpublished = jdbc.sql("SELECT COUNT(*) FROM outbox WHERE published_at IS NULL")
          .query(Integer.class)
          .single();
      Integer events = jdbc.sql("SELECT COUNT(*) FROM outbox").query(Integer.class).single();
      Integer consumed = jdbc.sql("SELECT COUNT(*) FROM consumer_inbox").query(Integer.class).single();
      if ((unpublished == null || unpublished == 0) && events != null && consumed != null && consumed >= events) {
        return;
      }
      relay.publishBatch();
      LockSupport.parkNanos(50_000_000L);
    }
    throw new AssertionError("Events were not consumed");
  }

  private void seedFollowers(String author, int count) {
    String prefix = author.equals("celebrity") ? "cel-" : "fan-";
    for (int i = 1; i <= count; i++) {
      String follower = prefix + String.format("%02d", i);
      jdbc.sql("INSERT INTO accounts (user_id, visibility) VALUES (:id, 'PUBLIC') ON CONFLICT DO NOTHING")
          .param("id", follower)
          .update();
      jdbc.sql("""
          INSERT INTO follows (follower_id, followee_id, created_at)
          VALUES (:follower, :author, NOW())
          ON CONFLICT DO NOTHING
          """)
          .param("follower", follower)
          .param("author", author)
          .update();
    }
    jdbc.sql("UPDATE accounts SET follower_count = :count WHERE user_id = :author")
        .param("count", count)
        .param("author", author)
        .update();
  }

  private static String password(String user) {
    return switch (user) {
      case "client-a" -> "test-client-a-password";
      case "client-b" -> "test-client-b-password";
      case "client-c" -> "test-client-c-password";
      case "client-d" -> "test-client-d-password";
      default -> "test-celebrity-password";
    };
  }
}
