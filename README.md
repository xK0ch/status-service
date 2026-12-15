# status-service

Backend for [status.fynn-koch.de](https://status.fynn-koch.de). It polls the homelab game servers and serves their live status as a JSON API and a Server-Sent Events stream. The frontend is [status-ui](../status-ui).

## Requirements

| Tool | Version |
| ---- | ------- |
| JDK  | 25      |

## Structure

```
src/main/java/de/status/service/
├── config/   Configuration properties, CORS and OpenAPI
├── query/    One querier per protocol and the dispatcher that picks one
└── status/   Poll loop, snapshot cache, REST controller and SSE stream
src/main/resources/
└── application.yml   Monitored servers and their defaults
```

## Configuration

All settings live under `status.*` in [`application.yml`](src/main/resources/application.yml). Environment variables override them.

| Variable                        | Default   | Meaning                                         |
| ------------------------------- | --------- | ----------------------------------------------- |
| `STATUS_REFRESH_INTERVAL`       | `30s`     | Time between two poll cycles                    |
| `STATUS_TIMEOUT`                | `5s`      | Socket timeout per query                        |
| `STATUS_CORS_ALLOWED_ORIGINS`   | empty     | Comma-separated origins, only for local dev     |
| `STATUS_<GAME>_HOST`            | per game  | Host of a server                                |
| `STATUS_<GAME>_PORT`            | per game  | Query port of a server                          |
| `STATUS_<GAME>_EXPECTED_ONLINE` | per game  | Whether the server is meant to be running       |
| `STATUS_TEAMSPEAK_QUERY_APIKEY` | empty     | TeamSpeak WebQuery api key                      |

### Servers

Each entry under `status.servers` has an `id`, `name`, `game`, `host` and `port`. The `game` value selects the protocol: `minecraft` (Server List Ping), `steam_a2s` (A2S_INFO over UDP) or `teamspeak_webquery` (HTTP WebQuery).

If `expected-online` is `true` and the server is offline, the UI shows it as down in red and the favicon turns red. If it is `false`, the UI shows a calm "not running" note. To bring a server back into service, set for example `STATUS_PROJECTZOMBOID_EXPECTED_ONLINE=true`.

### TeamSpeak WebQuery api key

TeamSpeak 6 needs an `x-api-key` for every WebQuery request. The `teamspeak-server` project enables the WebQuery (port 10080) and the SSH query (port 10022) on `status-net` only. Create the api key once:

1. Open the SSH query from a throwaway container and log in with the `serveradmin` password:
   ```bash
   docker run --rm -it --network status-net alpine sh -c "apk add -q openssh-client && ssh -p 10022 -o StrictHostKeyChecking=no serveradmin@teamspeak-server"
   ```
2. Run `use 1`, then `apikeyadd scope=manage lifetime=0`, then `quit`.
3. Store the returned `apikey` as the Jenkins credential `TEAMSPEAK_WEBQUERY_APIKEY`.
4. Check the key:
   ```bash
   docker run --rm --network status-net curlimages/curl -s -H 'x-api-key: THE_APIKEY' 'http://teamspeak-server:10080/1/serverinfo'
   ```

## Run locally

| Command                                                                 | Effect                                              |
| ----------------------------------------------------------------------- | --------------------------------------------------- |
| `STATUS_CORS_ALLOWED_ORIGINS=http://localhost:5173 ./gradlew bootRun`   | Start the API at http://localhost:8080 for status-ui |
| `./gradlew test`                                                        | Run the tests                                       |
| `./gradlew bootJar`                                                     | Build the jar in `build/libs/`                      |

Swagger UI is at http://localhost:8080/swagger-docs. Locally the game servers are not reachable, so they all show as offline. To query a local server, set its `STATUS_<GAME>_HOST=localhost`.

## Deployment

The service runs as a Docker container without a published port. Its compose file creates the Docker network `status-net`, which status-ui and teamspeak-server join. status-ui proxies `/api/` and Swagger to the service.

1. Add the Jenkins credential `TEAMSPEAK_WEBQUERY_APIKEY` (see above).
2. Run the Jenkins pipeline. It builds the image and starts the container with `docker compose -f docker-compose-status-service.yml up --build -d`.

## Decisions

**Cached snapshot.** The service polls all servers in parallel on a fixed delay and serves the cached result. The game servers get the same load, no matter how many people watch the page.

**Two ways to reach the servers.** Minecraft, Palworld, Enshrouded and Project Zomboid publish their ports on the Docker host, so the service reaches them through `host.docker.internal`. The TeamSpeak WebQuery is an admin interface, so it stays on `status-net` and is not published.

**Relative Swagger server URL.** Behind the reverse proxy, springdoc would infer an `http://` server URL. The relative URL `/` makes "Try it out" call the origin of the page.

**TeamSpeak player count.** The count is `virtualserver_clientsonline` minus `virtualserver_queryclientsonline`. Query connections, including this service, do not count as voice users.
