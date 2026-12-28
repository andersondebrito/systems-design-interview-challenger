package io.github.systemsdesignchallenger.urlshortener.adapters.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.urlshortener.adapters.in.security.SecurityConfig;
import io.github.systemsdesignchallenger.urlshortener.application.LinkService;
import io.github.systemsdesignchallenger.urlshortener.application.LinkView;
import io.github.systemsdesignchallenger.urlshortener.application.RedirectDecision;
import io.github.systemsdesignchallenger.urlshortener.config.AppProperties;
import io.github.systemsdesignchallenger.urlshortener.domain.LinkStatus;
import io.github.systemsdesignchallenger.urlshortener.domain.UrlShortenerException;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {LinkController.class, RedirectController.class})
@ActiveProfiles("test")
@Import({SecurityConfig.class, ApiExceptionHandler.class, BodySizeFilter.class, CorrelationIdFilter.class})
@EnableConfigurationProperties(AppProperties.class)
class LinkApiWebTest {
  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private LinkService links;

  @Test
  void createRequiresAuthenticationAndReturns201() throws Exception {
    when(links.create(any(), eq("https://example.com/a"), isNull(), isNull(), isNull()))
        .thenReturn(view("Ab12Cd34", "https://example.com/a"));

    mockMvc.perform(post("/api/v1/links")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"destination\":\"https://example.com/a\"}"))
        .andExpect(status().isUnauthorized());

    mockMvc.perform(post("/api/v1/links")
            .with(httpBasic("owner-a", "test-owner-a-password"))
            .header("X-Correlation-Id", "corr-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"destination\":\"https://example.com/a\"}"))
        .andExpect(status().isCreated())
        .andExpect(header().string("X-Correlation-Id", "corr-1"))
        .andExpect(jsonPath("$.code").value("Ab12Cd34"))
        .andExpect(jsonPath("$.link").value("http://127.0.0.1:8080/r/Ab12Cd34"));
  }

  @Test
  void invalidDestinationIsAProblemDetail() throws Exception {
    when(links.create(any(), anyString(), any(), any(), any()))
        .thenThrow(new UrlShortenerException(
            UrlShortenerException.Kind.INVALID_DESTINATION, "Destination scheme is not allowed"));

    mockMvc.perform(post("/api/v1/links")
            .with(httpBasic("owner-a", "test-owner-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"destination\":\"javascript:alert(1)\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(400))
        .andExpect(jsonPath("$.correlationId").exists());
  }

  @Test
  void redirectUses302AndAnExplicitCachePolicy() throws Exception {
    when(links.resolve("Ab12Cd34"))
        .thenReturn(new RedirectDecision.Found("https://example.com/a", "cache"));

    mockMvc.perform(get("/r/Ab12Cd34"))
        .andExpect(status().isFound())
        .andExpect(header().string("Location", "https://example.com/a"))
        .andExpect(header().string("X-Redirect-Source", "cache"))
        .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
    mockMvc.perform(head("/r/Ab12Cd34"))
        .andExpect(status().isFound())
        .andExpect(header().string("Location", "https://example.com/a"));
  }

  @Test
  void missingAndExpiredLinksUse404And410() throws Exception {
    when(links.resolve("missing1")).thenReturn(new RedirectDecision.Missing());
    when(links.resolve("expired1")).thenReturn(new RedirectDecision.Gone());

    mockMvc.perform(get("/r/missing1")).andExpect(status().isNotFound());
    mockMvc.perform(get("/r/expired1")).andExpect(status().isGone());
  }

  @Test
  void oversizedBodyIsRejected() throws Exception {
    String body = "{\"destination\":\"https://example.com/" + "a".repeat(9000) + "\"}";
    mockMvc.perform(post("/api/v1/links")
            .with(httpBasic("owner-a", "test-owner-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content(body))
        .andExpect(status().isPayloadTooLarge());
  }

  @Test
  void deleteReturns204() throws Exception {
    mockMvc.perform(delete("/api/v1/links/Ab12Cd34").with(httpBasic("owner-a", "test-owner-a-password")))
        .andExpect(status().isNoContent());
  }

  private static LinkView view(String code, String destination) {
    return new LinkView(
        code,
        destination,
        LinkStatus.ACTIVE,
        0L,
        Instant.parse("2026-06-01T00:00:00Z"),
        null,
        "http://127.0.0.1:8080/r/" + code);
  }
}
