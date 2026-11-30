package com.sports.transport;
import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.server.standard.ServletServerContainerFactoryBean;
@Configuration @EnableWebSocket
public class SocketConfig implements WebSocketConfigurer {
    private final GameSocket handler;private final String[] origins;
    public SocketConfig(GameSocket handler,@Value("${app.allowed-origins}")String origins){this.handler=handler;this.origins=origins.split(",");}
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry){registry.addHandler(handler,"/ws/game").setAllowedOrigins(origins);}
    @Bean public ServletServerContainerFactoryBean container(){var bean=new ServletServerContainerFactoryBean();bean.setMaxTextMessageBufferSize(850000);bean.setMaxSessionIdleTimeout(120000L);return bean;}
}
