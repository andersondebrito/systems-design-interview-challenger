package io.github.systemsdesignchallenger.messaging.domain;

import java.util.Set;

public record MemberId(String value) {
  private static final Set<String> KNOWN = Set.of("client-a", "client-b", "client-c");

  public MemberId {
    if (value == null || !KNOWN.contains(value)) {
      throw new MessagingException(MessagingException.Kind.INVALID_REQUEST, "Member is invalid");
    }
  }

  public static MemberId parse(String raw) {
    return new MemberId(raw);
  }
}
