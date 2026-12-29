package io.github.systemsdesignchallenger.video.domain;

public final class AssetEvent {
  public static final int VERSION = 1;
  public static final String UPLOAD_COMPLETED = "asset.upload.completed";
  public static final String READY = "asset.ready";
  public static final String FAILED = "asset.failed";
  public static final String DELETED = "asset.deleted";

  private AssetEvent() {}
}
