package com.funtip.config;

import org.springframework.context.ApplicationEvent;

public class WebSocketConnectedEvent extends ApplicationEvent {

    private final String streamKey;
    private final String overlayType;

    public WebSocketConnectedEvent(Object source, String streamKey, String overlayType) {
        super(source);
        this.streamKey   = streamKey;
        this.overlayType = overlayType;
    }

    public String getStreamKey()   { return streamKey;   }
    public String getOverlayType() { return overlayType; }
}