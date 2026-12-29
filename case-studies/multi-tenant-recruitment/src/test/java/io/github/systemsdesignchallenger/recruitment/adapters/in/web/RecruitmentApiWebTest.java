package io.github.systemsdesignchallenger.recruitment.adapters.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.recruitment.adapters.in.security.SecurityConfig;
import io.github.systemsdesignchallenger.recruitment.application.IdempotentResponse;
import io.github.systemsdesignchallenger.recruitment.application.RecruitmentService;
import io.github.systemsdesignchallenger.recruitment.application.RecruitmentView;
import io.github.systemsdesignchallenger.recruitment.config.AppProperties;
import io.github.systemsdesignchallenger.recruitment.domain.RecruitmentException;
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

@WebMvcTest(controllers = RecruitmentController.class)
@ActiveProfiles("test")
@Import({SecurityConfig.class, ApiExceptionHandler.class, CorrelationIdFilter.class})
@EnableConfigurationProperties(AppProperties.class)
class RecruitmentApiWebTest {
  private static final UUID JOB = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
  private static final UUID APP = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ObjectMapper mapper;

  @MockitoBean
  private RecruitmentService recruitment;

  @Test
  void createRequiresAuthenticationAndIdempotencyKey() throws Exception {
    mockMvc.perform(post("/api/v1/jobs")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"title\":\"synthetic-backend\"}"))
        .andExpect(status().isUnauthorized());

    mockMvc.perform(post("/api/v1/jobs")
            .with(httpBasic("recruiter-north", "test-recruiter-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"title\":\"synthetic-backend\"}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void createJobAndApplyReturnCreated() throws Exception {
    RecruitmentView.JobView job = new RecruitmentView.JobView(
        JOB, "synthetic-backend", "recruiter-north", Instant.parse("2026-12-29T12:00:00Z"));
    when(recruitment.createJob(any(), any(), eq("synthetic-backend")))
        .thenReturn(new IdempotentResponse(201, mapper.writeValueAsString(job)));
    mockMvc.perform(post("/api/v1/jobs")
            .with(httpBasic("recruiter-north", "test-recruiter-north-password"))
            .header("Idempotency-Key", "job-key-01")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"title\":\"synthetic-backend\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.title").value("synthetic-backend"));

    RecruitmentView.ApplicationView application = new RecruitmentView.ApplicationView(
        APP, JOB, "cand-north-01", "APPLIED", 1,
        Instant.parse("2026-12-29T12:00:00Z"), Instant.parse("2026-12-29T12:00:00Z"));
    when(recruitment.apply(any(), any(), eq(JOB), eq("cand-north-01")))
        .thenReturn(new IdempotentResponse(201, mapper.writeValueAsString(application)));
    mockMvc.perform(post("/api/v1/jobs/" + JOB + "/applications")
            .with(httpBasic("recruiter-north", "test-recruiter-north-password"))
            .header("Idempotency-Key", "apply-key-01")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"candidateCode\":\"cand-north-01\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("APPLIED"));
  }

  @Test
  void statusChangeRequiresIfMatchAndOpsAreAdminOnly() throws Exception {
    mockMvc.perform(patch("/api/v1/applications/" + APP + "/status")
            .with(httpBasic("recruiter-north", "test-recruiter-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"REVIEW\"}"))
        .andExpect(status().isBadRequest());

    when(recruitment.changeStatus(any(), eq(APP), any(), eq("REVIEW")))
        .thenThrow(new RecruitmentException(RecruitmentException.Kind.STALE_VERSION, "Application version is stale"));
    mockMvc.perform(patch("/api/v1/applications/" + APP + "/status")
            .with(httpBasic("recruiter-north", "test-recruiter-north-password"))
            .header("If-Match", "1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"REVIEW\"}"))
        .andExpect(status().isPreconditionFailed());

    mockMvc.perform(get("/api/v1/ops/audit")
            .with(httpBasic("recruiter-north", "test-recruiter-north-password")))
        .andExpect(status().isForbidden());

    when(recruitment.history(any(), eq(APP)))
        .thenReturn(new RecruitmentView.HistoryView(APP, List.of()));
    mockMvc.perform(get("/api/v1/applications/" + APP + "/history")
            .with(httpBasic("manager-north", "test-manager-north-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.applicationId").value(APP.toString()));
  }
}
