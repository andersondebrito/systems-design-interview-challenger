package io.github.systemsdesignchallenger.messaging.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DomainRulesTest {
  @Test
  void rejectsSelfConversationAndOversizedText() {
    assertThrows(MessagingException.class, () -> PairKey.of(MemberId.parse("client-a"), MemberId.parse("client-a")));
    assertThrows(MessagingException.class, () -> new MessageText(""));
    assertThrows(MessagingException.class, () -> new MessageText("x".repeat(2001)));
    assertThrows(MessagingException.class, () -> MemberId.parse("intruder"));
  }

  @Test
  void pairKeyIsStableAndMembershipHidesConversation() {
    PairKey left = PairKey.of(MemberId.parse("client-a"), MemberId.parse("client-b"));
    PairKey right = PairKey.of(MemberId.parse("client-b"), MemberId.parse("client-a"));
    assertEquals(left, right);
    Conversation conversation = new Conversation(
        UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
        left,
        Set.of(MemberId.parse("client-a"), MemberId.parse("client-b")),
        0,
        Instant.parse("2026-12-28T12:00:00Z"));
    MessagingException hidden = assertThrows(
        MessagingException.class, () -> conversation.requireMember(MemberId.parse("client-c")));
    assertEquals(MessagingException.Kind.NOT_FOUND, hidden.kind());
  }

  @Test
  void sequenceAndReadWatermarkAreMonotonic() {
    Conversation conversation = new Conversation(
        UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
        PairKey.of(MemberId.parse("client-a"), MemberId.parse("client-b")),
        Set.of(MemberId.parse("client-a"), MemberId.parse("client-b")),
        2,
        Instant.parse("2026-12-28T12:00:00Z"));
    assertEquals(3, conversation.allocateSequence());
    ReadWatermark watermark = new ReadWatermark(2);
    assertEquals(2, watermark.advance(1, 3).sequence());
    assertEquals(3, watermark.advance(3, 3).sequence());
    assertThrows(MessagingException.class, () -> watermark.advance(4, 3));
  }

  @Test
  void cursorAndLimitAreBounded() {
    assertEquals(4, HistoryCursor.parse("4").beforeSequence());
    assertThrows(MessagingException.class, () -> HistoryCursor.parse("0"));
    assertThrows(MessagingException.class, () -> PageLimit.parse(0));
    assertThrows(MessagingException.class, () -> PageLimit.parse(51));
    assertEquals(20, PageLimit.parse(null).value());
  }

  @Test
  void messageAndEventCarryIdentityWithoutChangingTextRules() {
    ClientMessageId clientId = ClientMessageId.parse("client-msg-1");
    assertEquals("client-msg-1", clientId.value());
    assertThrows(MessagingException.class, () -> ClientMessageId.parse("short"));
    Message message = new Message(
        UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"),
        UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
        MemberId.parse("client-a"),
        clientId,
        1,
        new MessageText("hello"),
        Instant.parse("2026-12-28T12:00:00Z"));
    assertEquals(1, message.sequence());
    assertThrows(
        MessagingException.class,
        () -> new Message(
            message.id(), message.conversationId(), message.senderId(), clientId, 0, message.text(), message.createdAt()));
    MessageEvent event = MessageEvent.persisted(
        message.createdAt(), "corr-1", message.conversationId(), message.id(), 1, "client-a");
    assertEquals(MessageEvent.PERSISTED, event.eventType());
    assertEquals(1, event.eventVersion());
    assertEquals(DeliveryState.PERSISTED, DeliveryState.valueOf("PERSISTED"));
    assertEquals(DeliveryState.DELIVERED, DeliveryState.valueOf("DELIVERED"));
    assertEquals(DeliveryState.READ, DeliveryState.valueOf("READ"));
    assertThrows(MessagingException.class, () -> new ReadWatermark(-1));
    assertThrows(MessagingException.class, () -> HistoryCursor.parse("nope"));
    Conversation conversation = new Conversation(
        message.conversationId(),
        PairKey.of(MemberId.parse("client-a"), MemberId.parse("client-b")),
        Set.of(MemberId.parse("client-a"), MemberId.parse("client-b")),
        1,
        message.createdAt());
    conversation.requireMember(MemberId.parse("client-a"));
    assertEquals(true, conversation.includes(MemberId.parse("client-b")));
  }
}
