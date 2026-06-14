package com.funtip.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import com.funtip.entity.Streamer;
import com.funtip.repository.StreamerRepository;

@Service
public class YouTubeService {

    @Value("${google.client.id}")
    private String clientId;

    @Value("${google.client.secret}")
    private String clientSecret;

    @Value("${google.tokenUrl}")
    private String tokenUrl;

    private final RestTemplate restTemplate;
    private final StreamerRepository streamerRepository;

    public YouTubeService(RestTemplate restTemplate,
                          StreamerRepository streamerRepository) {
        this.restTemplate = restTemplate;
        this.streamerRepository = streamerRepository;
    }

    // ─────────────────────────────────────────────
    // PRIVATE — refresh token if expired
    // ─────────────────────────────────────────────
    private String getValidAccessToken(Streamer streamer) {

        if (streamer.getTokenExpiresAt() != null &&
            streamer.getTokenExpiresAt().isAfter(LocalDateTime.now().plusMinutes(5))) {
            return streamer.getGoogleAccessToken();
        }

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("client_id",     clientId);
        params.add("client_secret", clientSecret);
        params.add("refresh_token", streamer.getGoogleRefreshToken());
        params.add("grant_type",    "refresh_token");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        ResponseEntity<Map> response = restTemplate.postForEntity(
                tokenUrl,
                new HttpEntity<>(params, headers),
                Map.class
        );

        Map<String, Object> body = response.getBody();
        String newAccessToken    = (String) body.get("access_token");
        Integer expiresIn        = (Integer) body.get("expires_in");

        streamer.setGoogleAccessToken(newAccessToken);
        streamer.setTokenExpiresAt(LocalDateTime.now().plusSeconds(expiresIn));
        streamerRepository.save(streamer);

        return newAccessToken;
    }

    // ─────────────────────────────────────────────
    // PRIVATE — get live chat ID of active stream
    // ─────────────────────────────────────────────
    private String getLiveChatId(String accessToken) {

        String url = "https://www.googleapis.com/youtube/v3/liveBroadcasts"
                + "?part=snippet"
                + "&broadcastStatus=active"
                + "&broadcastType=all";

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);

        ResponseEntity<Map> response = restTemplate.exchange(
                url, HttpMethod.GET,
                new HttpEntity<>(headers),
                Map.class
        );

        List<Map<String, Object>> items =
                (List<Map<String, Object>>) response.getBody().get("items");

        if (items == null || items.isEmpty()) {
            throw new RuntimeException("No active live stream found");
        }

        Map<String, Object> snippet = (Map<String, Object>) items.get(0).get("snippet");
        return (String) snippet.get("liveChatId");
    }

    // ─────────────────────────────────────────────
    // PUBLIC — post a message to current live chat
    // ─────────────────────────────────────────────
    public Map<String, Object> postLiveChatMessage(String email, String message) {

        Streamer streamer = streamerRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Streamer not found: " + email));

        String accessToken = getValidAccessToken(streamer);
        String liveChatId  = getLiveChatId(accessToken);

        String url = "https://www.googleapis.com/youtube/v3/liveChat/messages?part=snippet";

        Map<String, Object> requestBody = Map.of(
                "kind", "youtube#liveChatMessage",
                "snippet", Map.of(
                        "liveChatId", liveChatId,
                        "type", "textMessageEvent",
                        "textMessageDetails", Map.of("messageText", message)
                )
        );

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);
        headers.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<Map> response = restTemplate.exchange(
                url, HttpMethod.POST,
                new HttpEntity<>(requestBody, headers),
                Map.class
        );

        return response.getBody();
    }
}