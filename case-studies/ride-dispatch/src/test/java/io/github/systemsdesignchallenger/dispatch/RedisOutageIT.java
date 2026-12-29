package io.github.systemsdesignchallenger.dispatch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.redis.testcontainers.RedisContainer;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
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
class RedisOutageIT {
  @Container
  @ServiceConnection
  static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7");

  @Container
  @ServiceConnection
  static final RedisContainer redis = new RedisContainer("redis:8.10.5");

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ObjectMapper mapper;

  @Test
  void nearbySearchFallsBackToSqlWhenRedisStops() throws Exception {
    mockMvc.perform(post("/api/v1/drivers/me/location")
            .with(httpBasic("driver-a", "test-driver-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"latitude\":0.0,\"longitude\":0.0,\"sequence\":1,\"recordedAt\":\""
                + Instant.now() + "\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accepted").value(true));

    redis.stop();

    MvcResult result = mockMvc.perform(post("/api/v1/rides")
            .with(httpBasic("rider-a", "test-rider-a-password"))
            .header("Idempotency-Key", "ride-key-outage")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"pickupLatitude\":0.0,\"pickupLongitude\":0.0}"))
        .andExpect(status().isCreated())
        .andReturn();
    JsonNode ride = mapper.readTree(result.getResponse().getContentAsString());
    assertEquals("OFFERED", ride.get("status").asText());
    assertEquals("driver-a", ride.get("offeredDriverId").asText());

    mockMvc.perform(post("/api/v1/ops/rebuild-index").with(httpBasic("operator", "test-operator-password")))
        .andExpect(status().isServiceUnavailable());
  }
}
