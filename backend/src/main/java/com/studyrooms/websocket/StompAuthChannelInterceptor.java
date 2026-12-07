package com.studyrooms.websocket;

import com.studyrooms.room.repository.RoomMemberRepository;
import com.studyrooms.security.AuthenticatedUser;
import com.studyrooms.security.JwtService;
import com.studyrooms.user.entity.User;
import com.studyrooms.user.repository.UserRepository;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Security gate for every STOMP frame that arrives from a client.
 *
 * CONNECT   -> requires "Authorization: Bearer <JWT>" and authenticates the session.
 * SUBSCRIBE -> allowed only on /topic/rooms/{roomId}, and only for members.
 * SEND      -> allowed only on /app/rooms/{roomId}/send, and only for members.
 *
 * Anything else is rejected, so a client cannot listen to or write into a
 * room it has not joined, even if it knows the room id.
 */
@Component
@RequiredArgsConstructor
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final Logger log = LoggerFactory.getLogger(StompAuthChannelInterceptor.class);

    private static final String BEARER_PREFIX = "Bearer ";
    private static final Pattern ROOM_SUBSCRIBE = Pattern.compile("^/topic/rooms/(\\d+)(?:/(?:presence|typing))?$");
    private static final Pattern ROOM_SEND = Pattern.compile("^/app/rooms/(\\d+)/(?:send|typing)$");

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final RoomMemberRepository roomMemberRepository;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        switch (accessor.getCommand()) {
            case CONNECT -> authenticate(accessor);
            case SUBSCRIBE -> authorizeRoom(accessor, ROOM_SUBSCRIBE, "subscribe to");
            case SEND -> authorizeRoom(accessor, ROOM_SEND, "send to");
            default -> {
                // UNSUBSCRIBE, DISCONNECT, ACK, ... need no extra checks.
            }
        }
        return message;
    }

    /** Validates the JWT during the STOMP CONNECT frame and binds a Principal to the session. */
    private void authenticate(StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader(HttpHeaders.AUTHORIZATION);
        if (header == null) {
            header = accessor.getFirstNativeHeader("authorization");
        }
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            throw new MessagingException("Missing 'Authorization: Bearer <token>' header in STOMP CONNECT");
        }

        String token = header.substring(BEARER_PREFIX.length()).trim();
        try {
            String username = jwtService.extractUsername(token);
            User user = userRepository.findByUsername(username)
                    .orElseThrow(() -> new MessagingException("User not found"));

            // From now on every SUBSCRIBE/SEND on this session is identified by this principal.
            accessor.setUser(new AuthenticatedUser(user.getId(), user.getUsername()));
            log.debug("STOMP CONNECT authenticated as {}", username);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new MessagingException("Invalid or expired token");
        }
    }

    /** Ensures the destination matches the expected room pattern and the user is a member. */
    private void authorizeRoom(StompHeaderAccessor accessor, Pattern pattern, String action) {
        String destination = accessor.getDestination();
        Matcher matcher = destination == null ? null : pattern.matcher(destination);
        if (matcher == null || !matcher.matches()) {
            throw new MessagingException("Destination not allowed: " + destination);
        }

        Principal principal = accessor.getUser();
        if (!(principal instanceof AuthenticatedUser user)) {
            throw new MessagingException("Not authenticated: connect with a valid JWT first");
        }

        Long roomId = Long.valueOf(matcher.group(1));
        if (!roomMemberRepository.existsByRoom_IdAndUser_Id(roomId, user.id())) {
            throw new MessagingException("You must join room " + roomId + " before you can " + action + " it");
        }
    }
}
