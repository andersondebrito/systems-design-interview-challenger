package io.github.systemsdesignchallenger.notifications.adapters.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.notifications.adapters.in.security.SecurityConfig;
import io.github.systemsdesignchallenger.notifications.application.CommandResult;
import io.github.systemsdesignchallenger.notifications.application.NotificationService;
import io.github.systemsdesignchallenger.notifications.application.NotificationView;
import io.github.systemsdesignchallenger.notifications.config.AppProperties;
import io.github.systemsdesignchallenger.notifications.domain.NotificationException;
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

@WebMvcTest(controllers = NotificationController.class)
@ActiveProfiles("test")
@Import({SecurityConfig.class, ApiExceptionHandler.class, CorrelationIdFilter.class})
@EnableConfigurationProperties(AppProperties.class)
class NotificationApiWebTest {
  private static final UUID ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private NotificationService notifications;

  @Test
  void createRequiresAuthenticationAndIdempotencyKey() throws Exception {
    mockMvc.perform(post("/api/v1/notifications")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"templateId":"welcome","channel":"EMAIL","recipient":"user-a@example.test","payload":{"name":"Ada"}}
                """))
        .andExpect(status().isUnauthorized());

    mockMvc.perform(post("/api/v1/notifications")
            .with(httpBasic("client-a", "test-client-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"templateId":"welcome","channel":"EMAIL","recipient":"user-a@example.test","payload":{"name":"Ada"}}
                """))
        .andExpect(status().isBadRequest());
  }

  @Test
  void createReturnsAccepted() throws Exception {
    when(notifications.create(any(), eq("welcome"), eq("EMAIL"), eq("user-a@example.test"), any(), eq("notify-key-1")))
        .thenReturn(new CommandResult(202, "{\"status\":\"PENDING\"}", false));

    mockMvc.perform(post("/api/v1/notifications")
            .with(httpBasic("client-a", "test-client-a-password"))
            .header("Idempotency-Key", "notify-key-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"templateId":"welcome","channel":"EMAIL","recipient":"user-a@example.test","payload":{"name":"Ada"}}
                """))
        .andExpect(status().isAccepted());
  }

  @Test
  void foreignNotificationIsForbiddenAndClientCannotRetry() throws Exception {
    when(notifications.get(any(), eq(ID)))
        .thenThrow(new NotificationException(NotificationException.Kind.FORBIDDEN, "Notification belongs to another owner"));

    mockMvc.perform(get("/api/v1/notifications/" + ID)
            .with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.detail").value("Notification belongs to another owner"));

    mockMvc.perform(post("/api/v1/notifications/" + ID + "/retry")
            .with(httpBasic("client-a", "test-client-a-password"))
            .header("Idempotency-Key", "retry-key-1"))
        .andExpect(status().isForbidden());
  }

  @Test
  void ownerCanReadNotification() throws Exception {
    Instant now = Instant.parse("2026-12-28T18:00:00Z");
    when(notifications.get(any(), eq(ID)))
        .thenReturn(new NotificationView(
            ID, "client-a", "welcome", 1, "EMAIL", "user-a@example.test", "PENDING", 0L, 0, null, null, now, now));

    mockMvc.perform(get("/api/v1/notifications/" + ID)
            .with(httpBasic("client-a", "test-client-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PENDING"));
  }
}
