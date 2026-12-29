package io.github.systemsdesignchallenger.dispatch.adapters.in.web;

import io.github.systemsdesignchallenger.dispatch.application.DispatchService;
import io.github.systemsdesignchallenger.dispatch.application.DispatchView;
import io.github.systemsdesignchallenger.dispatch.application.IdempotentResponse;
import io.github.systemsdesignchallenger.dispatch.domain.ActorId;
import io.github.systemsdesignchallenger.dispatch.domain.DispatchException;
import io.github.systemsdesignchallenger.dispatch.domain.IdempotencyKey;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/v1")
public class DispatchController {
  private final DispatchService dispatch;
  private final ObjectMapper mapper;

  public DispatchController(DispatchService dispatch, ObjectMapper mapper) {
    this.dispatch = dispatch;
    this.mapper = mapper;
  }

  @PostMapping("/drivers/me/location")
  DispatchView.LocationView updateLocation(Authentication authentication, @Valid @RequestBody LocationRequest request) {
    requireRole(authentication, "ROLE_DRIVER");
    return dispatch.updateLocation(
        ActorId.parse(authentication.getName()),
        request.latitude(),
        request.longitude(),
        request.sequence(),
        request.recordedAt());
  }

  @GetMapping("/drivers/me/offers")
  DispatchView.OfferView currentOffer(Authentication authentication) {
    requireRole(authentication, "ROLE_DRIVER");
    return dispatch.currentOffer(ActorId.parse(authentication.getName()));
  }

  @PostMapping("/rides")
  ResponseEntity<DispatchView.RideView> createRide(
      Authentication authentication,
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @Valid @RequestBody CreateRideRequest request) {
    requireRole(authentication, "ROLE_RIDER");
    IdempotentResponse result = dispatch.createRide(
        ActorId.parse(authentication.getName()),
        IdempotencyKey.parse(idempotencyKey),
        request.pickupLatitude(),
        request.pickupLongitude());
    return ResponseEntity.status(result.status()).body(read(result.body(), DispatchView.RideView.class));
  }

  @GetMapping("/rides/{id}")
  DispatchView.RideView getRide(Authentication authentication, @PathVariable UUID id) {
    return dispatch.getRide(
        ActorId.parse(authentication.getName()),
        hasRole(authentication, "ROLE_DRIVER"),
        hasRole(authentication, "ROLE_OPERATOR"),
        id);
  }

  @PostMapping("/rides/{id}/accept")
  ResponseEntity<DispatchView.RideView> accept(
      Authentication authentication,
      @PathVariable UUID id,
      @RequestHeader("Idempotency-Key") String idempotencyKey) {
    requireRole(authentication, "ROLE_DRIVER");
    IdempotentResponse result = dispatch.accept(
        ActorId.parse(authentication.getName()), IdempotencyKey.parse(idempotencyKey), id);
    return ResponseEntity.status(result.status()).body(read(result.body(), DispatchView.RideView.class));
  }

  @PostMapping("/rides/{id}/cancel")
  DispatchView.RideView cancel(Authentication authentication, @PathVariable UUID id) {
    return dispatch.cancel(
        ActorId.parse(authentication.getName()), hasRole(authentication, "ROLE_DRIVER"), id);
  }

  @PostMapping("/rides/{id}/complete")
  DispatchView.RideView complete(Authentication authentication, @PathVariable UUID id) {
    requireRole(authentication, "ROLE_DRIVER");
    return dispatch.complete(ActorId.parse(authentication.getName()), id);
  }

  @PostMapping("/ops/cleanup")
  DispatchView.CleanupResult cleanup(Authentication authentication) {
    requireRole(authentication, "ROLE_OPERATOR");
    return dispatch.cleanup();
  }

  @PostMapping("/ops/rebuild-index")
  DispatchView.RebuildResult rebuild(Authentication authentication) {
    requireRole(authentication, "ROLE_OPERATOR");
    return dispatch.rebuildIndex();
  }

  @GetMapping("/ops/diagnostics")
  DispatchView.Diagnostics diagnostics(Authentication authentication) {
    requireRole(authentication, "ROLE_OPERATOR");
    return dispatch.diagnostics();
  }

  private static void requireRole(Authentication authentication, String role) {
    if (!hasRole(authentication, role)) {
      throw new DispatchException(DispatchException.Kind.FORBIDDEN, "Role is not allowed");
    }
  }

  private static boolean hasRole(Authentication authentication, String role) {
    return authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority).anyMatch(role::equals);
  }

  private <T> T read(String body, Class<T> type) {
    try {
      return mapper.readValue(body, type);
    } catch (Exception ex) {
      throw new IllegalStateException("JSON read failed", ex);
    }
  }

  public record LocationRequest(
      @NotNull Double latitude, @NotNull Double longitude, @NotNull Long sequence, @NotNull Instant recordedAt) {}

  public record CreateRideRequest(@NotNull Double pickupLatitude, @NotNull Double pickupLongitude) {}
}
