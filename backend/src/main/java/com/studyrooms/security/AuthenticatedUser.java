package com.studyrooms.security;

import java.security.Principal;

/**
 * The authenticated user attached to a STOMP session.
 *
 * REST requests use Spring's SecurityContext; STOMP frames do not carry that
 * context, so we store this small principal on the WebSocket session during
 * the CONNECT frame and read it again on every SUBSCRIBE/SEND frame.
 */
public record AuthenticatedUser(Long id, String username) implements Principal {

    @Override
    public String getName() {
        return username;
    }
}
