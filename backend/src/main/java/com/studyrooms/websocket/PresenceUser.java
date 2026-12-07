package com.studyrooms.websocket;

/** A user currently connected to a room (one entry even with multiple tabs). */
public record PresenceUser(Long id, String username) {
}
