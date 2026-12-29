package io.github.systemsdesignchallenger.ledger.domain;

import java.util.regex.Pattern;

public record SourceId(String value) {
  private static final Pattern PATTERN = Pattern.compile("^[A-Za-z0-9._:-]{8,64}$");

  public SourceId {
    if (value == null || !PATTERN.matcher(value).matches()) {
      throw new LedgerException(LedgerException.Kind.INVALID_REQUEST, "Source id is invalid");
    }
  }

  public static SourceId parse(String value) {
    return new SourceId(value);
  }
}
