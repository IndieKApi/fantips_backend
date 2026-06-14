package com.funtip.model;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
public class DonorTickerData {

    private List<DonorEntry> donors;

    public static DonorTickerData of(List<DonorEntry> donors) {
        DonorTickerData t = new DonorTickerData();
        t.donors          = donors;
        return t;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DonorEntry {
        private String name;
        private double amount;
    }
}