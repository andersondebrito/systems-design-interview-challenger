package io.github.systemsdesignchallenger.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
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
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(properties = "app.provider.mode=timeout-fixture")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class RagTimeoutIT {
  @Container
  @ServiceConnection
  static final PostgreSQLContainer postgres = new PostgreSQLContainer(
      DockerImageName.parse("pgvector/pgvector:1.0.0-pg18").asCompatibleSubstituteFor("postgres"));

  @Autowired
  private MockMvc mockMvc;

  @Test
  void providerTimeoutAbstainsWithoutSleeping() throws Exception {
    mockMvc.perform(post("/api/v1/knowledge/documents")
            .with(httpBasic("admin-north", "test-admin-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"sourceId\":\"doc-east\",\"title\":\"East\",\"body\":\"east code is EAST-17\",\"acl\":[\"admin-north\",\"reader-north\"]}"))
        .andExpect(status().isCreated());
    MvcResult result = mockMvc.perform(post("/api/v1/ask")
            .with(httpBasic("reader-north", "test-reader-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"query\":\"What is the east code?\",\"topK\":3}"))
        .andExpect(status().isOk())
        .andReturn();
    String body = result.getResponse().getContentAsString();
    assertEquals(true, JsonPath.read(body, "$.abstained"));
    assertEquals("timeout", JsonPath.read(body, "$.reason"));
    assertEquals("timeout-fixture", JsonPath.read(body, "$.provider"));
    assertEquals(List.of(), JsonPath.read(body, "$.citations"));
  }
}
