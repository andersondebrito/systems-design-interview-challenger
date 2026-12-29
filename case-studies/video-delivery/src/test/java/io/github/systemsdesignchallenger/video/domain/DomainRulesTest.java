package io.github.systemsdesignchallenger.video.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DomainRulesTest {
  @Test
  void objectKeysAreServerGeneratedAndRejectTraversal() {
    OwnerId owner = OwnerId.parse("owner-a");
    UUID id = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    assertEquals("assets/owner-a/aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa/source.mp4", ObjectKey.source(owner, id).value());
    assertThrows(VideoException.class, () -> new ObjectKey("../secret"));
    assertThrows(VideoException.class, () -> new AssetTitle(" "));
    assertThrows(VideoException.class, () -> new MediaType("video/quicktime"));
    assertThrows(VideoException.class, () -> new ByteSize(0));
    new ByteSize(12).requireAtMost(12);
    assertThrows(VideoException.class, () -> new ByteSize(13).requireAtMost(12));
  }

  @Test
  void lifecycleAndPlaybackRules() {
    assertEquals(AssetStatus.PROCESSING, AssetLifecycle.complete(AssetStatus.PENDING_UPLOAD));
    assertEquals(AssetStatus.READY, AssetLifecycle.complete(AssetStatus.READY));
    assertEquals(AssetStatus.READY, AssetLifecycle.markReady(AssetStatus.PROCESSING));
    assertEquals(AssetStatus.FAILED, AssetLifecycle.markFailed(AssetStatus.PROCESSING));
    assertEquals(AssetStatus.PROCESSING, AssetLifecycle.retry(AssetStatus.FAILED));
    assertEquals(AssetStatus.DELETED, AssetLifecycle.delete(AssetStatus.READY));
    assertThrows(VideoException.class, () -> AssetLifecycle.complete(AssetStatus.DELETED));
    assertThrows(VideoException.class, () -> AssetLifecycle.requirePlayback(AssetStatus.PROCESSING));
    AssetLifecycle.requirePlayback(AssetStatus.READY);
  }

  @Test
  void playbackGrantIsScopedAndExpires() {
    UUID asset = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    Instant now = Instant.parse("2026-12-29T12:00:00Z");
    PlaybackGrant grant = PlaybackGrant.issue(asset, now, Duration.ofSeconds(60));
    grant.requireAsset(asset);
    assertFalse(grant.expired(now.plusSeconds(59)));
    assertTrue(grant.expired(now.plusSeconds(60)));
    assertThrows(VideoException.class, () -> grant.requireAsset(UUID.randomUUID()));
    assertThrows(VideoException.class, () -> PlaybackGrant.issue(asset, now, Duration.ofHours(1)));
  }

  @Test
  void mp4HeaderAndFingerprint() {
    byte[] mp4 = new byte[] {0, 0, 0, 24, 'f', 't', 'y', 'p'};
    Mp4Header.requireFtyp(mp4);
    assertThrows(VideoException.class, () -> Mp4Header.requireFtyp(new byte[] {1, 2, 3}));
    assertThrows(VideoException.class, () -> Mp4Header.requireFtyp("not-mp4!".getBytes()));
    assertEquals(64, RequestFingerprint.sha256("clip|video/mp4|32").length());
    new IdempotencyKey("upload-01");
    assertThrows(VideoException.class, () -> new IdempotencyKey("short"));
    assertThrows(VideoException.class, () -> OwnerId.parse("Owner A"));
  }
}
