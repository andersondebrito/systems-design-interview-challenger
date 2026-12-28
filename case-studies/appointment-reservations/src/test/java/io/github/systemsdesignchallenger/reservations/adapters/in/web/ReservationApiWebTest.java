package io.github.systemsdesignchallenger.reservations.adapters.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.reservations.adapters.in.security.SecurityConfig;
import io.github.systemsdesignchallenger.reservations.application.CommandResult;
import io.github.systemsdesignchallenger.reservations.application.ReservationService;
import io.github.systemsdesignchallenger.reservations.application.ReservationView;
import io.github.systemsdesignchallenger.reservations.config.AppProperties;
import io.github.systemsdesignchallenger.reservations.domain.ReservationException;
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

@WebMvcTest(controllers = ReservationController.class)
@ActiveProfiles("test")
@Import({SecurityConfig.class, ApiExceptionHandler.class, CorrelationIdFilter.class})
@EnableConfigurationProperties(AppProperties.class)
class ReservationApiWebTest {
  private static final UUID SLOT = UUID.fromString("11111111-1111-1111-1111-111111111111");
  private static final UUID RESERVATION = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private ReservationService reservations;

  @Test
  void createRequiresAuthenticationAndIdempotencyKey() throws Exception {
    mockMvc.perform(post("/api/v1/reservations")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"slotId\":\"" + SLOT + "\"}"))
        .andExpect(status().isUnauthorized());

    mockMvc.perform(post("/api/v1/reservations")
            .with(httpBasic("client-a", "test-client-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"slotId\":\"" + SLOT + "\"}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void createReturnsHeldReservation() throws Exception {
    when(reservations.create(any(), eq(SLOT), eq("hold-key-1")))
        .thenReturn(new CommandResult(201, "{\"status\":\"HELD\"}", false));

    mockMvc.perform(post("/api/v1/reservations")
            .with(httpBasic("client-a", "test-client-a-password"))
            .header("Idempotency-Key", "hold-key-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"slotId\":\"" + SLOT + "\"}"))
        .andExpect(status().isCreated());
  }

  @Test
  void foreignReservationIsForbidden() throws Exception {
    when(reservations.get(any(), eq(RESERVATION)))
        .thenThrow(new ReservationException(ReservationException.Kind.FORBIDDEN, "Reservation belongs to another owner"));

    mockMvc.perform(get("/api/v1/reservations/" + RESERVATION)
            .with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.detail").value("Reservation belongs to another owner"));
  }

  @Test
  void ownerCanReadReservation() throws Exception {
    Instant now = Instant.parse("2026-12-28T18:00:00Z");
    when(reservations.get(any(), eq(RESERVATION)))
        .thenReturn(new ReservationView(RESERVATION, SLOT, "client-a", "HELD", 0L, now, now, now.plusSeconds(120)));

    mockMvc.perform(get("/api/v1/reservations/" + RESERVATION)
            .with(httpBasic("client-a", "test-client-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("HELD"));
  }
}
