package com.funtip.DTOs;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class VendorStatusDto {

    private String  fantipStatus;       // INCOMPLETE | PENDING | ACTIVE
    private String  razorpayStatus;     // LINKED | NOT_LINKED | REVOKED
    private String  razorpayAccountId;  // acc_XXXXX (empty string if not linked)
    private boolean razorpayConnected;  // convenience boolean for frontend
}
