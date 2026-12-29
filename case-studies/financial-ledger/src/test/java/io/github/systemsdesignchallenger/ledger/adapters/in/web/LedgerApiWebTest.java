package io.github.systemsdesignchallenger.ledger.adapters.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.ledger.adapters.in.security.SecurityConfig;
import io.github.systemsdesignchallenger.ledger.application.IdempotentResponse;
import io.github.systemsdesignchallenger.ledger.application.LedgerService;
import io.github.systemsdesignchallenger.ledger.application.LedgerView;
import io.github.systemsdesignchallenger.ledger.config.AppProperties;
import java.time.Instant;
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
import tools.jackson.databind.ObjectMapper;

@WebMvcTest(controllers = LedgerController.class)
@ActiveProfiles("test")
@Import({SecurityConfig.class, ApiExceptionHandler.class, CorrelationIdFilter.class})
@EnableConfigurationProperties(AppProperties.class)
class LedgerApiWebTest {
  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ObjectMapper mapper;

  @MockitoBean
  private LedgerService ledger;

  @Test
  void postRequiresAuthenticationAndIdempotencyKey() throws Exception {
    mockMvc.perform(post("/api/v1/journals")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"sourceId\":\"source-01\",\"currency\":\"USD\",\"entries\":[]}"))
        .andExpect(status().isUnauthorized());
    mockMvc.perform(post("/api/v1/journals")
            .with(httpBasic("owner-a", "test-owner-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"sourceId\":\"source-01\",\"currency\":\"USD\",\"entries\":[{\"accountId\":\"cash-a\",\"amountMinor\":-100},{\"accountId\":\"cash-b\",\"amountMinor\":100}]}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void postReturnsCreatedJournal() throws Exception {
    UUID id = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    Instant now = Instant.parse("2026-12-29T12:00:00Z");
    LedgerView.JournalView view = new LedgerView.JournalView(
        id, "source-01", "owner-a", "USD", null, now, List.of());
    when(ledger.post(any(), any(), eq("source-01"), eq("USD"), any()))
        .thenReturn(new IdempotentResponse(201, mapper.writeValueAsString(view)));
    mockMvc.perform(post("/api/v1/journals")
            .with(httpBasic("owner-a", "test-owner-a-password"))
            .header("Idempotency-Key", "web-post-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"sourceId\":\"source-01\",\"currency\":\"USD\",\"entries\":[{\"accountId\":\"cash-a\",\"amountMinor\":-100},{\"accountId\":\"cash-b\",\"amountMinor\":100}]}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.sourceId").value("source-01"));
  }

  @Test
  void ownerCannotOpenReconciliation() throws Exception {
    mockMvc.perform(get("/api/v1/ops/reconciliation").with(httpBasic("owner-a", "test-owner-a-password")))
        .andExpect(status().isForbidden());
  }
}
