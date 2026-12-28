package io.github.systemsdesignchallenger.feed.adapters.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.feed.adapters.in.security.SecurityConfig;
import io.github.systemsdesignchallenger.feed.application.FeedPage;
import io.github.systemsdesignchallenger.feed.application.FeedService;
import io.github.systemsdesignchallenger.feed.application.PostView;
import io.github.systemsdesignchallenger.feed.config.AppProperties;
import io.github.systemsdesignchallenger.feed.domain.FeedException;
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

@WebMvcTest(controllers = FeedController.class)
@ActiveProfiles("test")
@Import({SecurityConfig.class, ApiExceptionHandler.class, CorrelationIdFilter.class})
@EnableConfigurationProperties(AppProperties.class)
class FeedApiWebTest {
  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private FeedService feed;

  @Test
  void createRequiresAuthentication() throws Exception {
    mockMvc.perform(post("/api/v1/posts")
            .header("Idempotency-Key", "post-key-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"text\":\"hello\"}"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void createAndFeedSucceed() throws Exception {
    UUID id = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    when(feed.createPost(any(), eq("hello"), eq(null), eq("post-key-1")))
        .thenReturn(new PostView(id, "client-a", "hello", "PUBLIC", "PUSH", Instant.parse("2026-12-28T12:00:00Z")));
    mockMvc.perform(post("/api/v1/posts")
            .with(httpBasic("client-a", "test-client-a-password"))
            .header("Idempotency-Key", "post-key-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"text\":\"hello\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(id.toString()));

    when(feed.feed(any(), eq(null), eq(null)))
        .thenReturn(new FeedPage(List.of(), null, 1, false));
    mockMvc.perform(get("/api/v1/feed").with(httpBasic("client-a", "test-client-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.version").value(1));
  }

  @Test
  void invalidPostIsRejected() throws Exception {
    when(feed.createPost(any(), eq("hello"), eq(null), eq("short")))
        .thenThrow(new FeedException(FeedException.Kind.INVALID_REQUEST, "Idempotency key is invalid"));
    mockMvc.perform(post("/api/v1/posts")
            .with(httpBasic("client-a", "test-client-a-password"))
            .header("Idempotency-Key", "short")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"text\":\"hello\"}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void missingPostIsHidden() throws Exception {
    when(feed.feed(any(), eq("bad"), eq(null)))
        .thenThrow(new FeedException(FeedException.Kind.INVALID_REQUEST, "Cursor is invalid"));
    mockMvc.perform(get("/api/v1/feed?cursor=bad").with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(status().isBadRequest());
  }
}
