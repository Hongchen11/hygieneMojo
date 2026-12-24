package io.github.abhinandanjoshii.hygiene.validator;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;

final class FakeOsv implements AutoCloseable {

    final List<String> batchBodies = new CopyOnWriteArrayList<>();
    final List<String> lookups = new CopyOnWriteArrayList<>();
    final List<String> batchResponses = new ArrayList<>();
    final Map<String, String> vulns = new LinkedHashMap<>();
    int batchStatus = 200;
    // statuses for the next lookups, before the normal answer
    final Queue<Integer> lookupStatuses = new ConcurrentLinkedQueue<>();
    String retryAfter;

    private final HttpServer server;

    FakeOsv() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String path = exchange.getRequestURI().getPath();
            int status = 200;
            String response;
            if (path.equals("/v1/querybatch")) {
                batchBodies.add(body);
                status = batchStatus;
                response = batchResponses.get(Math.min(batchBodies.size(), batchResponses.size()) - 1);
            } else {
                String id = path.substring("/v1/vulns/".length());
                lookups.add(id);
                response = vulns.getOrDefault(id, "{}");
                if (!vulns.containsKey(id)) status = 404;
                Integer next = lookupStatuses.poll();
                if (next != null) status = next;
                if (status != 200 && retryAfter != null) exchange.getResponseHeaders().set("Retry-After", retryAfter);
            }
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    String url() {
        return "http://" + server.getAddress().getHostString() + ":" + server.getAddress().getPort();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
