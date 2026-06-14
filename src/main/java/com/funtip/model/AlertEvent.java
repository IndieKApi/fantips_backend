package com.funtip.model;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class AlertEvent {

    private String donorName;
    private double amount;
    private String donorMessage;  // message typed by donor
    private long   timestamp = System.currentTimeMillis();

    public static AlertEvent of(String donorName,
                                double amount,
                                String donorMessage) {
        AlertEvent e  = new AlertEvent();
        e.donorName   = donorName;
        e.amount      = amount;
        e.donorMessage = donorMessage;
        return e;
    }
}