package io.github.systemsdesignchallenger.analytics.adapters.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.analytics.adapters.in.security.SecurityConfig;
import io.github.systemsdesignchallenger.analytics.adapters.in.security.TenantDirectory;
import io.github.systemsdesignchallenger.analytics.application.AnalyticsView;
import io.github.systemsdesignchallenger.analytics.application.IngestService;
import io.github.systemsdesignchallenger.analytics.config.AppProperties;
import io.github.systemsdesignchallenger.analytics.domain.AnalyticsException;
import io.github.systemsdesignchallenger.analytics.domain.TenantId;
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

@WebMvcTest(controllers = AnalyticsController.class)
@ActiveProfiles("test")
@Import({SecurityConfig.class, ApiExceptionHandler.class, CorrelationIdFilter.class, TenantDirectory.class})
@EnableConfigurationProperties(AppProperties.class)
class AnalyticsApiWebTest {
  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private IngestService ingest;

  @Test
  void acceptRequiresAuthentication() throws Exception {
    mockMvc.perform(post("/api/v1/events")
            .contentType(MediaType.APPLICATION_JSON)
            .content(eventJson()))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void producerAcceptsSyntheticEvent() throws Exception {
    UUID eventId = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    when(ingest.accept(eq(TenantId.parse("tenant-north")), anyList()))
        .thenReturn(new AnalyticsView.AcceptResponse(
            1, 0, List.of(new AnalyticsView.AcceptedItem(eventId, "ACCEPTED"))));
    mockMvc.perform(post("/api/v1/events")
            .with(httpBasic("producer-north", "test-producer-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content(eventJson()))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.accepted").value(1));
  }

  @Test
  void readerCannotIngestAndMetricsNeedAuth() throws Exception {
    mockMvc.perform(post("/api/v1/events")
            .with(httpBasic("reader-north", "test-reader-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content(eventJson()))
        .andExpect(status().isForbidden());
    mockMvc.perform(get("/api/v1/metrics")
            .param("from", "2026-12-29T18:00:00Z")
            .param("to", "2026-12-29T19:00:00Z")
            .param("bucket", "1m"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void invalidPayloadAndForeignTenantAreRejected() throws Exception {
    when(ingest.accept(any(), anyList()))
        .thenThrow(new AnalyticsException(AnalyticsException.Kind.FORBIDDEN, "Tenant does not match the authenticated identity"));
    mockMvc.perform(post("/api/v1/events")
            .with(httpBasic("producer-north", "test-producer-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"eventId":"aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa","tenant":"tenant-south","eventType":"CLICK","occurredAt":"2026-12-29T18:00:00Z"}
                """))
        .andExpect(status().isForbidden());
    mockMvc.perform(post("/api/v1/events")
            .with(httpBasic("producer-north", "test-producer-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"eventId":"aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa","eventType":"CLICK","occurredAt":"2026-12-29T18:00:00Z","email":"hidden@example.test"}
                """))
        .andExpect(status().isBadRequest());
  }

  private static String eventJson() {
    return """
        {"eventId":"aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa","eventType":"CLICK","occurredAt":"%s"}
        """.formatted(Instant.parse("2026-12-29T18:00:00Z"));
  }
}
