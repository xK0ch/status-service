package de.status.service.query;

import de.status.service.config.StatusProperties.ServerConfig;
import de.status.service.status.GameType;

import java.time.Duration;

public interface ServerQuerier {

    boolean supports(GameType game);

    QueryResult query(ServerConfig server, Duration timeout) throws Exception;
}
