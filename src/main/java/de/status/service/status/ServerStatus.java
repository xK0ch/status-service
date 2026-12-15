package de.status.service.status;

import java.time.Instant;

public record ServerStatus(
        String id,
        String name,
        GameType game,
        boolean online,
        boolean expectedOnline,
        Integer players,
        Integer maxPlayers,
        String version,
        String map,
        String motd,
        Long latencyMs,
        String error,
        Instant lastChecked) {
}
