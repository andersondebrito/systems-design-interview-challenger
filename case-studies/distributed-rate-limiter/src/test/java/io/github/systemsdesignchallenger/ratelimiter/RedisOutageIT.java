package io.github.systemsdesignchallenger.ratelimiter;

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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class RedisOutageIT {
  @Container
  @ServiceConnection
  static final RedisContainer redis = new RedisContainer("redis:8.10.5");

  @Autowired
  private MockMvc mockMvc;

  @Test
  void failClosedReturns503AndFailOpenAllowsThenRecovers() throws Exception {
    mockMvc.perform(post("/api/v1/admissions")
            .with(httpBasic("client-a", "test-client-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"policy\":\"demo\",\"cost\":1}"))
        .andExpect(status().isOk());

    redis.getDockerClient().pauseContainerCmd(redis.getContainerId()).exec();
    try {
      mockMvc.perform(post("/api/v1/admissions")
              .with(httpBasic("client-a", "test-client-a-password"))
              .contentType(MediaType.APPLICATION_JSON)
              .content("{\"policy\":\"demo\",\"cost\":1}"))
          .andExpect(status().isServiceUnavailable());
      mockMvc.perform(get("/api/v1/sample").with(httpBasic("client-a", "test-client-a-password")))
          .andExpect(status().isServiceUnavailable());
      mockMvc.perform(get("/api/v1/low-risk").with(httpBasic("client-a", "test-client-a-password")))
          .andExpect(status().isOk())
          .andExpect(header().string("X-RateLimit-Fallback", "fail-open"));
    } finally {
      redis.getDockerClient().unpauseContainerCmd(redis.getContainerId()).exec();
    }

    long deadline = System.nanoTime() + java.time.Duration.ofSeconds(5).toNanos();
    int status = 0;
    while (System.nanoTime() < deadline) {
      status = mockMvc.perform(post("/api/v1/admissions")
              .with(httpBasic("client-a", "test-client-a-password"))
              .contentType(MediaType.APPLICATION_JSON)
              .content("{\"policy\":\"demo\",\"cost\":1}"))
          .andReturn()
          .getResponse()
          .getStatus();
      if (status == 200) {
        break;
      }
      java.util.concurrent.locks.LockSupport.parkNanos(java.time.Duration.ofMillis(50).toNanos());
    }
    org.junit.jupiter.api.Assertions.assertEquals(200, status);
  }
}
