package io.github.systemsdesignchallenger.messaging.adapters.in.web;

import io.github.systemsdesignchallenger.messaging.application.ConversationView;
import io.github.systemsdesignchallenger.messaging.application.HistoryPage;
import io.github.systemsdesignchallenger.messaging.application.MessageView;
import io.github.systemsdesignchallenger.messaging.application.MessagingService;
import io.github.systemsdesignchallenger.messaging.application.ReadReceiptView;
import io.github.systemsdesignchallenger.messaging.domain.MemberId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@SecurityRequirement(name = "basic")
public class MessagingController {
  private final MessagingService messaging;

  public MessagingController(MessagingService messaging) {
    this.messaging = messaging;
  }

  @PostMapping("/api/v1/conversations")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Create or return a two-person conversation")
  ConversationView create(Principal principal, @Valid @RequestBody CreateConversationRequest request) {
    return messaging.create(MemberId.parse(principal.getName()), request.peerId());
  }

  @PostMapping("/api/v1/conversations/{id}/messages")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Persist a message in a conversation")
  MessageView send(
      Principal principal, @PathVariable UUID id, @Valid @RequestBody SendMessageRequest request) {
    return messaging.send(
        MemberId.parse(principal.getName()), id, request.clientMessageId(), request.text());
  }

  @GetMapping("/api/v1/conversations/{id}/messages")
  @Operation(summary = "Read conversation history with a keyset cursor")
  HistoryPage history(
      Principal principal,
      @PathVariable UUID id,
      @RequestParam(required = false) String before,
      @RequestParam(required = false) Integer limit) {
    return messaging.history(MemberId.parse(principal.getName()), id, before, limit);
  }

  @PostMapping("/api/v1/conversations/{id}/read-receipt")
  @Operation(summary = "Advance the caller read high-watermark")
  ReadReceiptView read(
      Principal principal, @PathVariable UUID id, @Valid @RequestBody ReadReceiptRequest request) {
    return messaging.read(MemberId.parse(principal.getName()), id, request.sequence());
  }

  public record CreateConversationRequest(@NotBlank String peerId) {}

  public record SendMessageRequest(@NotBlank String clientMessageId, @NotBlank String text) {}

  public record ReadReceiptRequest(@NotNull Long sequence) {}
}
