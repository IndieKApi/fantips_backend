package com.funtip.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class GoalData {

    private double goalAmount;    // target set by streamer e.g. 10000
    private double currentTotal;  // total collected so far e.g. 6500
    private int    percentage;    // calculated e.g. 65
    private boolean justReached = false; // true when goal is hit this donation


    public static GoalData of(double goalAmount, double currentTotal) {
        GoalData g    = new GoalData();
        g.goalAmount  = goalAmount;
        g.currentTotal = currentTotal;
        g.percentage  = (int) Math.min(100,
                        (currentTotal / goalAmount) * 100);
        return g;
    }
}