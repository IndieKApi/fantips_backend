package com.funtip.obs;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import com.funtip.config.WebSocketConnectedEvent;
import com.funtip.repository.StreamerRepository;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class AlertWebSocketHandler extends TextWebSocketHandler {

    private final StreamerRepository       streamerRepo;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private final Map<String, List<WebSocketSession>> sessions = new ConcurrentHashMap<>();

    // ── OBS connects ──────────────────────────────────────
    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {

        String streamKey   = extractStreamKey(session);
        String overlayType = extractOverlayType(session);

        boolean valid = streamerRepo.findByStreamKey(streamKey).isPresent();
        if (!valid) {
            session.close(CloseStatus.NOT_ACCEPTABLE);
            System.out.println("Invalid streamKey: " + streamKey);
            return;
        }

        String key = buildKey(streamKey, overlayType);
        sessions.computeIfAbsent(key, k -> new CopyOnWriteArrayList<>()).add(session);
        System.out.println("OBS connected → " + key);

        // Publish event with overlayType so AlertService syncs only the right widget
        eventPublisher.publishEvent(new WebSocketConnectedEvent(this, streamKey, overlayType));
    }

    // ── OBS disconnects ───────────────────────────────────
    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String streamKey   = extractStreamKey(session);
        String overlayType = extractOverlayType(session);
        String key         = buildKey(streamKey, overlayType);

        List<WebSocketSession> list = sessions.get(key);
        if (list != null) {
            list.remove(session);
            if (list.isEmpty()) sessions.remove(key);
        }
        System.out.println("OBS disconnected → " + key);
    }

    // ── Send to specific OBS overlay ─────────────────────
    public void sendToOverlay(String streamKey, String overlayType, Object data) {
        String key = buildKey(streamKey, overlayType);

        List<WebSocketSession> targets = sessions.get(key);
        if (targets == null || targets.isEmpty()) {
            System.out.println("No OBS connected for: " + key);
            return;
        }

        try {
            String json     = objectMapper.writeValueAsString(data);
            TextMessage msg = new TextMessage(json);
            for (WebSocketSession s : targets) {
                if (s.isOpen()) s.sendMessage(msg);
            }
            System.out.println("Sent to → " + key);
        } catch (Exception e) {
            System.err.println("Failed to send: " + e.getMessage());
        }
    }

    // ── Send to dashboard ─────────────────────────────────
    public void sendToDashboard(String streamKey, Object data) {
        String key = buildKey(streamKey, "dashboard");

        List<WebSocketSession> targets = sessions.get(key);
        if (targets == null || targets.isEmpty()) {
            System.out.println("No dashboard connected for: " + key);
            return;
        }

        try {
            String json = objectMapper.writeValueAsString(data);
            for (WebSocketSession s : targets) {
                if (s.isOpen()) s.sendMessage(new TextMessage(json));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // ── Helpers ───────────────────────────────────────────

    private String extractStreamKey(WebSocketSession session) {
        String[] parts = session.getUri().getPath().split("/");
        return parts[parts.length - 2];
    }

    private String extractOverlayType(WebSocketSession session) {
        String   path  = session.getUri().getPath();
        String[] parts = path.split("/");

        if (path.contains("/alerts/"))                        return parts[parts.length - 1];
        if (parts[parts.length - 1].equals("dashboard"))     return "dashboard";
        return "unknown";
    }

    private String buildKey(String streamKey, String overlayType) {
        return streamKey + ":" + overlayType;
    }
}