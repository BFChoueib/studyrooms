package com.studyrooms.websocket;

import com.studyrooms.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Connects Spring's STOMP session lifecycle to PresenceService.
 *
 * We only count the main room subscription (/topic/rooms/{id}); the presence and
 * typing sub-topics are auxiliary and do not change who is online.
 */
@Component
@RequiredArgsConstructor
public class WebSocketPresenceListener {

    private static final Logger log = LoggerFactory.getLogger(WebSocketPresenceListener.class);
    private static final Pattern ROOM_TOPIC = Pattern.compile("^/topic/rooms/(\\d+)$");

    private final PresenceService presenceService;

    @EventListener
    public void onSubscribe(SessionSubscribeEvent event) {
        StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(event.getMessage(), StompHeaderAccessor.class);

        if (accessor == null || accessor.getDestination() == null) {
            log.debug("SUBSCRIBE event without accessor/destination");
            return;
        }

        log.debug("SUBSCRIBE session={} destination={} user={}",
                accessor.getSessionId(), accessor.getDestination(), accessor.getUser());

        Matcher matcher = ROOM_TOPIC.matcher(accessor.getDestination());
        if (!matcher.matches()) {
            return;
        }

        if (accessor.getUser() instanceof AuthenticatedUser user) {
            presenceService.join(accessor.getSessionId(), Long.valueOf(matcher.group(1)), user);
        } else {
            log.debug("SUBSCRIBE to room topic without AuthenticatedUser principal");
        }
    }

    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        // Fires on a clean DISCONNECT and also when the socket drops unexpectedly.
        log.debug("DISCONNECT session={}", event.getSessionId());
        presenceService.disconnect(event.getSessionId());
    }
}
