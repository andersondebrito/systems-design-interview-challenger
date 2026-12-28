package io.github.systemsdesignchallenger.search.adapters.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.search.adapters.in.security.SecurityConfig;
import io.github.systemsdesignchallenger.search.application.CatalogService;
import io.github.systemsdesignchallenger.search.application.CatalogStore;
import io.github.systemsdesignchallenger.search.application.IndexerService;
import io.github.systemsdesignchallenger.search.application.ProductView;
import io.github.systemsdesignchallenger.search.application.ReindexService;
import io.github.systemsdesignchallenger.search.application.SearchPage;
import io.github.systemsdesignchallenger.search.application.SearchService;
import io.github.systemsdesignchallenger.search.config.AppProperties;
import io.github.systemsdesignchallenger.search.domain.SearchException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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

@WebMvcTest(controllers = ProductController.class)
@ActiveProfiles("test")
@Import({SecurityConfig.class, ApiExceptionHandler.class, CorrelationIdFilter.class})
@EnableConfigurationProperties(AppProperties.class)
class SearchApiWebTest {
  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private CatalogService catalog;

  @MockitoBean
  private SearchService search;

  @MockitoBean
  private ReindexService reindex;

  @MockitoBean
  private IndexerService indexer;

  @MockitoBean
  private CatalogStore store;

  @Test
  void createRequiresAuthentication() throws Exception {
    mockMvc.perform(post("/api/v1/products")
            .header("Idempotency-Key", "product-key-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content(body()))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void readerCannotCreate() throws Exception {
    mockMvc.perform(post("/api/v1/products")
            .with(httpBasic("reader-a", "test-reader-a-password"))
            .header("Idempotency-Key", "product-key-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content(body()))
        .andExpect(status().isForbidden());
  }

  @Test
  void createAndSearchSucceed() throws Exception {
    UUID id = UUID.fromString("11111111-1111-1111-1111-111111111111");
    when(catalog.create(anyString(), anyString(), anyString(), anyString(), anyString(), any(), any(), anyString()))
        .thenReturn(new ProductView(
            id, "tenant-a", "SKU-1", "Notebook", "A lined notebook", "office", 499, "TENANT", 1, Instant.parse("2026-12-28T00:00:00Z")));
    when(search.search(anyString(), any(), any(), any(), any()))
        .thenReturn(new SearchPage(
            List.of(),
            null,
            Map.of(),
            new SearchPage.Freshness(SearchService.FRESHNESS_POLICY, 1, 0, true)));
    mockMvc.perform(post("/api/v1/products")
            .with(httpBasic("editor-a", "test-editor-a-password"))
            .header("Idempotency-Key", "product-key-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content(body()))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.sku").value("SKU-1"));
    mockMvc.perform(get("/api/v1/search?q=notebook").with(httpBasic("reader-a", "test-reader-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.freshness.lagging").value(true));
  }

  @Test
  void invalidCreateIsRejected() throws Exception {
    when(catalog.create(anyString(), anyString(), anyString(), anyString(), anyString(), any(), any(), anyString()))
        .thenThrow(new SearchException(SearchException.Kind.INVALID_REQUEST, "SKU is invalid"));
    mockMvc.perform(post("/api/v1/products")
            .with(httpBasic("editor-a", "test-editor-a-password"))
            .header("Idempotency-Key", "product-key-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content(body()))
        .andExpect(status().isBadRequest());
  }

  private static String body() {
    return "{\"sku\":\"SKU-1\",\"name\":\"Notebook\",\"description\":\"A lined notebook\",\"category\":\"office\",\"priceCents\":499,\"visibility\":\"TENANT\"}";
  }
}
