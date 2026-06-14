package com.funtip.DTOs;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class DonationResponse {
    private String donor;
    private double amount;
    private String message;
    private LocalDateTime time;
}