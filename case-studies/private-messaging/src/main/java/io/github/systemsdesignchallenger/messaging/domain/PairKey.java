package io.github.systemsdesignchallenger.messaging.domain;

public record PairKey(String value) {
  public static PairKey of(MemberId left, MemberId right) {
    if (left.equals(right)) {
      throw new MessagingException(MessagingException.Kind.INVALID_REQUEST, "A conversation needs two distinct members");
    }
    String first = left.value().compareTo(right.value()) < 0 ? left.value() : right.value();
    String second = left.value().compareTo(right.value()) < 0 ? right.value() : left.value();
    return new PairKey(first + ":" + second);
  }
}
