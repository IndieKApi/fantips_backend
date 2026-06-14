package com.funtip.model;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class TopDonorData {

    private String name;
    private double amount;
    public static TopDonorData of(String name,
                                  double amount) {
        TopDonorData d  = new TopDonorData();
        d.name          = name;
        d.amount        = amount;
        return d;
    }
}