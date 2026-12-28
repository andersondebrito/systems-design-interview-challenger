package io.github.systemsdesignchallenger.ratelimiter.adapters.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.ratelimiter.adapters.in.security.SecurityConfig;
import io.github.systemsdesignchallenger.ratelimiter.application.AdmissionService;
import io.github.systemsdesignchallenger.ratelimiter.config.AppProperties;
import io.github.systemsdesignchallenger.ratelimiter.domain.AdmissionDecision;
import io.github.systemsdesignchallenger.ratelimiter.domain.RateLimitException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = AdmissionController.class)
@ActiveProfiles("test")
@Import({SecurityConfig.class, ApiExceptionHandler.class, RateLimitFilter.class, CorrelationIdFilter.class})
@EnableConfigurationProperties(AppProperties.class)
class AdmissionApiWebTest {
  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private AdmissionService admissions;

  @Test
  void admissionsRequireAuthenticationAndReturnRemaining() throws Exception {
    when(admissions.admit(any(), eq("demo"), eq(1)))
        .thenReturn(AdmissionDecision.allowed(4, 5, "demo"));

    mockMvc.perform(post("/api/v1/admissions")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"policy\":\"demo\",\"cost\":1}"))
        .andExpect(status().isUnauthorized());

    mockMvc.perform(post("/api/v1/admissions")
            .with(httpBasic("client-a", "test-client-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"policy\":\"demo\",\"cost\":1}"))
        .andExpect(status().isOk())
        .andExpect(header().string("RateLimit-Remaining", "4"))
        .andExpect(jsonPath("$.allowed").value(true));
  }

  @Test
  void denialIs429WithRetryAfter() throws Exception {
    AdmissionDecision denied = AdmissionDecision.denied(0, 2, 5, "demo");
    when(admissions.admit(any(), eq("demo"), eq(1)))
        .thenThrow(new RateLimitException(RateLimitException.Kind.DENIED, "Rate limit exceeded", denied));

    mockMvc.perform(post("/api/v1/admissions")
            .with(httpBasic("client-a", "test-client-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"policy\":\"demo\",\"cost\":1}"))
        .andExpect(status().isTooManyRequests())
        .andExpect(header().string("Retry-After", "2"))
        .andExpect(jsonPath("$.retryAfterSeconds").value(2));
  }

  @Test
  void sampleFilterEnforcesTheDecision() throws Exception {
    when(admissions.admit(any(), eq("sample"), eq(1)))
        .thenReturn(AdmissionDecision.allowed(2, 3, "sample"));

    mockMvc.perform(get("/api/v1/sample").with(httpBasic("client-a", "test-client-a-password")))
        .andExpect(status().isOk())
        .andExpect(header().string("RateLimit-Policy", "sample"))
        .andExpect(jsonPath("$.endpoint").value("sample"));
  }

  @Test
  void invalidCostIsRejected() throws Exception {
    mockMvc.perform(post("/api/v1/admissions")
            .with(httpBasic("client-a", "test-client-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"policy\":\"demo\",\"cost\":0}"))
        .andExpect(status().isBadRequest());
  }
}
