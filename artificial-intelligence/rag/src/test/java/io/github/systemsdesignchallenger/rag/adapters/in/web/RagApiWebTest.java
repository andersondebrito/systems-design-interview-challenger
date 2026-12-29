package io.github.systemsdesignchallenger.rag.adapters.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.rag.adapters.in.security.SecurityConfig;
import io.github.systemsdesignchallenger.rag.adapters.in.security.TenantDirectory;
import io.github.systemsdesignchallenger.rag.application.AskService;
import io.github.systemsdesignchallenger.rag.application.RagView;
import io.github.systemsdesignchallenger.rag.config.AppProperties;
import io.github.systemsdesignchallenger.rag.domain.ActorId;
import io.github.systemsdesignchallenger.rag.domain.RagException;
import io.github.systemsdesignchallenger.rag.domain.TenantId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = RagController.class)
@ActiveProfiles("test")
@Import({SecurityConfig.class, ApiExceptionHandler.class, CorrelationIdFilter.class, TenantDirectory.class})
@EnableConfigurationProperties(AppProperties.class)
class RagApiWebTest {
  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private AskService asks;

  @Test
  void createRequiresAuthentication() throws Exception {
    mockMvc.perform(post("/api/v1/knowledge/documents")
            .contentType(MediaType.APPLICATION_JSON)
            .content(createJson()))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void ownerCreatesSyntheticDocument() throws Exception {
    UUID id = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    when(asks.create(
            eq(TenantId.parse("tenant-north")),
            eq(ActorId.parse("owner-north")),
            eq("OWNER"),
            eq("doc-east"),
            eq("East fixture"),
            eq("east code is EAST-17"),
            anyList()))
        .thenReturn(new RagView.DocumentView(
            id, "doc-east", 1, "East fixture", List.of("owner-north", "reader-north"), "local-fixture", "1", 8));
    mockMvc.perform(post("/api/v1/knowledge/documents")
            .with(httpBasic("owner-north", "test-owner-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content(createJson()))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.sourceId").value("doc-east"))
        .andExpect(jsonPath("$.embeddingModel").value("local-fixture"));
  }

  @Test
  void readerCannotWriteAndOversizedQueryIsRejected() throws Exception {
    mockMvc.perform(post("/api/v1/knowledge/documents")
            .with(httpBasic("reader-north", "test-reader-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content(createJson()))
        .andExpect(status().isForbidden());
    mockMvc.perform(post("/api/v1/ask")
            .with(httpBasic("reader-north", "test-reader-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"query\":\"" + "e".repeat(501) + "\",\"topK\":1}"))
        .andExpect(status().isBadRequest());
    when(asks.ask(any(), any(), eq("east"), eq(9)))
        .thenThrow(new RagException(RagException.Kind.INVALID_REQUEST, "topK is out of bounds"));
    mockMvc.perform(post("/api/v1/ask")
            .with(httpBasic("reader-north", "test-reader-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"query\":\"east\",\"topK\":9}"))
        .andExpect(status().isBadRequest());
  }

  private static String createJson() {
    return "{\"sourceId\":\"doc-east\",\"title\":\"East fixture\",\"body\":\"east code is EAST-17\",\"acl\":[\"owner-north\",\"reader-north\"]}";
  }
}
