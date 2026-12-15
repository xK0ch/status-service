package de.status.service.query;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import de.status.service.config.StatusProperties.ServerConfig;
import de.status.service.status.GameType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Component
public class MinecraftQuerier implements ServerQuerier {

    private static final int HANDSHAKE_PACKET_ID = 0x00;
    private static final int LET_SERVER_CHOOSE_PROTOCOL_VERSION = -1;
    private static final int NEXT_STATE_STATUS = 1;
    private static final byte[] STATUS_REQUEST = {0x00};
    private static final int STATUS_RESPONSE_PACKET_ID = 0x00;
    private static final String COLOR_CODE = "§.";

    private final ObjectMapper mapper;

    public MinecraftQuerier(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public boolean supports(GameType game) {
        return game == GameType.MINECRAFT;
    }

    @Override
    public QueryResult query(ServerConfig server, Duration timeout) throws IOException {
        int timeoutMs = (int) timeout.toMillis();

        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(server.host(), server.port()), timeoutMs);
            socket.setSoTimeout(timeoutMs);

            DataOutputStream out = new DataOutputStream(socket.getOutputStream());
            DataInputStream in = new DataInputStream(socket.getInputStream());

            writePacket(out, buildHandshake(server));
            writePacket(out, STATUS_REQUEST);

            int packetLength = readVarInt(in);
            int packetId = readVarInt(in);
            if (packetId != STATUS_RESPONSE_PACKET_ID) {
                return QueryResult.offline("Unexpected packet id " + packetId);
            }
            int jsonLength = readVarInt(in);
            SlpResponse response = mapper.readValue(in.readNBytes(jsonLength), SlpResponse.class);
            Integer online = response.players() == null ? null : response.players().online();
            Integer max = response.players() == null ? null : response.players().max();
            String version = response.version() == null ? null : response.version().name();

            return QueryResult.online(online, max, version, null, flattenMotd(response.description()));
        }
    }

    private byte[] buildHandshake(ServerConfig server) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(buffer);
        writeVarInt(data, HANDSHAKE_PACKET_ID);
        writeVarInt(data, LET_SERVER_CHOOSE_PROTOCOL_VERSION);
        byte[] host = server.host().getBytes(StandardCharsets.UTF_8);
        writeVarInt(data, host.length);
        data.write(host);
        data.writeShort(server.port());
        writeVarInt(data, NEXT_STATE_STATUS);
        return buffer.toByteArray();
    }

    private void writePacket(DataOutputStream out, byte[] payload) throws IOException {
        writeVarInt(out, payload.length);
        out.write(payload);
        out.flush();
    }

    private String flattenMotd(Object description) {
        if (description == null) {
            return null;
        }
        StringBuilder text = new StringBuilder();
        appendChatComponentText(description, text);
        String result = stripColorCodesAndExtraWhitespace(text.toString());
        return result.isEmpty() ? null : result;
    }

    @SuppressWarnings("unchecked")
    private void appendChatComponentText(Object node, StringBuilder text) {
        switch (node) {
            case String s -> text.append(s);
            case Map<?, ?> map -> {
                Object self = map.get("text");
                if (self instanceof String s) {
                    text.append(s);
                }
                if (map.get("extra") instanceof List<?> extra) {
                    extra.forEach(child -> appendChatComponentText(child, text));
                }
            }
            default -> {
            }
        }
    }

    private String stripColorCodesAndExtraWhitespace(String value) {
        return value.replaceAll(COLOR_CODE, "").replaceAll("\\s+", " ").trim();
    }

    private static void writeVarInt(DataOutputStream out, int value) throws IOException {
        while ((value & ~0x7F) != 0) {
            out.writeByte((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.writeByte(value);
    }

    private static int readVarInt(InputStream in) throws IOException {
        int result = 0;
        int position = 0;
        int read;
        do {
            read = in.read();
            if (read == -1) {
                throw new IOException("Connection closed while reading VarInt");
            }
            result |= (read & 0x7F) << (7 * position);
            position++;
            if (position > 5) {
                throw new IOException("VarInt is too big");
            }
        } while ((read & 0x80) != 0);
        return result;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SlpResponse(Version version, Players players, Object description) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Version(String name) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Players(Integer online, Integer max) {
    }
}
