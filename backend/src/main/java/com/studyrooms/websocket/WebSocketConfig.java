package com.studyrooms.websocket;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * WebSocket / STOMP setup.
 *
 * Concepts (vs REST):
 * - REST: the client asks, the server answers, the connection ends. Request/response.
 * - WebSocket: one long-lived TCP connection stays open; either side can push
 *   messages at any time. That is what makes chat "live".
 * - STOMP: a tiny text protocol on top of WebSocket (like HTTP on top of TCP).
 *   It adds destinations ("/app/...", "/topic/...") and frames (CONNECT, SUBSCRIBE, SEND).
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final StompAuthChannelInterceptor stompAuthChannelInterceptor;
    private final String frontendOrigin;

    public WebSocketConfig(StompAuthChannelInterceptor stompAuthChannelInterceptor,
                           @Value("${app.cors.allowed-origin}") String frontendOrigin) {
        this.stompAuthChannelInterceptor = stompAuthChannelInterceptor;
        this.frontendOrigin = frontendOrigin;
    }

    /**
     * The URL clients connect to: /ws (with SockJS fallback transports).
     * The HTTP handshake itself is public; the JWT is checked on STOMP CONNECT.
     * (Browsers cannot set custom headers on the SockJS handshake, so the token
     * travels inside the first STOMP frame instead.)
     */
    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // SockJS endpoint used by the React app and the test page.
        registry.addEndpoint("/ws")
                // SockJS checks the browser Origin header.
                .setAllowedOriginPatterns(frontendOrigin, "http://localhost:8083", "http://127.0.0.1:8083")
                .withSockJS();

        // Plain WebSocket endpoint for non-browser clients and automated tests
        // (SockJS adds its own framing that Node test clients would have to emulate).
        registry.addEndpoint("/ws-native")
                .setAllowedOriginPatterns(frontendOrigin, "http://localhost:8083", "http://127.0.0.1:8083");
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // In-memory broker: /topic for broadcasts, /queue for user-specific messages.
        registry.enableSimpleBroker("/topic", "/queue");
        // Client SEND destinations are prefixed with /app and routed to @MessageMapping methods.
        registry.setApplicationDestinationPrefixes("/app");
        // /user/... destinations are resolved per authenticated session.
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        // Every frame coming FROM the client passes through the JWT/membership gate.
        registration.interceptors(stompAuthChannelInterceptor);
    }
}
