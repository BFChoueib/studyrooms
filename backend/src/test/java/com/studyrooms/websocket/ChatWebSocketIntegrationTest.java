package com.studyrooms.websocket;

import com.studyrooms.auth.dto.AuthResponse;
import com.studyrooms.message.dto.ChatMessageResponse;
import com.studyrooms.message.dto.MessageHistoryResponse;
import com.studyrooms.message.dto.SendMessageRequest;
import com.studyrooms.room.dto.RoomResponse;
import com.studyrooms.websocket.PresenceUser;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.lang.reflect.Type;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end WebSocket test against a real PostgreSQL container:
 * register two users over REST, connect over STOMP with a JWT, send a message,
 * receive it live, and verify it was persisted and returned by the history API.
 *
 * Docker must be running (Testcontainers starts postgres:16-alpine).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class ChatWebSocketIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void messageSentOverStompIsBroadcastAndPersisted() throws Exception {
        AuthResponse alice = register("it_alice");
        AuthResponse bob = register("it_bob");

        RoomResponse room = createRoom(alice.token(), "Integration room");
        joinRoom(room.id(), bob.token());

        WebSocketStompClient stompClient = new WebSocketStompClient(new StandardWebSocketClient());
        // Reuse the application ObjectMapper so java.time (Instant) is supported.
        stompClient.setMessageConverter(new MappingJackson2MessageConverter(objectMapper));

        StompHeaders connectHeaders = new StompHeaders();
        connectHeaders.add("Authorization", "Bearer " + alice.token());

        StompSession session = stompClient.connectAsync(
                        "ws://localhost:" + port + "/ws-native",
                        new WebSocketHttpHeaders(),
                        connectHeaders,
                        new StompSessionHandlerAdapter() {
                        })
                .get(5, TimeUnit.SECONDS);

        BlockingQueue<PresenceUser[]> presence = new LinkedBlockingQueue<>();
        session.subscribe("/topic/rooms/" + room.id() + "/presence", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return PresenceUser[].class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                presence.add((PresenceUser[]) payload);
            }
        });

        BlockingQueue<ChatMessageResponse> received = new LinkedBlockingQueue<>();
        session.subscribe("/topic/rooms/" + room.id(), new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return ChatMessageResponse.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                received.add((ChatMessageResponse) payload);
            }
        });

        // The presence broadcast proves the server has processed our room
        // SUBSCRIBE, so the next SEND cannot race the subscription.
        PresenceUser[] online = presence.poll(5, TimeUnit.SECONDS);
        assertNotNull(online, "presence update should arrive after subscribing");
        assertEquals("it_alice", online[0].username());

        session.send("/app/rooms/" + room.id() + "/send",
                new SendMessageRequest("hello integration"));

        ChatMessageResponse message = received.poll(5, TimeUnit.SECONDS);
        assertNotNull(message, "client should receive the broadcast");
        assertEquals("hello integration", message.content());
        assertEquals("it_alice", message.sender().username());
        assertNotNull(message.id(), "message must be persisted before broadcast");

        ResponseEntity<MessageHistoryResponse> history = rest.exchange(
                "/api/rooms/" + room.id() + "/messages?size=10",
                HttpMethod.GET,
                new HttpEntity<>(authHeaders(alice.token())),
                MessageHistoryResponse.class);

        assertEquals(HttpStatus.OK, history.getStatusCode());
        assertNotNull(history.getBody());
        assertEquals(1, history.getBody().messages().size());
        assertEquals(message.id(), history.getBody().messages().get(0).id());
        assertTrue(history.getBody().messages().get(0).content().contains("hello integration"));

        session.disconnect();
    }

    // ---------- helpers ----------

    private AuthResponse register(String username) {
        Map<String, String> body = Map.of(
                "username", username,
                "email", username + "@example.com",
                "password", "Password123!");

        ResponseEntity<AuthResponse> response =
                rest.postForEntity("/api/auth/register", body, AuthResponse.class);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        return response.getBody();
    }

    private RoomResponse createRoom(String token, String name) {
        Map<String, String> body = Map.of("name", name, "description", "WebSocket integration test");

        ResponseEntity<RoomResponse> response = rest.exchange(
                "/api/rooms",
                HttpMethod.POST,
                new HttpEntity<>(body, authHeaders(token)),
                RoomResponse.class);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        return response.getBody();
    }

    private void joinRoom(Long roomId, String token) {
        ResponseEntity<RoomResponse> response = rest.exchange(
                "/api/rooms/" + roomId + "/join",
                HttpMethod.POST,
                new HttpEntity<>(authHeaders(token)),
                RoomResponse.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
    }

    private HttpHeaders authHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }
}
