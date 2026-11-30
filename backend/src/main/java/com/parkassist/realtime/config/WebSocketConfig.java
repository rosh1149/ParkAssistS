package com.parkassist.realtime.config;

import com.parkassist.realtime.handler.LiveAvailabilityWebSocketHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final LiveAvailabilityWebSocketHandler handler;

    public WebSocketConfig(LiveAvailabilityWebSocketHandler handler) {
        this.handler = handler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws/live", "/ws/availability")
                .setAllowedOriginPatterns("*");
    }
}
