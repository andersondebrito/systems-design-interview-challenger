package io.github.systemsdesignchallenger.ratelimiter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.redis.testcontainers.RedisContainer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class RateLimiterIT {
  @Container
  @ServiceConnection
  static final RedisContainer redis = new RedisContainer("redis:8.10.5");

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private StringRedisTemplate redisTemplate;

  @BeforeEach
  void clearBuckets() {
    redisTemplate.getConnectionFactory().getConnection().serverCommands().flushDb();
  }

  @Test
  void firstRequestAndIndependentClients() throws Exception {
    mockMvc.perform(post("/api/v1/admissions")
            .with(httpBasic("client-a", "test-client-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"policy\":\"demo\",\"cost\":1}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.remaining").value(4))
        .andExpect(header().string("RateLimit-Limit", "5"));

    mockMvc.perform(post("/api/v1/admissions")
            .with(httpBasic("client-b", "test-client-b-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"policy\":\"demo\",\"cost\":1}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.remaining").value(4));
  }

  @Test
  void concurrentBurstCannotExceedCapacity() throws Exception {
    int clients = 16;
    ExecutorService pool = Executors.newFixedThreadPool(clients);
    CountDownLatch start = new CountDownLatch(1);
    AtomicInteger allowed = new AtomicInteger();
    AtomicInteger denied = new AtomicInteger();
    try {
      List<Future<?>> futures = new ArrayList<>();
      for (int i = 0; i < clients; i++) {
        futures.add(pool.submit(() -> {
          start.await(2, TimeUnit.SECONDS);
          int status = mockMvc.perform(post("/api/v1/admissions")
                  .with(httpBasic("client-a", "test-client-a-password"))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"policy\":\"burst\",\"cost\":1}"))
              .andReturn()
              .getResponse()
              .getStatus();
          if (status == 200) {
            allowed.incrementAndGet();
          } else if (status == 429) {
            denied.incrementAndGet();
          }
          return null;
        }));
      }
      start.countDown();
      for (Future<?> future : futures) {
        future.get(5, TimeUnit.SECONDS);
      }
    } finally {
      pool.shutdownNow();
    }
    assertEquals(8, allowed.get());
    assertEquals(8, denied.get());
  }

  @Test
  void refillAfterRewindingTheStoredTimestamp() throws Exception {
    for (int i = 0; i < 5; i++) {
      mockMvc.perform(post("/api/v1/admissions")
              .with(httpBasic("client-b", "test-client-b-password"))
              .contentType(MediaType.APPLICATION_JSON)
              .content("{\"policy\":\"demo\",\"cost\":1}"))
          .andExpect(status().isOk());
    }
    mockMvc.perform(post("/api/v1/admissions")
            .with(httpBasic("client-b", "test-client-b-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"policy\":\"demo\",\"cost\":1}"))
        .andExpect(status().isTooManyRequests())
        .andExpect(header().string("Retry-After", "1"));

    String key = "rl:{client-b:demo}";
    String ts = redisTemplate.opsForHash().get(key, "ts").toString();
    long rewound = Long.parseLong(ts) - 2_000_000L;
    redisTemplate.opsForHash().put(key, "ts", Long.toString(rewound));

    mockMvc.perform(post("/api/v1/admissions")
            .with(httpBasic("client-b", "test-client-b-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"policy\":\"demo\",\"cost\":1}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.allowed").value(true));
  }

  @Test
  void sampleEndpointIsEnforcedAndOpenApiIsPublished() throws Exception {
    mockMvc.perform(get("/api/v1/sample").with(httpBasic("client-a", "test-client-a-password")))
        .andExpect(status().isOk())
        .andExpect(header().string("RateLimit-Policy", "sample"));
    mockMvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/admissions']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/sample']").exists());
  }

  @Test
  void twoClientDemoLeavesTheSecondClientIndependent() throws Exception {
    int allowedA = 0;
    int deniedA = 0;
    for (int i = 0; i < 6; i++) {
      int status = mockMvc.perform(post("/api/v1/admissions")
              .with(httpBasic("client-a", "test-client-a-password"))
              .contentType(MediaType.APPLICATION_JSON)
              .content("{\"policy\":\"demo\",\"cost\":1}"))
          .andReturn()
          .getResponse()
          .getStatus();
      if (status == 200) {
        allowedA++;
      } else if (status == 429) {
        deniedA++;
      }
    }
    int statusB = mockMvc.perform(post("/api/v1/admissions")
            .with(httpBasic("client-b", "test-client-b-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"policy\":\"demo\",\"cost\":1}"))
        .andReturn()
        .getResponse()
        .getStatus();
    assertEquals(5, allowedA);
    assertEquals(1, deniedA);
    assertEquals(200, statusB);
  }
}
