package com.funtip.DTOs;

import com.funtip.entity.Streamer.StreamerStatus;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class StreamerProfileResponse {
    private Long id;
    private String name;
    private String email;
    private String username;
    private String profilePicture;
    private String streamKey;
    private StreamerStatus status;
    private String tipPageUrl;
    private boolean hasOverdueInvoice;
    private String billingStatus;
}