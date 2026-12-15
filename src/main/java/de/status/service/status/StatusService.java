package de.status.service.status;

import de.status.service.config.StatusProperties;
import de.status.service.config.StatusProperties.ServerConfig;
import de.status.service.query.QueryDispatcher;
import de.status.service.query.QueryResult;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
public class StatusService {

    private static final Logger log = LoggerFactory.getLogger(StatusService.class);
    private static final long NO_TIMEOUT = 0L;

    private final StatusProperties properties;
    private final QueryDispatcher dispatcher;

    private final ExecutorService virtualThreadPerQuery = Executors.newVirtualThreadPerTaskExecutor();
    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    private volatile List<ServerStatus> snapshot = List.of();

    public StatusService(StatusProperties properties, QueryDispatcher dispatcher) {
        this.properties = properties;
        this.dispatcher = dispatcher;
    }

    @Scheduled(fixedDelayString = "${status.refresh-interval}")
    public void refresh() {
        List<CompletableFuture<ServerStatus>> futures = properties.servers().stream()
                .map(server -> CompletableFuture.supplyAsync(() -> queryOne(server), virtualThreadPerQuery))
                .toList();

        snapshot = futures.stream().map(CompletableFuture::join).toList();
        for (SseEmitter emitter : emitters) {
            trySend(emitter, snapshot);
        }
    }

    private ServerStatus queryOne(ServerConfig server) {
        QueryResult result = dispatcher.query(server, properties.queryTimeout());
        Integer maxPlayers = result.maxPlayers() != null ? result.maxPlayers() : server.fallbackMaxPlayers();
        return new ServerStatus(
                server.id(),
                server.name(),
                server.game(),
                result.online(),
                server.expectedOnline(),
                result.players(),
                maxPlayers,
                result.version(),
                result.map(),
                result.motd(),
                result.latencyMs(),
                result.error(),
                Instant.now());
    }

    public List<ServerStatus> current() {
        return snapshot;
    }

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(NO_TIMEOUT);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(error -> emitters.remove(emitter));
        if (!snapshot.isEmpty()) {
            trySend(emitter, snapshot);
        }
        return emitter;
    }

    private void trySend(SseEmitter emitter, List<ServerStatus> results) {
        try {
            emitter.send(SseEmitter.event().name("status").data(results));
        } catch (IOException | IllegalStateException e) {
            emitters.remove(emitter);
        }
    }

    @PreDestroy
    void shutdown() {
        virtualThreadPerQuery.shutdownNow();
        log.info("Status query executor shut down");
    }
}
