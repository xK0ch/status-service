package de.status.service.query;

public record QueryResult(
        boolean online,
        Integer players,
        Integer maxPlayers,
        String version,
        String map,
        String motd,
        Long latencyMs,
        String error) {

    public static QueryResult online(Integer players, Integer maxPlayers, String version, String map, String motd) {
        return new QueryResult(true, players, maxPlayers, version, map, motd, null, null);
    }

    public static QueryResult offline(String error) {
        return new QueryResult(false, null, null, null, null, null, null, error);
    }

    QueryResult withLatency(long latencyMs) {
        return new QueryResult(online, players, maxPlayers, version, map, motd, latencyMs, error);
    }
}
