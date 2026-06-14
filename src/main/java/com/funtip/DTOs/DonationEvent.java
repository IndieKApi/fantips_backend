package com.funtip.DTOs;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class DonationEvent {
    private String donorName;
    private double amount;
    private String message;
    private String time;
}