package com.funtip.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.funtip.service.YouTubeService;

@RestController
@RequestMapping("/youtube")
public class YouTubeController {

    private final YouTubeService youTubeService;

    public YouTubeController(YouTubeService youTubeService) {
        this.youTubeService = youTubeService;
    }

    // POST http://localhost:7070/youtube/chat/send
    // Headers: Authorization: Bearer <jwt>
    // Body: { "message": "Hello!" }
    @PostMapping("/chat/send")
    public ResponseEntity<?> sendChatMessage(
            @AuthenticationPrincipal String email,
            @RequestBody Map<String, String> body) {

        return ResponseEntity.ok(
                youTubeService.postLiveChatMessage(email, body.get("message"))
        );
    }
}
