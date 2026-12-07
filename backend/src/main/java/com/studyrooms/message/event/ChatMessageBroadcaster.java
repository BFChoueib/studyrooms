package com.studyrooms.message.event;

import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Broadcasts a saved message to the room topic only AFTER the transaction commits.
 * If saving fails, subscribers never receive a message that does not exist in the DB.
 */
@Component
@RequiredArgsConstructor
public class ChatMessageBroadcaster {

    public static final String ROOM_TOPIC_PREFIX = "/topic/rooms/";

    private final SimpMessagingTemplate messagingTemplate;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMessageCreated(MessageCreatedEvent event) {
        messagingTemplate.convertAndSend(
                ROOM_TOPIC_PREFIX + event.message().roomId(),
                event.message());
    }
}
