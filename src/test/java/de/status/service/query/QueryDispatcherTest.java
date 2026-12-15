package de.status.service.query;

import de.status.service.config.StatusProperties.ServerConfig;
import de.status.service.status.GameType;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class QueryDispatcherTest {

    private final Duration timeout = Duration.ofSeconds(1);

    @Test
    void routesToTheQuerierThatSupportsTheGameTypeAndMeasuresLatency() {
        QueryDispatcher dispatcher = new QueryDispatcher(List.of(
                fixed(GameType.MINECRAFT, QueryResult.online(3, 10, "1.21", null, "hi")),
                fixed(GameType.STEAM_A2S, QueryResult.offline("nope"))));

        QueryResult result = dispatcher.query(server(GameType.MINECRAFT), timeout);

        assertThat(result.online()).isTrue();
        assertThat(result.players()).isEqualTo(3);
        assertThat(result.latencyMs()).isNotNull();
    }

    @Test
    void returnsOfflineWhenNoQuerierSupportsTheGameType() {
        QueryDispatcher dispatcher = new QueryDispatcher(List.of());

        QueryResult result = dispatcher.query(server(GameType.MINECRAFT), timeout);

        assertThat(result.online()).isFalse();
        assertThat(result.error()).contains("No querier");
    }

    @Test
    void turnsAnExceptionIntoAnOfflineResult() {
        QueryDispatcher dispatcher = new QueryDispatcher(List.of(new ServerQuerier() {
            @Override
            public boolean supports(GameType game) {
                return true;
            }

            @Override
            public QueryResult query(ServerConfig server, Duration timeout) {
                throw new IllegalStateException("boom");
            }
        }));

        QueryResult result = dispatcher.query(server(GameType.MINECRAFT), timeout);

        assertThat(result.online()).isFalse();
        assertThat(result.error()).isEqualTo("boom");
        assertThat(result.latencyMs()).isNull();
    }

    private ServerQuerier fixed(GameType type, QueryResult result) {
        return new ServerQuerier() {
            @Override
            public boolean supports(GameType game) {
                return game == type;
            }

            @Override
            public QueryResult query(ServerConfig server, Duration timeout) {
                return result;
            }
        };
    }

    private ServerConfig server(GameType type) {
        return new ServerConfig("test", "Test", type, "localhost", 1234, null, true, null, 1);
    }
}
