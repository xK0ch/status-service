package de.status.service.query;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import de.status.service.config.StatusProperties.ServerConfig;
import de.status.service.status.GameType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Component
public class TeamSpeakWebQueryQuerier implements ServerQuerier {

    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public TeamSpeakWebQueryQuerier(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public boolean supports(GameType game) {
        return game == GameType.TEAMSPEAK_WEBQUERY;
    }

    @Override
    public QueryResult query(ServerConfig server, Duration timeout) throws Exception {
        if (server.apiKey() == null || server.apiKey().isBlank()) {
            return QueryResult.offline("No WebQuery api key configured");
        }

        String url = "http://" + server.host() + ":" + server.port() + "/" + server.virtualServerId() + "/serverinfo";
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(timeout)
                .header("x-api-key", server.apiKey())
                .GET()
                .build();
        Map<String, Object> info = firstBody(send(request));

        Integer online = asInt(info.get("virtualserver_clientsonline"));
        Integer queryClients = asInt(info.get("virtualserver_queryclientsonline"));
        Integer maxClients = asInt(info.get("virtualserver_maxclients"));

        Integer voiceClients = online == null
                ? null
                : Math.max(0, online - (queryClients == null ? 0 : queryClients));
        String name = info.get("virtualserver_name") instanceof String s && !s.isBlank() ? s : null;
        String version = withoutBuildSuffix(info.get("virtualserver_version"));

        return QueryResult.online(voiceClients, maxClients, version, null, name);
    }

    private String send(HttpRequest request) throws Exception {
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new IllegalStateException("WebQuery HTTP " + response.statusCode());
        }
        return response.body();
    }

    private Map<String, Object> firstBody(String json) throws Exception {
        WebQueryResponse response = mapper.readValue(json, WebQueryResponse.class);
        int code = response.status() == null ? -1 : asInt(response.status().get("code"));
        if (code != 0) {
            Object message = response.status() == null ? null : response.status().get("message");
            throw new IllegalStateException("WebQuery error " + code + ": " + message);
        }
        if (response.body() == null || response.body().isEmpty()) {
            throw new IllegalStateException("WebQuery returned an empty body");
        }
        return response.body().getFirst();
    }

    private String withoutBuildSuffix(Object value) {
        if (!(value instanceof String version) || version.isBlank()) {
            return null;
        }
        int buildSuffixStart = version.indexOf(" [Build");
        return buildSuffixStart > 0 ? version.substring(0, buildSuffixStart) : version;
    }

    private Integer asInt(Object value) {
        return switch (value) {
            case null -> null;
            case Number number -> number.intValue();
            case String string when !string.isBlank() -> Integer.parseInt(string.trim());
            default -> null;
        };
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record WebQueryResponse(List<Map<String, Object>> body, Map<String, Object> status) {
    }
}
