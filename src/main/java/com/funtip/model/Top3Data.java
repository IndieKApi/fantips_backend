package com.funtip.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
public class Top3Data {

    private List<DonorEntry> donors;

    public static Top3Data of(List<DonorEntry> donors) {
        Top3Data t = new Top3Data();
        t.donors   = donors;
        return t;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DonorEntry {
        private int    rank;
        private String name;
        private double amount;
        private String donorMessage;
    }
}