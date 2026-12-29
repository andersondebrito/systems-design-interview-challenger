package io.github.systemsdesignchallenger.video.domain;

public final class AssetLifecycle {
  private AssetLifecycle() {}

  public static AssetStatus complete(AssetStatus current) {
    return switch (current) {
      case PENDING_UPLOAD -> AssetStatus.PROCESSING;
      case PROCESSING, READY -> current;
      case FAILED, DELETED -> throw new VideoException(
          VideoException.Kind.ILLEGAL_TRANSITION, "Asset cannot be completed from " + current);
    };
  }

  public static AssetStatus markReady(AssetStatus current) {
    return switch (current) {
      case PROCESSING, FAILED -> AssetStatus.READY;
      case READY -> current;
      case PENDING_UPLOAD, DELETED -> throw new VideoException(
          VideoException.Kind.ILLEGAL_TRANSITION, "Asset cannot become READY from " + current);
    };
  }

  public static AssetStatus markFailed(AssetStatus current) {
    return switch (current) {
      case PROCESSING -> AssetStatus.FAILED;
      case FAILED -> current;
      case PENDING_UPLOAD, READY, DELETED -> throw new VideoException(
          VideoException.Kind.ILLEGAL_TRANSITION, "Asset cannot fail from " + current);
    };
  }

  public static AssetStatus retry(AssetStatus current) {
    return switch (current) {
      case FAILED -> AssetStatus.PROCESSING;
      case PROCESSING, READY -> current;
      case PENDING_UPLOAD, DELETED -> throw new VideoException(
          VideoException.Kind.ILLEGAL_TRANSITION, "Asset cannot be retried from " + current);
    };
  }

  public static AssetStatus delete(AssetStatus current) {
    if (current == AssetStatus.DELETED) {
      return current;
    }
    return AssetStatus.DELETED;
  }

  public static void requirePlayback(AssetStatus current) {
    if (current != AssetStatus.READY) {
      throw new VideoException(VideoException.Kind.CONFLICT, "Playback requires a READY asset");
    }
  }
}
