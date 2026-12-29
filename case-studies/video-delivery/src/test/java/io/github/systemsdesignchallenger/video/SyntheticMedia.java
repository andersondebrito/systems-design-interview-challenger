package io.github.systemsdesignchallenger.video;

import java.nio.charset.StandardCharsets;

public final class SyntheticMedia {
  private SyntheticMedia() {}

  public static byte[] mp4() {
    byte[] payload = "SYNTHETIC-TEST-MEDIA-NO-COPYRIGHTED-FOOTAGE".getBytes(StandardCharsets.US_ASCII);
    byte[] ftyp = new byte[] {
        0, 0, 0, 24, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm', 0, 0, 0, 0, 'i', 's', 'o', 'm'
    };
    byte[] mdatHeader = new byte[] {
        0, 0, 0, (byte) (8 + payload.length), 'm', 'd', 'a', 't'
    };
    byte[] media = new byte[ftyp.length + mdatHeader.length + payload.length];
    System.arraycopy(ftyp, 0, media, 0, ftyp.length);
    System.arraycopy(mdatHeader, 0, media, ftyp.length, mdatHeader.length);
    System.arraycopy(payload, 0, media, ftyp.length + mdatHeader.length, payload.length);
    return media;
  }
}
