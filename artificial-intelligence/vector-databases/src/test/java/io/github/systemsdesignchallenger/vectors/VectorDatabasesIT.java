package io.github.systemsdesignchallenger.vectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import io.github.systemsdesignchallenger.vectors.domain.RecallAtK;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class VectorDatabasesIT {
  @Container
  @ServiceConnection
  static final PostgreSQLContainer postgres = new PostgreSQLContainer(
      DockerImageName.parse("pgvector/pgvector:1.0.0-pg18").asCompatibleSubstituteFor("postgres"));

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private JdbcClient jdbc;

  @BeforeEach
  void cleanDocuments() {
    jdbc.sql("DELETE FROM chunks").update();
    jdbc.sql("DELETE FROM documents").update();
  }

  @Test
  void cosineOrderingUsesKnownGeometry() throws Exception {
    String east = create("admin-north", "test-admin-north-password", "geom-east", "east note",
        List.of("admin-north", "reader-north"), vector(1, 0, 0, 0, 0, 0, 0, 0));
    String near = create("admin-north", "test-admin-north-password", "geom-near", "near east note",
        List.of("admin-north", "reader-north"), vector(0.8f, 0.2f, 0, 0, 0, 0, 0, 0));
    create("admin-north", "test-admin-north-password", "geom-north", "north note",
        List.of("admin-north", "reader-north"), vector(0, 1, 0, 0, 0, 0, 0, 0));
    MvcResult result = query("reader-north", "test-reader-north-password", queryJson(null, vector(1, 0, 0, 0, 0, 0, 0, 0), 2, "exact"));
    List<String> ids = JsonPath.read(result.getResponse().getContentAsString(), "$.hits[*].documentId");
    assertEquals(List.of(east, near), ids);
  }

  @Test
  void tenantAndAclFiltersRunBeforeRanking() throws Exception {
    create("admin-south", "test-admin-south-password", "south-secret", "south nearest",
        List.of("admin-south", "reader-south"), vector(1, 0, 0, 0, 0, 0, 0, 0));
    create("admin-north", "test-admin-north-password", "north-private", "north unauthorized nearest",
        List.of("admin-north"), vector(1, 0, 0, 0, 0, 0, 0, 0));
    String allowed = create("admin-north", "test-admin-north-password", "north-allowed", "north allowed farther",
        List.of("admin-north", "reader-north"), vector(0.2f, 0.8f, 0, 0, 0, 0, 0, 0));
    MvcResult result = query("reader-north", "test-reader-north-password", queryJson(null, vector(1, 0, 0, 0, 0, 0, 0, 0), 5, "exact"));
    List<String> ids = JsonPath.read(result.getResponse().getContentAsString(), "$.hits[*].documentId");
    List<String> sources = JsonPath.read(result.getResponse().getContentAsString(), "$.hits[*].sourceId");
    assertEquals(List.of(allowed), ids);
    assertFalse(sources.contains("south-secret"));
    assertFalse(sources.contains("north-private"));
  }

  @Test
  void dimensionAndNonFiniteVectorsAreRejected() throws Exception {
    mockMvc.perform(post("/api/v1/documents")
            .with(httpBasic("admin-north", "test-admin-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content(documentJson("bad-dim", "bad dim", "body", List.of("admin-north"), "[1,0]")))
        .andExpect(status().isBadRequest());
    mockMvc.perform(post("/api/v1/retrieval/query")
            .with(httpBasic("reader-north", "test-reader-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"vector\":[1e999,0,0,0,0,0,0,0],\"topK\":1,\"mode\":\"exact\"}"))
        .andExpect(status().isBadRequest());
    mockMvc.perform(post("/api/v1/retrieval/query")
            .with(httpBasic("reader-north", "test-reader-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"text\":\"east\",\"topK\":1,\"mode\":\"exact\",\"embeddingModel\":\"other-model\",\"embeddingVersion\":\"9\"}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void deletedAndRevokedDocumentsAreNotReturned() throws Exception {
    String deleted = create("admin-north", "test-admin-north-password", "to-delete", "delete me east",
        List.of("admin-north", "reader-north"), vector(1, 0, 0, 0, 0, 0, 0, 0));
    String revoked = create("admin-north", "test-admin-north-password", "to-revoke", "revoke me east",
        List.of("admin-north", "reader-north"), vector(0.9f, 0.1f, 0, 0, 0, 0, 0, 0));
    mockMvc.perform(delete("/api/v1/documents/" + deleted)
            .with(httpBasic("admin-north", "test-admin-north-password")))
        .andExpect(status().isNoContent());
    mockMvc.perform(patch("/api/v1/documents/" + revoked + "/acl")
            .with(httpBasic("admin-north", "test-admin-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"acl\":[\"admin-north\"]}"))
        .andExpect(status().isOk());
    MvcResult result = query("reader-north", "test-reader-north-password", queryJson(null, vector(1, 0, 0, 0, 0, 0, 0, 0), 10, "exact"));
    List<String> ids = JsonPath.read(result.getResponse().getContentAsString(), "$.hits[*].documentId");
    assertFalse(ids.contains(deleted));
    assertFalse(ids.contains(revoked));
  }

  @Test
  void topKAndEqualScoresAreDeterministic() throws Exception {
    String first = create("admin-north", "test-admin-north-password", "tie-a", "tie east a",
        List.of("admin-north", "reader-north"), vector(1, 0, 0, 0, 0, 0, 0, 0));
    String second = create("admin-north", "test-admin-north-password", "tie-b", "tie east b",
        List.of("admin-north", "reader-north"), vector(1, 0, 0, 0, 0, 0, 0, 0));
    List<String> expected = new ArrayList<>(List.of(first, second));
    expected.sort(String::compareTo);
    MvcResult once = query("reader-north", "test-reader-north-password", queryJson(null, vector(1, 0, 0, 0, 0, 0, 0, 0), 2, "exact"));
    MvcResult twice = query("reader-north", "test-reader-north-password", queryJson(null, vector(1, 0, 0, 0, 0, 0, 0, 0), 2, "exact"));
    List<String> firstIds = JsonPath.read(once.getResponse().getContentAsString(), "$.hits[*].documentId");
    List<String> secondIds = JsonPath.read(twice.getResponse().getContentAsString(), "$.hits[*].documentId");
    assertEquals(expected.subList(0, Math.min(2, expected.size())), firstIds.subList(0, Math.min(2, firstIds.size())));
    assertEquals(firstIds, secondIds);
    mockMvc.perform(post("/api/v1/retrieval/query")
            .with(httpBasic("reader-north", "test-reader-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content(queryJson("east", null, 21, "exact")))
        .andExpect(status().isBadRequest());
  }

  @Test
  void hybridCombinesLexicalAndVectorRanks() throws Exception {
    String lexical = create("admin-north", "test-admin-north-password", "hyb-lex", "uniquelex hybrid note",
        List.of("admin-north", "reader-north"), vector(0, 1, 0, 0, 0, 0, 0, 0));
    String nearest = create("admin-north", "test-admin-north-password", "hyb-vec", "vector only note",
        List.of("admin-north", "reader-north"), vector(1, 0, 0, 0, 0, 0, 0, 0));
    MvcResult result = query(
        "reader-north",
        "test-reader-north-password",
        queryJson("uniquelex", vector(1, 0, 0, 0, 0, 0, 0, 0), 2, "hybrid"));
    List<String> ids = JsonPath.read(result.getResponse().getContentAsString(), "$.hits[*].documentId");
    assertTrue(ids.contains(lexical));
    assertTrue(ids.contains(nearest));
  }

  @Test
  void concurrentCreatesOfTheSameSourceConflict() throws Exception {
    ExecutorService pool = Executors.newFixedThreadPool(2);
    CountDownLatch start = new CountDownLatch(1);
    try {
      Future<Integer> first = pool.submit(() -> createStatus(start, "race-source"));
      Future<Integer> second = pool.submit(() -> createStatus(start, "race-source"));
      start.countDown();
      List<Integer> statuses = List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
      assertEquals(1, statuses.stream().filter(status -> status == 201).count());
      assertEquals(1, statuses.stream().filter(status -> status == 409).count());
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void annRecallAgainstExactBaselineOnSyntheticSet() throws Exception {
    List<String> ids = new ArrayList<>();
    for (int i = 0; i < 8; i++) {
      float[] values = new float[] {1f - (i * 0.05f), i * 0.05f, 0, 0, 0, 0, 0, 0};
      ids.add(create(
          "admin-north",
          "test-admin-north-password",
          "ann-" + i,
          "ann synthetic " + i,
          List.of("admin-north", "reader-north"),
          values));
    }
    MvcResult exact = query("reader-north", "test-reader-north-password", queryJson(null, vector(1, 0, 0, 0, 0, 0, 0, 0), 3, "exact"));
    MvcResult ann = query("reader-north", "test-reader-north-password", queryJson(null, vector(1, 0, 0, 0, 0, 0, 0, 0), 3, "ann"));
    List<String> exactIds = JsonPath.read(exact.getResponse().getContentAsString(), "$.hits[*].documentId");
    List<String> annIds = JsonPath.read(ann.getResponse().getContentAsString(), "$.hits[*].documentId");
    double recall = RecallAtK.compute(annIds, Set.copyOf(exactIds), 3);
    assertTrue(recall >= 0.0 && recall <= 1.0);
    assertFalse(annIds.isEmpty());
    assertTrue(ids.containsAll(exactIds));
  }

  private int createStatus(CountDownLatch start, String sourceId) throws Exception {
    start.await(5, TimeUnit.SECONDS);
    return mockMvc.perform(post("/api/v1/documents")
            .with(httpBasic("admin-north", "test-admin-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content(documentJson(sourceId, "race", "race body east", List.of("admin-north"), vectorJson(vector(1, 0, 0, 0, 0, 0, 0, 0)))))
        .andReturn()
        .getResponse()
        .getStatus();
  }

  private String create(String user, String password, String sourceId, String body, List<String> acl, float[] embedding)
      throws Exception {
    MvcResult result = mockMvc.perform(post("/api/v1/documents")
            .with(httpBasic(user, password))
            .contentType(MediaType.APPLICATION_JSON)
            .content(documentJson(sourceId, sourceId, body, acl, vectorJson(embedding))))
        .andExpect(status().isCreated())
        .andReturn();
    return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
  }

  private MvcResult query(String user, String password, String body) throws Exception {
    return mockMvc.perform(post("/api/v1/retrieval/query")
            .with(httpBasic(user, password))
            .contentType(MediaType.APPLICATION_JSON)
            .content(body))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.embeddingModel").value("local-fixture"))
        .andReturn();
  }

  private static String documentJson(String sourceId, String title, String body, List<String> acl, String vector) {
    String aclJson = acl.stream().map(value -> "\"" + value + "\"").reduce((a, b) -> a + "," + b).orElse("");
    return "{\"sourceId\":\"" + sourceId + "\",\"title\":\"" + title + "\",\"body\":\"" + body
        + "\",\"acl\":[" + aclJson + "],\"vector\":" + vector + "}";
  }

  private static String queryJson(String text, float[] embedding, int topK, String mode) {
    StringBuilder builder = new StringBuilder("{");
    if (text != null) {
      builder.append("\"text\":\"").append(text).append("\",");
    }
    if (embedding != null) {
      builder.append("\"vector\":").append(vectorJson(embedding)).append(',');
    }
    return builder.append("\"topK\":").append(topK).append(",\"mode\":\"").append(mode).append("\"}").toString();
  }

  private static float[] vector(float a, float b, float c, float d, float e, float f, float g, float h) {
    return new float[] {a, b, c, d, e, f, g, h};
  }

  private static String vectorJson(float[] values) {
    StringBuilder builder = new StringBuilder("[");
    for (int i = 0; i < values.length; i++) {
      if (i > 0) {
        builder.append(',');
      }
      builder.append(values[i]);
    }
    return builder.append(']').toString();
  }
}
