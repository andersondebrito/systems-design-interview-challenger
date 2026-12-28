package io.github.systemsdesignchallenger.feed.adapters.in.web;

import io.github.systemsdesignchallenger.feed.application.FeedPage;
import io.github.systemsdesignchallenger.feed.application.FeedService;
import io.github.systemsdesignchallenger.feed.application.FollowView;
import io.github.systemsdesignchallenger.feed.application.PostView;
import io.github.systemsdesignchallenger.feed.domain.UserId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@SecurityRequirement(name = "basic")
public class FeedController {
  private final FeedService feed;

  public FeedController(FeedService feed) {
    this.feed = feed;
  }

  @PostMapping("/api/v1/follows/{userId}")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Follow a user")
  FollowView follow(Principal principal, @PathVariable String userId) {
    return feed.follow(UserId.parse(principal.getName()), userId);
  }

  @DeleteMapping("/api/v1/follows/{userId}")
  @Operation(summary = "Unfollow a user")
  FollowView unfollow(Principal principal, @PathVariable String userId) {
    return feed.unfollow(UserId.parse(principal.getName()), userId);
  }

  @PostMapping("/api/v1/blocks/{userId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Block a user")
  void block(Principal principal, @PathVariable String userId) {
    feed.block(UserId.parse(principal.getName()), userId);
  }

  @DeleteMapping("/api/v1/blocks/{userId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Unblock a user")
  void unblock(Principal principal, @PathVariable String userId) {
    feed.unblock(UserId.parse(principal.getName()), userId);
  }

  @PostMapping("/api/v1/me/visibility")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Set the caller account visibility")
  void visibility(Principal principal, @Valid @RequestBody VisibilityRequest request) {
    feed.setVisibility(UserId.parse(principal.getName()), request.visibility());
  }

  @PostMapping("/api/v1/posts")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Create a post")
  PostView create(
      Principal principal,
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @Valid @RequestBody CreatePostRequest request) {
    return feed.createPost(
        UserId.parse(principal.getName()), request.text(), request.visibility(), idempotencyKey);
  }

  @DeleteMapping("/api/v1/posts/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Delete a post owned by the caller")
  void delete(Principal principal, @PathVariable UUID id) {
    feed.deletePost(UserId.parse(principal.getName()), id);
  }

  @GetMapping("/api/v1/feed")
  @Operation(summary = "Read the caller chronological feed")
  FeedPage feed(
      Principal principal,
      @RequestParam(required = false) String cursor,
      @RequestParam(required = false) Integer limit) {
    return feed.feed(UserId.parse(principal.getName()), cursor, limit);
  }

  public record CreatePostRequest(@NotBlank String text, String visibility) {}

  public record VisibilityRequest(@NotBlank String visibility) {}
}
