package com.generalsx.zerohour;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Codec and minimal state tracking for the Flux Realtime JSON protocol.
 *
 * This class deliberately does not open sockets or invent application target
 * names. A transport owner supplies the authenticated WSS connection and
 * passes complete text frames here. Each protocol message is terminated by
 * ASCII RS (0x1e).
 */
final class FluxRealtimeProtocol {
    static final char RECORD_SEPARATOR = 0x1e;
    static final int TYPE_INVOCATION = 1;
    static final int TYPE_COMPLETION = 3;
    static final int TYPE_PING = 6;
    static final int TYPE_CLOSE = 7;
    static final long HEARTBEAT_INTERVAL_MS = 15000L;
    static final long INACTIVITY_TIMEOUT_MS = 30000L;

    private long nextInvocationId = 1L;
    private long lastInboundAtMs;
    private boolean closed;

    FluxRealtimeProtocol(long nowMs) {
        lastInboundAtMs = nowMs;
    }

    synchronized String createInvocation(String target, JSONArray arguments)
            throws IOException {
        ensureOpen();
        if (target == null || target.trim().isEmpty() || arguments == null) {
            throw new IllegalArgumentException("Invocation target and arguments are required");
        }
        try {
            JSONObject envelope = new JSONObject();
            envelope.put("type", TYPE_INVOCATION);
            envelope.put("invocationId", Long.toString(nextInvocationId++));
            envelope.put("target", target);
            envelope.put("arguments", arguments);
            return envelope.toString() + RECORD_SEPARATOR;
        } catch (JSONException e) {
            throw new IOException("Could not encode Realtime invocation", e);
        }
    }

    synchronized String createHeartbeat() throws IOException {
        ensureOpen();
        return "{\"type\":6}" + RECORD_SEPARATOR;
    }

    synchronized boolean isHeartbeatDue(long nowMs, long lastHeartbeatSentAtMs) {
        return !closed && nowMs - lastHeartbeatSentAtMs >= HEARTBEAT_INTERVAL_MS;
    }

    synchronized boolean isInactive(long nowMs) {
        return closed || nowMs - lastInboundAtMs >= INACTIVITY_TIMEOUT_MS;
    }

    synchronized List<Message> acceptTextFrame(String frame, long nowMs) throws IOException {
        ensureOpen();
        if (frame == null || frame.isEmpty()) {
            throw new IOException("Empty Realtime frame");
        }
        if (frame.length() > 256 * 1024) {
            throw new IOException("Realtime frame exceeded the size limit");
        }

        List<Message> messages = new ArrayList<>();
        String[] records = frame.split(String.valueOf(RECORD_SEPARATOR), -1);
        for (String record : records) {
            if (record.isEmpty()) continue;
            final JSONObject json;
            try {
                json = new JSONObject(record);
                int type = json.getInt("type");
                Message message;
                switch (type) {
                    case TYPE_INVOCATION:
                        message = new Message(type, optionalString(json, "invocationId"),
                                requiredString(json, "target"), json.optJSONArray("arguments"),
                                null, null);
                        break;
                    case TYPE_COMPLETION:
                        message = new Message(type, requiredString(json, "invocationId"),
                                null, null, json.opt("result"),
                                json.optJSONObject("error") == null
                                        ? optionalString(json, "error")
                                        : json.optJSONObject("error").toString());
                        break;
                    case TYPE_PING:
                        message = new Message(type, null, null, null, null, null);
                        break;
                    case TYPE_CLOSE:
                        message = new Message(type, null, null, null, null,
                                optionalString(json, "error"));
                        closed = true;
                        break;
                    default:
                        throw new IOException("Unsupported Realtime message type: " + type);
                }
                messages.add(message);
            } catch (JSONException e) {
                throw new IOException("Malformed Realtime protocol record", e);
            }
        }
        if (!messages.isEmpty()) lastInboundAtMs = nowMs;
        return Collections.unmodifiableList(messages);
    }

    synchronized void markClosed() {
        closed = true;
    }

    synchronized boolean isClosed() {
        return closed;
    }

    private void ensureOpen() throws IOException {
        if (closed) throw new IOException("Realtime protocol session is closed");
    }

    private static String requiredString(JSONObject json, String key) throws JSONException {
        String value = json.getString(key);
        if (value == null || value.trim().isEmpty() || "null".equals(value)) {
            throw new JSONException("Missing field: " + key);
        }
        return value;
    }

    private static String optionalString(JSONObject json, String key) throws JSONException {
        if (!json.has(key) || json.isNull(key)) return null;
        return json.getString(key);
    }

    static final class Message {
        final int type;
        final String invocationId;
        final String target;
        final JSONArray arguments;
        final Object result;
        final String error;

        Message(int type, String invocationId, String target, JSONArray arguments,
                Object result, String error) {
            this.type = type;
            this.invocationId = invocationId;
            this.target = target;
            this.arguments = arguments;
            this.result = result;
            this.error = error;
        }
    }
}
