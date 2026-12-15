package de.status.service.query;

import de.status.service.config.StatusProperties.ServerConfig;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

@Component
public class QueryDispatcher {

    private final List<ServerQuerier> queriers;

    public QueryDispatcher(List<ServerQuerier> queriers) {
        this.queriers = queriers;
    }

    public QueryResult query(ServerConfig server, Duration timeout) {
        return queriers.stream()
                .filter(querier -> querier.supports(server.game()))
                .findFirst()
                .map(querier -> timedQuery(querier, server, timeout))
                .orElseGet(() -> QueryResult.offline("No querier for game type " + server.game()));
    }

    private QueryResult timedQuery(ServerQuerier querier, ServerConfig server, Duration timeout) {
        long start = System.nanoTime();
        try {
            QueryResult result = querier.query(server, timeout);
            return result.online() ? result.withLatency((System.nanoTime() - start) / 1_000_000) : result;
        } catch (Exception e) {
            String message = e.getMessage();
            return QueryResult.offline(message == null ? e.getClass().getSimpleName() : message);
        }
    }
}
