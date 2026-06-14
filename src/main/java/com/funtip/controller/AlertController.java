package com.funtip.controller;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.funtip.obs.templates.DonationAlertTemplate;
import com.funtip.obs.templates.DonorTickerTemplate;
import com.funtip.obs.templates.GoalWidgetTemplate;
import com.funtip.obs.templates.Top3WidgetTemplate;
import com.funtip.obs.templates.TopDonorWidgetTemplate;
import com.funtip.repository.StreamerRepository;
import com.funtip.service.AlertService;

@RestController
@RequestMapping("/obs")
@CrossOrigin(origins = "*")
public class AlertController {

    private final AlertService       alertService;
    private final StreamerRepository streamerRepo;
    
    @Value("app.backend.url")
    private String baseUrl;

    public AlertController(AlertService alertService,
                           StreamerRepository streamerRepo) {
        this.alertService = alertService;
        this.streamerRepo = streamerRepo;
    }

    // ── OBS overlay pages ─────────────────────────────────
    // Each returns a self contained HTML page
    // No auth — OBS browser source calls these directly

    @GetMapping(value = "/overlay/{streamKey}/donation", produces = "text/html")
    public String donationOverlay(@PathVariable String streamKey) {
    	 return DonationAlertTemplate.build(streamKey);
    }

    @GetMapping(value = "/overlay/{streamKey}/goal", produces = "text/html")
    public String goalOverlay(@PathVariable String streamKey) {
        return GoalWidgetTemplate.build(streamKey);
    }

    @GetMapping(value = "/overlay/{streamKey}/top-donor", produces = "text/html")
    public String topDonorOverlay(@PathVariable String streamKey) {
        return TopDonorWidgetTemplate.build(streamKey);
    }

    @GetMapping(value = "/overlay/{streamKey}/top3", produces = "text/html")
    public String top3Overlay(@PathVariable String streamKey) {
        return Top3WidgetTemplate.build(streamKey);
    }

    @GetMapping(value = "/overlay/{streamKey}/ticker", produces = "text/html")
    public String tickerOverlay(@PathVariable String streamKey) {
        return DonorTickerTemplate.build(streamKey);
    }

    // ── Test endpoints ────────────────────────────────────
    // Called from dashboard test buttons
    // Needs JWT auth — only streamer can test their own alerts

    @PostMapping("/test/{overlayType}")
    public ResponseEntity<?> testAlert(
            @AuthenticationPrincipal String email,
            @PathVariable String overlayType) {

        alertService.sendTestAlert(email, overlayType);
        return ResponseEntity.ok(Map.of(
                "status",      "test sent",
                "overlayType", overlayType
        ));
    }

    // ── Goal setter ───────────────────────────────────────
    // Called from dashboard when streamer sets goal amount

    @PostMapping("/goal")
    public ResponseEntity<?> setGoal(
            @AuthenticationPrincipal String email,
            @RequestBody Map<String, Double> body) {

        alertService.setGoal(email, body.get("goal"));
        return ResponseEntity.ok(Map.of(
                "status", "goal updated",
                "goal",   body.get("goal")
        ));
    }

    // ── Reset stream ──────────────────────────────────────
    // Called from dashboard before starting new stream

    @PostMapping("/reset")
    public ResponseEntity<?> resetStream(
            @AuthenticationPrincipal String email) {

        alertService.resetStream(email);
        return ResponseEntity.ok(Map.of("status", "stream reset"));
    }

    // ── Get streamer OBS URLs ─────────────────────────────
    // Called from dashboard to show URLs to copy into OBS

    @GetMapping("/urls")
    public ResponseEntity<?> getObsUrls(
            @AuthenticationPrincipal String email) {

        return streamerRepo.findByEmail(email)
                .map(streamer -> {
                    String base = baseUrl + "/obs/overlay/"
                                  + streamer.getStreamKey();
                    return ResponseEntity.ok(Map.of(
                            "donation", base + "/donation",
                            "goal",     base + "/goal",
                            "topDonor", base + "/top-donor",
                            "top3",     base + "/top3",
                            "ticker",   base + "/ticker"
                    ));
                })
                .orElse(ResponseEntity.notFound().build());
    }
}