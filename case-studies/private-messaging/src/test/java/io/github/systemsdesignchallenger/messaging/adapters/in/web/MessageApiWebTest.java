package io.github.systemsdesignchallenger.messaging.adapters.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.messaging.adapters.in.security.SecurityConfig;
import io.github.systemsdesignchallenger.messaging.application.ConversationView;
import io.github.systemsdesignchallenger.messaging.application.HistoryPage;
import io.github.systemsdesignchallenger.messaging.application.MessageView;
import io.github.systemsdesignchallenger.messaging.application.MessagingService;
import io.github.systemsdesignchallenger.messaging.config.AppProperties;
import io.github.systemsdesignchallenger.messaging.domain.MessagingException;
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

@WebMvcTest(controllers = MessagingController.class)
@ActiveProfiles("test")
@Import({SecurityConfig.class, ApiExceptionHandler.class, CorrelationIdFilter.class})
@EnableConfigurationProperties(AppProperties.class)
class MessageApiWebTest {
  private static final UUID ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private MessagingService messaging;

  @Test
  void createRequiresAuthentication() throws Exception {
    mockMvc.perform(post("/api/v1/conversations")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"peerId\":\"client-b\"}"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void createAndSendSucceed() throws Exception {
    when(messaging.create(any(), eq("client-b")))
        .thenReturn(new ConversationView(ID, List.of("client-a", "client-b"), Instant.parse("2026-12-28T12:00:00Z")));
    mockMvc.perform(post("/api/v1/conversations")
            .with(httpBasic("client-a", "test-client-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"peerId\":\"client-b\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(ID.toString()));

    when(messaging.send(any(), eq(ID), eq("client-msg-1"), eq("hello")))
        .thenReturn(new MessageView(
            UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"),
            ID, "client-a", "client-msg-1", 1, "hello", "PERSISTED", Instant.parse("2026-12-28T12:00:00Z")));
    mockMvc.perform(post("/api/v1/conversations/" + ID + "/messages")
            .with(httpBasic("client-a", "test-client-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"clientMessageId\":\"client-msg-1\",\"text\":\"hello\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.deliveryState").value("PERSISTED"));
  }

  @Test
  void nonMemberHistoryIsHidden() throws Exception {
    when(messaging.history(any(), eq(ID), any(), any()))
        .thenThrow(new MessagingException(MessagingException.Kind.NOT_FOUND, "Conversation not found"));
    mockMvc.perform(get("/api/v1/conversations/" + ID + "/messages")
            .with(httpBasic("client-c", "test-client-c-password")))
        .andExpect(status().isNotFound());
  }

  @Test
  void invalidSendIsRejected() throws Exception {
    when(messaging.send(any(), eq(ID), eq("short"), eq("hello")))
        .thenThrow(new MessagingException(MessagingException.Kind.INVALID_REQUEST, "Client message id is invalid"));
    mockMvc.perform(post("/api/v1/conversations/" + ID + "/messages")
            .with(httpBasic("client-a", "test-client-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"clientMessageId\":\"short\",\"text\":\"hello\"}"))
        .andExpect(status().isBadRequest());
  }
}
