package io.github.systemsdesignchallenger.video;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.video.application.OutboxRelay;
import io.github.systemsdesignchallenger.video.application.TranscodeService;
import io.github.systemsdesignchallenger.video.application.TranscodeSwitch;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.MinIOContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class VideoDeliveryIT {
  @Container
  @ServiceConnection
  static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7");

  @Container
  static final MinIOContainer silo = new MinIOContainer(
          DockerImageName.parse("pgsty/silo:RELEASE.2026-12-16T00-00-00Z").asCompatibleSubstituteFor("minio/minio"))
      .withUserName("video")
      .withPassword("video-local-only-secret");

  @DynamicPropertySource
  static void s3Properties(DynamicPropertyRegistry registry) {
    registry.add("app.s3.endpoint", silo::getS3URL);
    registry.add("app.s3.access-key", silo::getUserName);
    registry.add("app.s3.secret-key", silo::getPassword);
  }

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ObjectMapper mapper;

  @Autowired
  private JdbcClient jdbc;

  @Autowired
  private OutboxRelay relay;

  @Autowired
  private TranscodeService transcoder;

  @Autowired
  private TranscodeSwitch transcodeSwitch;

  private final HttpClient http = HttpClient.newHttpClient();

  @BeforeEach
  void reset() {
    jdbc.sql("DELETE FROM processed_jobs").update();
    jdbc.sql("DELETE FROM outbox").update();
    jdbc.sql("DELETE FROM asset_idempotency").update();
    jdbc.sql("DELETE FROM assets").update();
  }

  @Test
  void uploadCompletePlaybackAndSimulatedReady() throws Exception {
    byte[] media = SyntheticMedia.mp4();
    JsonNode session = create("owner-a", "clip-a", media.length, "upload-ready-1");
    put(session.get("uploadUrl").asText(), media, "video/mp4");
    UUID id = UUID.fromString(session.get("id").asText());

    mockMvc.perform(post("/api/v1/assets/" + id + "/complete").with(ownerA()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PROCESSING"));
    mockMvc.perform(post("/api/v1/assets/" + id + "/complete").with(ownerA()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PROCESSING"));

    relay.publishBatch();
    mockMvc.perform(get("/api/v1/assets/" + id).with(ownerA()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("READY"))
        .andExpect(jsonPath("$.transcoder").value("simulated"));

    MvcResult playback = mockMvc.perform(get("/api/v1/assets/" + id + "/playback").with(ownerA()))
        .andExpect(status().isOk())
        .andReturn();
    String url = mapper.readTree(playback.getResponse().getContentAsString()).get("playbackUrl").asText();
    HttpResponse<byte[]> downloaded = http.send(
        HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    assertEquals(200, downloaded.statusCode());
    assertEquals(media.length, downloaded.body().length);

    mockMvc.perform(get("/api/v1/assets/" + id + "/playback").with(ownerB()))
        .andExpect(status().isNotFound());
    mockMvc.perform(get("/api/v1/assets/" + id + "/playback"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void missingWrongAndOversizeObjectsAreRejected() throws Exception {
    byte[] media = SyntheticMedia.mp4();
    JsonNode missing = create("owner-a", "missing", media.length, "upload-missing-1");
    mockMvc.perform(post("/api/v1/assets/" + missing.get("id").asText() + "/complete").with(ownerA()))
        .andExpect(status().isConflict());

    JsonNode wrong = create("owner-a", "wrong", media.length, "upload-wrong-1");
    put(wrong.get("uploadUrl").asText(), "not-an-mp4-object-bytes!!!!".getBytes(), "video/mp4");
    mockMvc.perform(post("/api/v1/assets/" + wrong.get("id").asText() + "/complete").with(ownerA()))
        .andExpect(status().isBadRequest());

    JsonNode oversize = create("owner-a", "oversize", media.length, "upload-oversize-1");
    byte[] huge = new byte[media.length + 8];
    System.arraycopy(media, 0, huge, 0, media.length);
    put(oversize.get("uploadUrl").asText(), huge, "video/mp4");
    mockMvc.perform(post("/api/v1/assets/" + oversize.get("id").asText() + "/complete").with(ownerA()))
        .andExpect(status().isBadRequest());
  }

  @Test
  void playbackUrlExpiresAndDeleteCleansUp() throws Exception {
    byte[] media = SyntheticMedia.mp4();
    JsonNode session = create("owner-a", "expire", media.length, "upload-expire-1");
    put(session.get("uploadUrl").asText(), media, "video/mp4");
    UUID id = UUID.fromString(session.get("id").asText());
    mockMvc.perform(post("/api/v1/assets/" + id + "/complete").with(ownerA())).andExpect(status().isOk());
    relay.publishBatch();

    MvcResult playback = mockMvc.perform(get("/api/v1/assets/" + id + "/playback").with(ownerA()))
        .andExpect(status().isOk())
        .andReturn();
    String url = mapper.readTree(playback.getResponse().getContentAsString()).get("playbackUrl").asText();
    assertEquals(200, http.send(HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofByteArray()).statusCode());
    awaitExpired(url);

    mockMvc.perform(delete("/api/v1/assets/" + id).with(ownerA()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("DELETED"));
    mockMvc.perform(get("/api/v1/assets/" + id).with(ownerA())).andExpect(status().isNotFound());
    mockMvc.perform(get("/api/v1/assets/" + id + "/playback").with(ownerA())).andExpect(status().isNotFound());
    HttpResponse<byte[]> afterDelete = http.send(
        HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    assertTrue(afterDelete.statusCode() == 403 || afterDelete.statusCode() == 404);
  }

  @Test
  void duplicateTranscodeAndFailureThenRetry() throws Exception {
    byte[] media = SyntheticMedia.mp4();
    JsonNode session = create("owner-a", "retry", media.length, "upload-retry-1");
    put(session.get("uploadUrl").asText(), media, "video/mp4");
    UUID id = UUID.fromString(session.get("id").asText());
    mockMvc.perform(post("/api/v1/assets/" + id + "/complete").with(ownerA())).andExpect(status().isOk());

    transcodeSwitch.failNext();
    relay.publishBatch();
    mockMvc.perform(get("/api/v1/assets/" + id).with(ownerA()))
        .andExpect(jsonPath("$.status").value("PROCESSING"));
    relay.publishBatch();
    relay.publishBatch();
    mockMvc.perform(get("/api/v1/assets/" + id).with(ownerA()))
        .andExpect(jsonPath("$.status").value("READY"));

    transcoder.process(id);
    transcoder.process(id);
    Integer manifests = jdbc.sql("SELECT COUNT(*) FROM processed_jobs WHERE asset_id = :id")
        .param("id", id)
        .query(Integer.class)
        .single();
    assertEquals(1, manifests);
  }

  @Test
  void concurrentCreatesKeepDistinctAssets() throws Exception {
    byte[] media = SyntheticMedia.mp4();
    CountDownLatch start = new CountDownLatch(1);
    try (var pool = Executors.newFixedThreadPool(2)) {
      Future<String> first = pool.submit(() -> {
        start.await(2, TimeUnit.SECONDS);
        return create("owner-a", "one", media.length, "upload-conc-1").get("id").asText();
      });
      Future<String> second = pool.submit(() -> {
        start.await(2, TimeUnit.SECONDS);
        return create("owner-a", "two", media.length, "upload-conc-2").get("id").asText();
      });
      start.countDown();
      assertFalse(first.get(5, TimeUnit.SECONDS).equals(second.get(5, TimeUnit.SECONDS)));
    }
  }

  private JsonNode create(String user, String title, int size, String key) throws Exception {
    MvcResult result = mockMvc.perform(post("/api/v1/assets")
            .with(httpBasic(user, user.equals("owner-a") ? "test-owner-a-password" : "test-owner-b-password"))
            .header("Idempotency-Key", key)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"title\":\"" + title + "\",\"contentType\":\"video/mp4\",\"sizeBytes\":" + size + "}"))
        .andExpect(status().isCreated())
        .andReturn();
    return mapper.readTree(result.getResponse().getContentAsString());
  }

  private void put(String url, byte[] body, String contentType) throws Exception {
    HttpResponse<String> response = http.send(
        HttpRequest.newBuilder(URI.create(url))
            .header("Content-Type", contentType)
            .PUT(HttpRequest.BodyPublishers.ofByteArray(body))
            .build(),
        HttpResponse.BodyHandlers.ofString());
    assertEquals(200, response.statusCode(), response.body());
  }

  private void awaitExpired(String url) throws Exception {
    long deadline = System.nanoTime() + Duration.ofSeconds(8).toNanos();
    while (System.nanoTime() < deadline) {
      int status = http.send(HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofByteArray())
          .statusCode();
      if (status == 403) {
        return;
      }
      LockSupport.parkNanos(Duration.ofMillis(200).toNanos());
    }
    throw new AssertionError("Playback URL did not expire");
  }

  private static org.springframework.test.web.servlet.request.RequestPostProcessor ownerA() {
    return httpBasic("owner-a", "test-owner-a-password");
  }

  private static org.springframework.test.web.servlet.request.RequestPostProcessor ownerB() {
    return httpBasic("owner-b", "test-owner-b-password");
  }
}
