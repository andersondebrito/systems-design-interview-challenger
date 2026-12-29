package io.github.systemsdesignchallenger.payment.adapters.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.payment.adapters.in.security.SecurityConfig;
import io.github.systemsdesignchallenger.payment.application.IdempotentResponse;
import io.github.systemsdesignchallenger.payment.application.PaymentService;
import io.github.systemsdesignchallenger.payment.application.PaymentView;
import io.github.systemsdesignchallenger.payment.config.AppProperties;
import io.github.systemsdesignchallenger.payment.domain.PaymentException;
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
import tools.jackson.databind.ObjectMapper;

@WebMvcTest(controllers = PaymentController.class)
@ActiveProfiles("test")
@Import({SecurityConfig.class, ApiExceptionHandler.class, CorrelationIdFilter.class})
@EnableConfigurationProperties(AppProperties.class)
class PaymentApiWebTest {
  private static final UUID ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ObjectMapper mapper;

  @MockitoBean
  private PaymentService payments;

  @Test
  void createRequiresAuthenticationAndIdempotencyKey() throws Exception {
    mockMvc.perform(post("/api/v1/payments")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"currency\":\"USD\",\"amountMinor\":250}"))
        .andExpect(status().isUnauthorized());
    mockMvc.perform(post("/api/v1/payments")
            .with(httpBasic("merchant-a", "test-merchant-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"currency\":\"USD\",\"amountMinor\":250}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void createReturnsAuthorizedPayment() throws Exception {
    PaymentView view = view("AUTHORIZED");
    when(payments.create(any(), any(), eq("USD"), eq(250L)))
        .thenReturn(new IdempotentResponse(201, mapper.writeValueAsString(view)));
    mockMvc.perform(post("/api/v1/payments")
            .with(httpBasic("merchant-a", "test-merchant-a-password"))
            .header("Idempotency-Key", "web-create-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"currency\":\"USD\",\"amountMinor\":250}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("AUTHORIZED"));
  }

  @Test
  void merchantCannotOpenOpsAndInvalidWebhookIsUnauthorized() throws Exception {
    mockMvc.perform(get("/api/v1/ops/diagnostics").with(httpBasic("merchant-a", "test-merchant-a-password")))
        .andExpect(status().isForbidden());
    when(payments.applyWebhook(any(), any(), any()))
        .thenThrow(new PaymentException(PaymentException.Kind.UNAUTHORIZED_WEBHOOK, "Webhook signature is invalid"));
    mockMvc.perform(post("/api/v1/webhooks/provider")
            .header("X-Webhook-Timestamp", "1")
            .header("X-Webhook-Signature", "deadbeef")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"callbackId\":\"11111111-1111-1111-1111-111111111111\",\"paymentId\":\"" + ID + "\",\"status\":\"AUTHORIZED\"}"))
        .andExpect(status().isUnauthorized());
  }

  private static PaymentView view(String status) {
    Instant now = Instant.parse("2026-12-29T12:00:00Z");
    return new PaymentView(ID, "merchant-a", status, "USD", 250, 0, 0, 1, false, now, now);
  }
}
