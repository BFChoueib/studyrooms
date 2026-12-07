package com.studyrooms.websocket;

import com.studyrooms.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks who is connected to each room and broadcasts the unique user list to
 * /topic/rooms/{id}/presence.
 *
 * Only STOMP sessions (not HTTP requests) count as "online". A user with two
 * browser tabs appears once because we deduplicate by user id.
 */
@Service
@RequiredArgsConstructor
public class PresenceService {

    public static final String PRESENCE_TOPIC_PREFIX = "/topic/rooms/";

    private static final Logger log = LoggerFactory.getLogger(PresenceService.class);

    private final SimpMessagingTemplate messagingTemplate;

    /** sessionId -> session info (a session can be in one room at a time). */
    private final Map<String, SessionInfo> sessions = new ConcurrentHashMap<>();

    /** roomId -> session ids currently subscribed to that room. */
    private final Map<Long, Set<String>> roomSessions = new ConcurrentHashMap<>();

    public synchronized void join(String sessionId, Long roomId, AuthenticatedUser user) {
        SessionInfo existing = sessions.get(sessionId);
        if (existing != null) {
            if (existing.roomId().equals(roomId) && existing.userId().equals(user.id())) {
                return; // already counted (e.g. duplicate SUBSCRIBE)
            }
            removeInternal(sessionId);
            broadcast(existing.roomId());
        }

        sessions.put(sessionId, new SessionInfo(roomId, user.id(), user.username()));
        roomSessions.computeIfAbsent(roomId, ignored -> ConcurrentHashMap.newKeySet()).add(sessionId);
        log.debug("JOIN session={} room={} user={} online={}", sessionId, roomId, user.username(), onlineUsers(roomId));
        broadcast(roomId);
    }

    public synchronized void disconnect(String sessionId) {
        SessionInfo info = sessions.remove(sessionId);
        if (info == null) {
            return;
        }
        Set<String> room = roomSessions.get(info.roomId());
        if (room != null) {
            room.remove(sessionId);
            if (room.isEmpty()) {
                roomSessions.remove(info.roomId());
            }
        }
        log.debug("LEAVE session={} room={} user={} online={}", sessionId, info.roomId(), info.username(), onlineUsers(info.roomId()));
        broadcast(info.roomId());
    }

    public List<PresenceUser> onlineUsers(Long roomId) {
        Set<String> sessionIds = roomSessions.getOrDefault(roomId, Set.of());
        Map<Long, String> usersById = new TreeMap<>();

        for (String sessionId : sessionIds) {
            SessionInfo info = sessions.get(sessionId);
            if (info != null) {
                usersById.putIfAbsent(info.userId(), info.username());
            }
        }

        return usersById.entrySet().stream()
                .map(entry -> new PresenceUser(entry.getKey(), entry.getValue()))
                .sorted((a, b) -> a.username().compareToIgnoreCase(b.username()))
                .toList();
    }

    private void removeInternal(String sessionId) {
        SessionInfo info = sessions.remove(sessionId);
        if (info == null) {
            return;
        }
        Set<String> room = roomSessions.get(info.roomId());
        if (room != null) {
            room.remove(sessionId);
            if (room.isEmpty()) {
                roomSessions.remove(info.roomId());
            }
        }
    }

    private void broadcast(Long roomId) {
        messagingTemplate.convertAndSend(
                PRESENCE_TOPIC_PREFIX + roomId + "/presence",
                onlineUsers(roomId));
    }

    private record SessionInfo(Long roomId, Long userId, String username) {
    }
}
