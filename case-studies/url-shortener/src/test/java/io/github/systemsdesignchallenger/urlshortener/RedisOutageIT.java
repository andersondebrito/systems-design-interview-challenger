package io.github.systemsdesignchallenger.urlshortener;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.redis.testcontainers.RedisContainer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class RedisOutageIT {
  @Container
  @ServiceConnection
  static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7");

  @Container
  @ServiceConnection
  static final RedisContainer redis = new RedisContainer("redis:8.10.5");

  @Autowired
  private MockMvc mockMvc;

  @Test
  void redirectFallsBackToPostgresWhenRedisStops() throws Exception {
    mockMvc.perform(post("/api/v1/links")
            .with(httpBasic("owner-a", "test-owner-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"destination\":\"https://example.com/fallback\",\"alias\":\"fallbk1\"}"))
        .andExpect(status().isCreated());
    mockMvc.perform(get("/r/fallbk1"))
        .andExpect(status().isFound())
        .andExpect(header().string("X-Redirect-Source", "database"));

    redis.stop();

    mockMvc.perform(get("/r/fallbk1"))
        .andExpect(status().isFound())
        .andExpect(header().string("Location", "https://example.com/fallback"))
        .andExpect(header().string("X-Redirect-Source", "database"));
  }
}
