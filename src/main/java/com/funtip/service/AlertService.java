package com.funtip.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import com.funtip.DTOs.DonationResponse;
import com.funtip.config.WebSocketConnectedEvent;
import com.funtip.model.AlertEvent;
import com.funtip.model.DonorTickerData;
import com.funtip.model.GoalData;
import com.funtip.model.Top3Data;
import com.funtip.model.Top3Data.DonorEntry;
import com.funtip.model.TopDonorData;
import com.funtip.obs.AlertWebSocketHandler;
import com.funtip.repository.StreamerRepository;

import lombok.AllArgsConstructor;

@Service
@AllArgsConstructor
public class AlertService {

    private final AlertWebSocketHandler webSocketHandler;
    private final StreamerRepository    streamerRepo;

    private final Map<String, List<DonorEntry>> donorLeaderboard = new ConcurrentHashMap<>();
    private final Map<String, List<DonorEntry>> allDonors        = new ConcurrentHashMap<>();
    private final Map<String, Double>           streamTotals     = new ConcurrentHashMap<>();
    private final Map<String, Double>           goalAmounts      = new ConcurrentHashMap<>();

    // ── Called when a real donation comes in ─────────────
    public void onDonation(String streamKey, String email, String donorName,
                           double amount, String donorMessage, LocalDateTime time) {

        sendToOverlay(email, "donation", AlertEvent.of(donorName, amount, donorMessage));
        webSocketHandler.sendToDashboard(streamKey,
                new DonationResponse(donorName, amount, donorMessage, time));

        double newTotal = streamTotals.merge(email, amount, Double::sum);
        updateLeaderboard(email, donorName, amount, donorMessage);

        List<DonorEntry> board = donorLeaderboard.get(email);
        if (board != null && !board.isEmpty()) {
            DonorEntry top = board.get(0);
            sendToOverlay(email, "top-donor", TopDonorData.of(top.getName(), top.getAmount()));
        }

        sendToOverlay(email, "top3",   Top3Data.of(getTop3(email)));

        double goal = goalAmounts.getOrDefault(email, 10000.0);
        sendToOverlay(email, "goal",   GoalData.of(goal, newTotal));
        sendToOverlay(email, "ticker", DonorTickerData.of(getAllDonors(email)));

        if (newTotal >= goal && (newTotal - amount) < goal) {
            GoalData goalData = GoalData.of(goal, newTotal);
            goalData.setJustReached(true);
            sendToOverlay(email, "goal", goalData);
        }
    }

    // ── Sync ONLY the overlay type that just connected ───
    // This prevents stale data showing when OBS reconnects after a reset
    @EventListener
    public void syncStateOnConnect(WebSocketConnectedEvent event) {
        String streamKey   = event.getStreamKey();
        String overlayType = event.getOverlayType();

        // Skip — no persistent state to sync for these
        if ("dashboard".equals(overlayType) || "donation".equals(overlayType)
                || "unknown".equals(overlayType)) {
            return;
        }

        streamerRepo.findByStreamKey(streamKey).ifPresent(streamer -> {
            String email = streamer.getEmail();
            double total = streamTotals.getOrDefault(email, 0.0);
            double goal  = goalAmounts.getOrDefault(email, 10000.0);
            List<DonorEntry> board = donorLeaderboard.getOrDefault(email, new ArrayList<>());

            // Only push the widget that actually connected — no cross-contamination
            switch (overlayType) {
                case "top-donor" -> {
                    if (!board.isEmpty()) {
                        DonorEntry top = board.get(0);
                        sendToOverlay(email, "top-donor",
                                TopDonorData.of(top.getName(), top.getAmount()));
                    } else {
                        sendToOverlay(email, "top-donor", TopDonorData.of("", 0));
                    }
                }
                case "top3"   -> sendToOverlay(email, "top3",
                        Top3Data.of(getTop3(email)));
                case "goal"   -> sendToOverlay(email, "goal",
                        GoalData.of(goal, total));
                case "ticker" -> sendToOverlay(email, "ticker",
                        DonorTickerData.of(getAllDonors(email)));
            }
        });
    }

    // ── Test alerts ───────────────────────────────────────
    public void sendTestAlert(String email, String overlayType) {
        switch (overlayType) {
            case "donation" -> sendToOverlay(email, "donation",
                    AlertEvent.of("Test User", 500, "Great stream! 🔥"));
            case "top-donor" -> sendToOverlay(email, "top-donor",
                    TopDonorData.of("Test User", 2000));
            case "top3" -> sendToOverlay(email, "top3",
                    Top3Data.of(List.of(
                        new DonorEntry(1, "Rahul", 2000, "Amazing!"),
                        new DonorEntry(2, "Priya", 1500, "Keep going!"),
                        new DonorEntry(3, "Aman",  1000, "Great content!")
                    )));
            case "goal"   -> sendToOverlay(email, "goal",
                    GoalData.of(10000, 6500));
            case "ticker" -> sendToOverlay(email, "ticker",
                    DonorTickerData.of(List.of(
                        new DonorTickerData.DonorEntry("Rahul", 2000),
                        new DonorTickerData.DonorEntry("Priya", 1500),
                        new DonorTickerData.DonorEntry("Aman",  1000)
                    )));
        }
    }

    // ── Goal setter ───────────────────────────────────────
    public void setGoal(String email, double goal) {
        goalAmounts.put(email, goal);
    }

    // ── Reset: clear maps AND immediately push empty state to OBS ──
    public void resetStream(String email) {
        // 1. Clear all in-memory state
        donorLeaderboard.remove(email);
        allDonors.remove(email);
        streamTotals.remove(email);
        System.out.println("Stream reset for: " + email);

        // 2. Push zeroed state to every OBS widget right now
        //    so nothing lingers on screen
        double goal = goalAmounts.getOrDefault(email, 10000.0);

        sendToOverlay(email, "top-donor", TopDonorData.of("", 0));
        sendToOverlay(email, "top3",      Top3Data.of(new ArrayList<>()));
        sendToOverlay(email, "goal",      GoalData.of(goal, 0));
        sendToOverlay(email, "ticker",    DonorTickerData.of(new ArrayList<>()));
    }

    // ── Private helpers ───────────────────────────────────

    private void sendToOverlay(String email, String overlayType, Object data) {
        streamerRepo.findByEmail(email).ifPresentOrElse(
            streamer -> webSocketHandler.sendToOverlay(
                            streamer.getStreamKey(), overlayType, data),
            () -> System.err.println("Streamer not found: " + email)
        );
    }

    private void updateLeaderboard(String email, String donorName,
                                   double amount, String donorMessage) {
        List<DonorEntry> board =
                donorLeaderboard.computeIfAbsent(email, k -> new ArrayList<>());
        List<DonorEntry> all =
                allDonors.computeIfAbsent(email, k -> new ArrayList<>());
        all.add(new DonorEntry(0, donorName, amount, donorMessage));

        boolean found = false;
        for (int i = 0; i < board.size(); i++) {
            if (board.get(i).getName().equalsIgnoreCase(donorName)) {
                double updated = board.get(i).getAmount() + amount;
                board.set(i, new DonorEntry(0, donorName, updated, donorMessage));
                found = true;
                break;
            }
        }
        if (!found) board.add(new DonorEntry(0, donorName, amount, donorMessage));

        board.sort((a, b) -> Double.compare(b.getAmount(), a.getAmount()));
        for (int i = 0; i < board.size(); i++) {
            board.set(i, new DonorEntry(i + 1,
                    board.get(i).getName(),
                    board.get(i).getAmount(),
                    board.get(i).getDonorMessage()));
        }
    }

    private List<DonorEntry> getTop3(String email) {
        return donorLeaderboard
                .getOrDefault(email, new ArrayList<>())
                .stream().limit(3).toList();
    }

    private List<DonorTickerData.DonorEntry> getAllDonors(String email) {
        return allDonors
                .getOrDefault(email, new ArrayList<>())
                .stream()
                .map(d -> new DonorTickerData.DonorEntry(d.getName(), d.getAmount()))
                .toList();
    }
}