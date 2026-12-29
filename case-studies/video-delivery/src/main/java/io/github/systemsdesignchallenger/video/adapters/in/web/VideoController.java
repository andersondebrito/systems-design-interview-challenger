package io.github.systemsdesignchallenger.video.adapters.in.web;

import io.github.systemsdesignchallenger.video.application.AssetService;
import io.github.systemsdesignchallenger.video.application.AssetView;
import io.github.systemsdesignchallenger.video.application.PlaybackView;
import io.github.systemsdesignchallenger.video.application.UploadSession;
import io.github.systemsdesignchallenger.video.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.video.domain.OwnerId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class VideoController {
  private final AssetService assets;

  public VideoController(AssetService assets) {
    this.assets = assets;
  }

  @PostMapping("/assets")
  @ResponseStatus(HttpStatus.CREATED)
  UploadSession create(
      Principal principal,
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @Valid @RequestBody CreateAssetRequest request) {
    return assets.create(
        OwnerId.parse(principal.getName()),
        new IdempotencyKey(idempotencyKey),
        request.title(),
        request.contentType(),
        request.sizeBytes());
  }

  @PostMapping("/assets/{id}/complete")
  AssetView complete(Principal principal, @PathVariable UUID id) {
    return assets.complete(OwnerId.parse(principal.getName()), id);
  }

  @GetMapping("/assets/{id}")
  AssetView get(Principal principal, @PathVariable UUID id) {
    return assets.get(OwnerId.parse(principal.getName()), id);
  }

  @GetMapping("/assets/{id}/playback")
  PlaybackView playback(Principal principal, @PathVariable UUID id) {
    return assets.playback(OwnerId.parse(principal.getName()), id);
  }

  @DeleteMapping("/assets/{id}")
  AssetView delete(Principal principal, @PathVariable UUID id) {
    return assets.delete(OwnerId.parse(principal.getName()), id);
  }

  @GetMapping("/ops/diagnostics")
  AssetService.Diagnostics diagnostics() {
    return assets.diagnostics();
  }

  @PostMapping("/ops/assets/{id}/retry")
  AssetView retry(@PathVariable UUID id) {
    return assets.retry(id);
  }

  public record CreateAssetRequest(
      @NotBlank String title,
      @NotBlank String contentType,
      @NotNull @Min(1) @Max(1048576) Integer sizeBytes) {}
}
