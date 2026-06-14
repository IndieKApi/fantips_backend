package com.funtip.controller;

import java.time.LocalDateTime;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.funtip.service.AlertService;

@RestController
@RequestMapping("/dev")
public class DevTestController {

    private final AlertService alertService;

    public DevTestController(AlertService alertService) {
        this.alertService = alertService;
    }

    @PostMapping("/test-donation")
    public ResponseEntity<String> testDonation(
            @RequestParam String streamKey,
            @RequestParam String email,
            @RequestParam(defaultValue = "Test User") String donorName,
            @RequestParam(defaultValue = "500") double amount,
            @RequestParam(required = false) String message
    ) {
        alertService.onDonation(
            streamKey, email, donorName, amount, message, LocalDateTime.now()
        );
        return ResponseEntity.ok("Donation fired!");
    }
}
//```
//
//Then just hit it from Postman or browser:
//```
//POST http://localhost:8080/dev/test-donation
//     ?streamKey=ft_a3f8k2p9
//     &email=streamer@gmail.com
//     &donorName=Rahul
//     &amount=500
//     &message=Amazing!