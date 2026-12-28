package io.github.systemsdesignchallenger.urlshortener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.redis.testcontainers.RedisContainer;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class UrlShortenerIT {
  @Container
  @ServiceConnection
  static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7");

  @Container
  @ServiceConnection
  static final RedisContainer redis = new RedisContainer("redis:8.10.5");

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private StringRedisTemplate redisTemplate;

  @Autowired
  private JdbcClient jdbc;

  @Autowired
  private ObjectMapper objectMapper;

  @Test
  void createRedirectCachesValueAndHonorsDatabaseUniqueness() throws Exception {
    MvcResult created = mockMvc.perform(post("/api/v1/links")
            .with(httpBasic("owner-a", "test-owner-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"destination\":\"https://example.com/docs\",\"alias\":\"cached1\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.code").value("cached1"))
        .andReturn();
    JsonNode body = objectMapper.readTree(created.getResponse().getContentAsString());
    assertEquals("https://example.com/docs", body.get("destination").asText());

    mockMvc.perform(get("/r/cached1"))
        .andExpect(status().isFound())
        .andExpect(header().string("Location", "https://example.com/docs"))
        .andExpect(header().string("X-Redirect-Source", "database"));
    mockMvc.perform(get("/r/cached1"))
        .andExpect(status().isFound())
        .andExpect(header().string("X-Redirect-Source", "cache"));

    String cached = redisTemplate.opsForValue().get("urlshortener:link:cached1");
    assertNotNull(cached);
    assertTrue(cached.contains("https://example.com/docs"));
    Long ttl = redisTemplate.getExpire("urlshortener:link:cached1");
    assertNotNull(ttl);
    assertTrue(ttl > 0 && ttl <= 30);

    mockMvc.perform(post("/api/v1/links")
            .with(httpBasic("owner-b", "test-owner-b-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"destination\":\"https://example.com/other\",\"alias\":\"cached1\"}"))
        .andExpect(status().isConflict());

    Integer unique = jdbc.sql("SELECT COUNT(*) FROM links WHERE code = 'cached1'").query(Integer.class).single();
    assertEquals(1, unique);
  }

  @Test
  void negativeCacheIsBriefAndClearedWhenTheAliasIsCreated() throws Exception {
    mockMvc.perform(get("/r/later1")).andExpect(status().isNotFound());
    assertEquals("NEG", redisTemplate.opsForValue().get("urlshortener:link:later1"));
    Long ttl = redisTemplate.getExpire("urlshortener:link:later1");
    assertNotNull(ttl);
    assertTrue(ttl > 0 && ttl <= 2);

    mockMvc.perform(post("/api/v1/links")
            .with(httpBasic("owner-a", "test-owner-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"destination\":\"https://example.com/later\",\"alias\":\"later1\"}"))
        .andExpect(status().isCreated());
    mockMvc.perform(get("/r/later1"))
        .andExpect(status().isFound())
        .andExpect(header().string("Location", "https://example.com/later"));
  }

  @Test
  void ownerIsolationExpiryAndCacheInvalidation() throws Exception {
    mockMvc.perform(post("/api/v1/links")
            .with(httpBasic("owner-a", "test-owner-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"destination\":\"https://example.com/owned\",\"alias\":\"owned1\"}"))
        .andExpect(status().isCreated());

    mockMvc.perform(get("/api/v1/links").with(httpBasic("owner-b", "test-owner-b-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[?(@.code=='owned1')]").isEmpty());
    mockMvc.perform(delete("/api/v1/links/owned1").with(httpBasic("owner-b", "test-owner-b-password")))
        .andExpect(status().isNotFound());

    mockMvc.perform(get("/r/owned1")).andExpect(status().isFound());
    mockMvc.perform(put("/api/v1/links/owned1")
            .with(httpBasic("owner-a", "test-owner-a-password"))
            .header("If-Match", "0")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"destination\":\"https://example.com/moved\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.version").value(1));
    mockMvc.perform(get("/r/owned1"))
        .andExpect(status().isFound())
        .andExpect(header().string("Location", "https://example.com/moved"));

    mockMvc.perform(delete("/api/v1/links/owned1").with(httpBasic("owner-a", "test-owner-a-password")))
        .andExpect(status().isNoContent());
    assertTrue(Boolean.FALSE.equals(redisTemplate.hasKey("urlshortener:link:owned1")));
    mockMvc.perform(get("/r/owned1")).andExpect(status().isGone());

    jdbc.sql("""
            INSERT INTO links (code, owner_id, destination, status, version, created_at, updated_at, expires_at)
            VALUES ('expired1', 'owner-a', 'https://example.com/old', 'ACTIVE', 0, NOW(), NOW(), NOW() - INTERVAL '1 minute')
            """)
        .update();
    mockMvc.perform(get("/r/expired1")).andExpect(status().isGone());
  }

  @Test
  void simultaneousAliasCreateProducesOneWinner() throws Exception {
    ExecutorService pool = Executors.newFixedThreadPool(2);
    CountDownLatch start = new CountDownLatch(1);
    try {
      Future<Integer> first = pool.submit(() -> createAlias(start, "owner-a", "test-owner-a-password"));
      Future<Integer> second = pool.submit(() -> createAlias(start, "owner-b", "test-owner-b-password"));
      start.countDown();
      List<Integer> statuses = List.of(first.get(5, TimeUnit.SECONDS), second.get(5, TimeUnit.SECONDS));
      assertEquals(1, statuses.stream().filter(status -> status == 201).count());
      assertEquals(1, statuses.stream().filter(status -> status == 409).count());
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void openApiListsTheVersionedPaths() throws Exception {
    mockMvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/links']").exists())
        .andExpect(jsonPath("$.paths['/r/{code}']").exists());
  }

  @Test
  void unsafeDestinationIsRejectedBeforeInsert() throws Exception {
    mockMvc.perform(post("/api/v1/links")
            .with(httpBasic("owner-a", "test-owner-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"destination\":\"javascript:alert(1)\"}"))
        .andExpect(status().isBadRequest());
    Integer count = jdbc.sql("SELECT COUNT(*) FROM links WHERE destination LIKE 'javascript:%'")
        .query(Integer.class)
        .single();
    assertEquals(0, count);
  }

  private int createAlias(CountDownLatch start, String user, String password) throws Exception {
    start.await(2, TimeUnit.SECONDS);
    return mockMvc.perform(post("/api/v1/links")
            .with(httpBasic(user, password))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"destination\":\"https://example.com/race\",\"alias\":\"race01\"}"))
        .andReturn()
        .getResponse()
        .getStatus();
  }
}
