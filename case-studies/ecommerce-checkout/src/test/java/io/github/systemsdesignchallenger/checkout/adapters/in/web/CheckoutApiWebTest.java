package io.github.systemsdesignchallenger.checkout.adapters.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.checkout.adapters.in.security.SecurityConfig;
import io.github.systemsdesignchallenger.checkout.application.CheckoutService;
import io.github.systemsdesignchallenger.checkout.application.CheckoutView;
import io.github.systemsdesignchallenger.checkout.application.CommandResult;
import io.github.systemsdesignchallenger.checkout.config.AppProperties;
import io.github.systemsdesignchallenger.checkout.domain.CheckoutException;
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

@WebMvcTest(controllers = CheckoutController.class)
@ActiveProfiles("test")
@Import({SecurityConfig.class, ApiExceptionHandler.class, CorrelationIdFilter.class})
@EnableConfigurationProperties(AppProperties.class)
class CheckoutApiWebTest {
  private static final UUID ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ObjectMapper mapper;

  @MockitoBean
  private CheckoutService checkouts;

  @Test
  void createRequiresAuthenticationAndIdempotencyKey() throws Exception {
    mockMvc.perform(post("/api/v1/checkouts")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"lines\":[{\"sku\":\"sku-pen\",\"quantity\":1}]}"))
        .andExpect(status().isUnauthorized());

    mockMvc.perform(post("/api/v1/checkouts")
            .with(httpBasic("buyer-a", "test-buyer-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"lines\":[{\"sku\":\"sku-pen\",\"quantity\":1}]}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void createReturnsAcceptedCheckout() throws Exception {
    CheckoutView view = view("NEW");
    when(checkouts.create(any(), any(), any(), any()))
        .thenReturn(new CommandResult(201, mapper.writeValueAsString(view), false));

    mockMvc.perform(post("/api/v1/checkouts")
            .with(httpBasic("buyer-a", "test-buyer-a-password"))
            .header("Idempotency-Key", "checkout-key-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"lines\":[{\"sku\":\"sku-pen\",\"quantity\":1}],\"clientTotalMinor\":250}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("NEW"))
        .andExpect(jsonPath("$.totalMinor").value(250));
  }

  @Test
  void tamperedPriceAndForeignCheckoutAreRejected() throws Exception {
    when(checkouts.create(any(), any(), any(), eq(1L)))
        .thenThrow(new CheckoutException(CheckoutException.Kind.TAMPERED_PRICE, "Client total does not match the catalog"));
    mockMvc.perform(post("/api/v1/checkouts")
            .with(httpBasic("buyer-a", "test-buyer-a-password"))
            .header("Idempotency-Key", "checkout-key-2")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"lines\":[{\"sku\":\"sku-pen\",\"quantity\":1}],\"clientTotalMinor\":1}"))
        .andExpect(status().isBadRequest());

    when(checkouts.get(any(), eq(ID)))
        .thenThrow(new CheckoutException(CheckoutException.Kind.NOT_FOUND, "Checkout was not found"));
    mockMvc.perform(get("/api/v1/checkouts/" + ID)
            .with(httpBasic("buyer-b", "test-buyer-b-password")))
        .andExpect(status().isNotFound());
  }

  @Test
  void operatorRoutesRequireOperatorRole() throws Exception {
    mockMvc.perform(get("/api/v1/ops/diagnostics")
            .with(httpBasic("buyer-a", "test-buyer-a-password")))
        .andExpect(status().isForbidden());

    when(checkouts.diagnostics()).thenReturn(new CheckoutService.Diagnostics(0, 0, 2));
    mockMvc.perform(get("/api/v1/ops/diagnostics")
            .with(httpBasic("operator", "test-operator-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.penAvailable").value(2));
  }

  @Test
  void cancelReturnsCurrentView() throws Exception {
    CheckoutView view = view("CANCELLED");
    when(checkouts.cancel(any(), eq(ID), any()))
        .thenReturn(new CommandResult(200, mapper.writeValueAsString(view), false));
    mockMvc.perform(post("/api/v1/checkouts/" + ID + "/cancel")
            .with(httpBasic("buyer-a", "test-buyer-a-password"))
            .header("Idempotency-Key", "cancel-key-1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"));
  }

  private static CheckoutView view(String status) {
    Instant now = Instant.parse("2026-12-29T12:00:00Z");
    return new CheckoutView(
        ID, "buyer-a", status, "USD", 250, now, now,
        List.of(new CheckoutView.LineView("sku-pen", 1, 250, 250)));
  }
}
