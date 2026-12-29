package io.github.systemsdesignchallenger.dispatch.adapters.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.dispatch.adapters.in.security.SecurityConfig;
import io.github.systemsdesignchallenger.dispatch.application.DispatchService;
import io.github.systemsdesignchallenger.dispatch.application.DispatchView;
import io.github.systemsdesignchallenger.dispatch.application.IdempotentResponse;
import io.github.systemsdesignchallenger.dispatch.config.AppProperties;
import io.github.systemsdesignchallenger.dispatch.domain.DispatchException;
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

@WebMvcTest(controllers = DispatchController.class)
@ActiveProfiles("test")
@Import({SecurityConfig.class, ApiExceptionHandler.class, CorrelationIdFilter.class})
@EnableConfigurationProperties(AppProperties.class)
class DispatchApiWebTest {
  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ObjectMapper mapper;

  @MockitoBean
  private DispatchService dispatch;

  @Test
  void createRequiresAuthentication() throws Exception {
    mockMvc.perform(post("/api/v1/rides")
            .header("Idempotency-Key", "ride-key-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"pickupLatitude\":0.0,\"pickupLongitude\":0.0}"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void riderCannotPostLocation() throws Exception {
    mockMvc.perform(post("/api/v1/drivers/me/location")
            .with(httpBasic("rider-a", "test-rider-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"latitude\":0.0,\"longitude\":0.0,\"sequence\":1,\"recordedAt\":\"2026-12-29T18:00:00Z\"}"))
        .andExpect(status().isForbidden());
  }

  @Test
  void createAndReadSucceed() throws Exception {
    UUID id = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    DispatchView.RideView view = new DispatchView.RideView(
        id, "OFFERED", "rider-a", "driver-a", null, 1, Instant.parse("2026-12-29T18:00:15Z"),
        Instant.parse("2026-12-29T18:01:00Z"), 2, Instant.parse("2026-12-29T18:00:00Z"));
    when(dispatch.createRide(any(), any(), eq(0.0), eq(0.0)))
        .thenReturn(new IdempotentResponse(201, mapper.writeValueAsString(view)));
    mockMvc.perform(post("/api/v1/rides")
            .with(httpBasic("rider-a", "test-rider-a-password"))
            .header("Idempotency-Key", "ride-key-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"pickupLatitude\":0.0,\"pickupLongitude\":0.0}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(id.toString()))
        .andExpect(jsonPath("$.offeredDriverId").value("driver-a"));

    when(dispatch.getRide(any(), eq(false), eq(false), eq(id))).thenReturn(view);
    mockMvc.perform(get("/api/v1/rides/" + id).with(httpBasic("rider-a", "test-rider-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("OFFERED"));
  }

  @Test
  void invalidLocationIsRejected() throws Exception {
    when(dispatch.updateLocation(any(), anyDouble(), anyDouble(), anyLong(), any()))
        .thenThrow(new DispatchException(DispatchException.Kind.INVALID_REQUEST, "Coordinate is out of bounds"));
    mockMvc.perform(post("/api/v1/drivers/me/location")
            .with(httpBasic("driver-a", "test-driver-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"latitude\":91.0,\"longitude\":0.0,\"sequence\":1,\"recordedAt\":\"2026-12-29T18:00:00Z\"}"))
        .andExpect(status().isBadRequest());
  }
}
