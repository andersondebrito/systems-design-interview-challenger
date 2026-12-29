package io.github.systemsdesignchallenger.ledger.domain;

import java.util.regex.Pattern;

public record AccountId(String value) implements Comparable<AccountId> {
  private static final Pattern PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]{0,31}$");

  public AccountId {
    if (value == null || !PATTERN.matcher(value).matches()) {
      throw new LedgerException(LedgerException.Kind.INVALID_REQUEST, "Account is invalid");
    }
  }

  public static AccountId parse(String value) {
    return new AccountId(value);
  }

  @Override
  public int compareTo(AccountId other) {
    return value.compareTo(other.value);
  }
}
