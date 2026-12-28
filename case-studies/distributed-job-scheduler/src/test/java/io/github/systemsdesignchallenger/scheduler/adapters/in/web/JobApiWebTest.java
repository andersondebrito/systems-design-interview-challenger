package io.github.systemsdesignchallenger.scheduler.adapters.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.scheduler.adapters.in.security.SecurityConfig;
import io.github.systemsdesignchallenger.scheduler.application.CommandResult;
import io.github.systemsdesignchallenger.scheduler.application.JobService;
import io.github.systemsdesignchallenger.scheduler.application.JobView;
import io.github.systemsdesignchallenger.scheduler.config.AppProperties;
import io.github.systemsdesignchallenger.scheduler.domain.SchedulerException;
import java.time.Instant;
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

@WebMvcTest(controllers = JobController.class)
@ActiveProfiles("test")
@Import({SecurityConfig.class, ApiExceptionHandler.class, CorrelationIdFilter.class})
@EnableConfigurationProperties(AppProperties.class)
class JobApiWebTest {
  private static final UUID ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private JobService jobs;

  @Test
  void createRequiresAuthenticationAndIdempotencyKey() throws Exception {
    mockMvc.perform(post("/api/v1/jobs")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"jobType":"SYNTHETIC_REPORT","scheduleKind":"ONE_TIME","runAt":"2026-12-28T12:00:00Z","payload":{"reportName":"daily"}}
                """))
        .andExpect(status().isUnauthorized());

    mockMvc.perform(post("/api/v1/jobs")
            .with(httpBasic("client-a", "test-client-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"jobType":"SYNTHETIC_REPORT","scheduleKind":"ONE_TIME","runAt":"2026-12-28T12:00:00Z","payload":{"reportName":"daily"}}
                """))
        .andExpect(status().isBadRequest());
  }

  @Test
  void createReturnsCreated() throws Exception {
    when(jobs.create(any(), eq("SYNTHETIC_REPORT"), eq("ONE_TIME"), any(), any(), any(), any(), any(), any(), eq("job-key-1")))
        .thenReturn(new CommandResult(201, "{\"status\":\"ACTIVE\"}", false));

    mockMvc.perform(post("/api/v1/jobs")
            .with(httpBasic("client-a", "test-client-a-password"))
            .header("Idempotency-Key", "job-key-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"jobType":"SYNTHETIC_REPORT","scheduleKind":"ONE_TIME","runAt":"2026-12-28T12:00:00Z","payload":{"reportName":"daily"}}
                """))
        .andExpect(status().isCreated());
  }

  @Test
  void foreignJobIsForbiddenAndInvalidTypeIsRejected() throws Exception {
    when(jobs.get(any(), eq(ID)))
        .thenThrow(new SchedulerException(SchedulerException.Kind.FORBIDDEN, "Job belongs to another owner"));
    mockMvc.perform(get("/api/v1/jobs/" + ID).with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(status().isForbidden());

    when(jobs.create(any(), eq("SHELL"), any(), any(), any(), any(), any(), any(), any(), eq("job-key-2")))
        .thenThrow(new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "Job type is not allowlisted"));
    mockMvc.perform(post("/api/v1/jobs")
            .with(httpBasic("client-a", "test-client-a-password"))
            .header("Idempotency-Key", "job-key-2")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"jobType":"SHELL","scheduleKind":"ONE_TIME","runAt":"2026-12-28T12:00:00Z","payload":{"reportName":"daily"}}
                """))
        .andExpect(status().isBadRequest());
  }

  @Test
  void ownerCanReadJob() throws Exception {
    when(jobs.get(any(), eq(ID))).thenReturn(new JobView(
        ID, "SYNTHETIC_REPORT", "ONE_TIME", Instant.parse("2026-12-28T12:00:00Z"),
        null, null, "COALESCE", 1, "ACTIVE", Instant.parse("2026-12-28T12:00:00Z"), 0, "corr"));
    mockMvc.perform(get("/api/v1/jobs/" + ID).with(httpBasic("client-a", "test-client-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ACTIVE"));
  }
}
