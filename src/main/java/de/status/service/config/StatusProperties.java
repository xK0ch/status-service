package de.status.service.config;

import de.status.service.status.GameType;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.util.List;

@ConfigurationProperties(prefix = "status")
public record StatusProperties(
        @DefaultValue("5s") Duration queryTimeout,
        @DefaultValue List<String> corsAllowedOrigins,
        @DefaultValue List<ServerConfig> servers) {

    public record ServerConfig(
            String id,
            String name,
            GameType game,
            String host,
            int port,
            Integer fallbackMaxPlayers,
            @DefaultValue("true") boolean expectedOnline,
            String apiKey,
            @DefaultValue("1") int virtualServerId) {
    }
}
