package io.github.systemsdesignchallenger.messaging.domain;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record Conversation(
    UUID id, PairKey pairKey, Set<MemberId> members, long nextSequence, Instant createdAt) {

  public Conversation {
    members = Set.copyOf(members);
    if (members.size() != 2) {
      throw new MessagingException(MessagingException.Kind.INVALID_REQUEST, "A conversation has exactly two members");
    }
  }

  public boolean includes(MemberId member) {
    return members.contains(member);
  }

  public void requireMember(MemberId member) {
    if (!includes(member)) {
      throw new MessagingException(MessagingException.Kind.NOT_FOUND, "Conversation not found");
    }
  }

  public long allocateSequence() {
    return nextSequence + 1;
  }
}
