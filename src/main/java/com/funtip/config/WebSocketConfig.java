package com.funtip.config;

import com.funtip.obs.AlertWebSocketHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

	private final AlertWebSocketHandler handler;

	public WebSocketConfig(AlertWebSocketHandler handler) {
		this.handler = handler;
	}

//	@Override
//	public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
//		registry.addHandler(handler, "/ws/alerts/*/donation", "/ws/alerts/*/goal", "/ws/alerts/*/top-donor", "/ws/info/*/dashboard",
//				"/ws/alerts/*/top3", "/ws/alerts/*/ticker").setAllowedOrigins("*");
//	}
	
	@Override
	public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
	    registry.addHandler(handler,
	            "/ws/alerts/{streamKey}/donation",
	            "/ws/alerts/{streamKey}/goal",
	            "/ws/alerts/{streamKey}/top-donor",
	            "/ws/alerts/{streamKey}/top3",
	            "/ws/alerts/{streamKey}/ticker",
	            "/ws/info/{streamKey}/dashboard")
	        .setAllowedOrigins("*");
	}
}