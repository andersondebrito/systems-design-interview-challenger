package io.github.systemsdesignchallenger.dispatch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.redis.testcontainers.RedisContainer;
import io.github.systemsdesignchallenger.dispatch.application.DispatchService;
import io.github.systemsdesignchallenger.dispatch.application.GeoIndex;
import io.github.systemsdesignchallenger.dispatch.domain.DistanceMath;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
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
class RideDispatchIT {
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

  @Autowired
  private JdbcClient jdbc;

  @Autowired
  private DispatchService dispatch;

  @Autowired
  private GeoIndex geoIndex;

  @Autowired
  private StringRedisTemplate redisTemplate;

  @BeforeEach
  void reset() {
    jdbc.sql("DELETE FROM idempotency_records").update();
    jdbc.sql("DELETE FROM location_receipts").update();
    jdbc.sql("DELETE FROM rides").update();
    jdbc.sql("DELETE FROM driver_locations").update();
    jdbc.sql("""
        UPDATE drivers
        SET status = 'AVAILABLE', assigned_ride_id = NULL, offered_ride_id = NULL, offer_generation = 0
        """).update();
    redisTemplate.delete("dispatch:drivers");
  }

  @Test
  void nearbyDriverIsOfferedAndCanAccept() throws Exception {
    updateLocation("driver-a", 0.0, 0.0, 1);
    updateLocation("driver-b", north(0.01), 0.0, 1);
    JsonNode ride = createRide("rider-a", "ride-key-near", 0.0, 0.0);
    assertEquals("OFFERED", ride.get("status").asText());
    assertEquals("driver-a", ride.get("offeredDriverId").asText());
    mockMvc.perform(get("/api/v1/drivers/me/offers").with(httpBasic("driver-a", "test-driver-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.rideId").value(ride.get("id").asText()));
    mockMvc.perform(get("/api/v1/drivers/me/offers").with(httpBasic("driver-b", "test-driver-b-password")))
        .andExpect(status().isNotFound());
    mockMvc.perform(post("/api/v1/rides/" + ride.get("id").asText() + "/accept")
            .with(httpBasic("driver-a", "test-driver-a-password"))
            .header("Idempotency-Key", "accept-key-1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ASSIGNED"));
    mockMvc.perform(post("/api/v1/rides/" + ride.get("id").asText() + "/complete")
            .with(httpBasic("driver-a", "test-driver-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"));
  }

  @Test
  void staleLocationIsIgnoredAndRadiusBoundaryIsEnforced() throws Exception {
    updateLocation("driver-a", 0.0, 0.0, 2);
    mockMvc.perform(post("/api/v1/drivers/me/location")
            .with(httpBasic("driver-a", "test-driver-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content(locationJson(0.01, 0.0, 1)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accepted").value(false))
        .andExpect(jsonPath("$.reason").value("STALE"));
    Double storedLat = jdbc.sql("SELECT latitude FROM driver_locations WHERE driver_id = 'driver-a'")
        .query(Double.class)
        .single();
    assertEquals(0.0, storedLat);

    updateLocation("driver-a", north(5000.0), 0.0, 3);
    updateLocation("driver-b", north(1999.0), 0.0, 1);
    JsonNode inside = createRide("rider-a", "ride-key-in", 0.0, 0.0);
    assertEquals("driver-b", inside.get("offeredDriverId").asText());
    mockMvc.perform(post("/api/v1/rides/" + inside.get("id").asText() + "/cancel")
            .with(httpBasic("rider-a", "test-rider-a-password")))
        .andExpect(status().isOk());

    jdbc.sql("DELETE FROM driver_locations WHERE driver_id = 'driver-b'").update();
    redisTemplate.delete("dispatch:drivers");
    dispatch.rebuildIndex();
    updateLocation("driver-c", north(2001.0), 0.0, 1);
    JsonNode outside = createRide("rider-b", "ride-key-out", 0.0, 0.0);
    assertEquals("REQUESTED", outside.get("status").asText());
    assertTrue(outside.get("offeredDriverId").isNull());
  }

  @Test
  void expiredOfferIsDeniedAndUnauthorizedReadIsHidden() throws Exception {
    updateLocation("driver-a", 0.0, 0.0, 1);
    JsonNode ride = createRide("rider-a", "ride-key-exp", 0.0, 0.0);
    jdbc.sql("UPDATE rides SET offer_expires_at = now() - interval '1 second' WHERE id = :id")
        .param("id", UUID.fromString(ride.get("id").asText()))
        .update();
    mockMvc.perform(post("/api/v1/rides/" + ride.get("id").asText() + "/accept")
            .with(httpBasic("driver-a", "test-driver-a-password"))
            .header("Idempotency-Key", "accept-key-exp"))
        .andExpect(status().isConflict());
    mockMvc.perform(get("/api/v1/rides/" + ride.get("id").asText())
            .with(httpBasic("rider-b", "test-rider-b-password")))
        .andExpect(status().isNotFound());
    mockMvc.perform(get("/api/v1/rides/" + ride.get("id").asText())
            .with(httpBasic("driver-b", "test-driver-b-password")))
        .andExpect(status().isNotFound());
    dispatch.cleanup();
    String status = jdbc.sql("SELECT status FROM rides WHERE id = :id")
        .param("id", UUID.fromString(ride.get("id").asText()))
        .query(String.class)
        .single();
    assertTrue(status.equals("OFFERED") || status.equals("REQUESTED") || status.equals("EXPIRED"));
  }

  @Test
  void concurrentCreatesCannotDoubleBookADriver() throws Exception {
    updateLocation("driver-a", 0.0, 0.0, 1);
    CyclicBarrier start = new CyclicBarrier(2);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      Future<JsonNode> first = pool.submit(() -> {
        start.await();
        return createRide("rider-a", "ride-key-c1", 0.0, 0.0);
      });
      Future<JsonNode> second = pool.submit(() -> {
        start.await();
        return createRide("rider-b", "ride-key-c2", 0.0, 0.0);
      });
      List<JsonNode> rides = List.of(first.get(), second.get());
      long offered = rides.stream().filter(ride -> "OFFERED".equals(ride.get("status").asText())).count();
      assertEquals(1, offered);
      Integer offeredDrivers = jdbc.sql("""
              SELECT count(*) FROM rides WHERE status = 'OFFERED' AND offered_driver_id = 'driver-a'
              """).query(Integer.class).single();
      assertEquals(1, offeredDrivers);
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void rebuildRestoresIndexFromSqlTruth() throws Exception {
    updateLocation("driver-a", 0.0, 0.0, 1);
    updateLocation("driver-b", 0.001, 0.0, 1);
    redisTemplate.delete("dispatch:drivers");
    mockMvc.perform(post("/api/v1/ops/rebuild-index").with(httpBasic("operator", "test-operator-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.indexedDrivers").value(2));
    JsonNode ride = createRide("rider-a", "ride-key-rebuild", 0.0, 0.0);
    assertEquals("OFFERED", ride.get("status").asText());
    assertTrue(geoIndex.available());
    mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
  }

  private void updateLocation(String driver, double lat, double lon, long sequence) throws Exception {
    mockMvc.perform(post("/api/v1/drivers/me/location")
            .with(httpBasic(driver, "test-" + driver + "-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content(locationJson(lat, lon, sequence)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accepted").value(true));
  }

  private JsonNode createRide(String rider, String key, double lat, double lon) throws Exception {
    MvcResult result = mockMvc.perform(post("/api/v1/rides")
            .with(httpBasic(rider, "test-" + rider + "-password"))
            .header("Idempotency-Key", key)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"pickupLatitude\":" + lat + ",\"pickupLongitude\":" + lon + "}"))
        .andExpect(status().isCreated())
        .andReturn();
    return mapper.readTree(result.getResponse().getContentAsString());
  }

  private static String locationJson(double lat, double lon, long sequence) {
    return "{\"latitude\":" + lat + ",\"longitude\":" + lon + ",\"sequence\":" + sequence
        + ",\"recordedAt\":\"" + Instant.now() + "\"}";
  }

  private static double north(double meters) {
    return Math.toDegrees(meters / DistanceMath.EARTH_RADIUS_METERS);
  }
}
