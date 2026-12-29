package io.github.systemsdesignchallenger.video.adapters.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.video.adapters.in.security.SecurityConfig;
import io.github.systemsdesignchallenger.video.application.AssetService;
import io.github.systemsdesignchallenger.video.application.AssetView;
import io.github.systemsdesignchallenger.video.application.PlaybackView;
import io.github.systemsdesignchallenger.video.application.UploadSession;
import io.github.systemsdesignchallenger.video.config.AppProperties;
import io.github.systemsdesignchallenger.video.domain.AssetStatus;
import io.github.systemsdesignchallenger.video.domain.VideoException;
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

@WebMvcTest(controllers = VideoController.class)
@ActiveProfiles("test")
@Import({SecurityConfig.class, ApiExceptionHandler.class, CorrelationIdFilter.class})
@EnableConfigurationProperties(AppProperties.class)
class VideoApiWebTest {
  private static final UUID ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private AssetService assets;

  @Test
  void createRequiresAuthenticationAndIdempotencyKey() throws Exception {
    mockMvc.perform(post("/api/v1/assets")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"title":"clip","contentType":"video/mp4","sizeBytes":32}
                """))
        .andExpect(status().isUnauthorized());

    mockMvc.perform(post("/api/v1/assets")
            .with(httpBasic("owner-a", "test-owner-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"title":"clip","contentType":"video/mp4","sizeBytes":32}
                """))
        .andExpect(status().isBadRequest());
  }

  @Test
  void createReturnsUploadSession() throws Exception {
    when(assets.create(any(), any(), anyString(), anyString(), anyInt()))
        .thenReturn(new UploadSession(
            ID,
            "PENDING_UPLOAD",
            "assets/owner-a/" + ID + "/source.mp4",
            "http://127.0.0.1:9000/video-assets/example",
            Instant.parse("2026-12-29T12:05:00Z"),
            Instant.parse("2026-12-29T12:10:00Z")));

    mockMvc.perform(post("/api/v1/assets")
            .with(httpBasic("owner-a", "test-owner-a-password"))
            .header("Idempotency-Key", "upload-01")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"title":"clip","contentType":"video/mp4","sizeBytes":32}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("PENDING_UPLOAD"))
        .andExpect(jsonPath("$.objectKey").value("assets/owner-a/" + ID + "/source.mp4"));
  }

  @Test
  void playbackAndForeignAssetErrors() throws Exception {
    when(assets.playback(any(), eq(ID)))
        .thenReturn(new PlaybackView(
            ID,
            "http://127.0.0.1:9000/video-assets/example",
            Instant.parse("2026-12-29T12:01:00Z"),
            "ttl"));
    mockMvc.perform(get("/api/v1/assets/" + ID + "/playback")
            .with(httpBasic("owner-a", "test-owner-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.assetId").value(ID.toString()));

    when(assets.get(any(), eq(ID))).thenThrow(new VideoException(VideoException.Kind.NOT_FOUND, "Asset was not found"));
    mockMvc.perform(get("/api/v1/assets/" + ID).with(httpBasic("owner-b", "test-owner-b-password")))
        .andExpect(status().isNotFound());
  }

  @Test
  void operatorDiagnosticsRequireOperatorRole() throws Exception {
    when(assets.diagnostics()).thenReturn(new AssetService.Diagnostics(0, 0, 0, 1, 0, true, "simulated"));
    mockMvc.perform(get("/api/v1/ops/diagnostics").with(httpBasic("owner-a", "test-owner-a-password")))
        .andExpect(status().isForbidden());
    mockMvc.perform(get("/api/v1/ops/diagnostics").with(httpBasic("operator", "test-operator-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.transcoder").value("simulated"));
  }

  @Test
  void completeReturnsReadyMetadataShape() throws Exception {
    when(assets.complete(any(), eq(ID))).thenReturn(new AssetView(
        ID,
        "clip",
        "video/mp4",
        32,
        AssetStatus.PROCESSING,
        1,
        null,
        Instant.parse("2026-12-29T12:10:00Z"),
        Instant.parse("2026-12-29T12:00:00Z"),
        Instant.parse("2026-12-29T12:00:01Z")));
    mockMvc.perform(post("/api/v1/assets/" + ID + "/complete")
            .with(httpBasic("owner-a", "test-owner-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PROCESSING"));
  }
}
