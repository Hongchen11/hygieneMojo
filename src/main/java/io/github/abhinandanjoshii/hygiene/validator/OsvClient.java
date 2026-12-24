package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.report.Json;
import io.github.abhinandanjoshii.hygiene.report.JsonReader;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

final class OsvClient {

    // limits set by the osv api
    private static final int MAX_BATCH = 1000;
    private static final int MAX_PAGES = 20;

    private final String baseUrl;
    private final Duration timeout;
    private final HttpClient client;

    OsvClient(String baseUrl, int timeoutSeconds) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.timeout = Duration.ofSeconds(timeoutSeconds);
        this.client = HttpClient.newBuilder().connectTimeout(timeout).build();
    }

    // malware reports carry no rating, a package that is malicious as a whole needs none
    static final String MALICIOUS = "MALICIOUS";

    record Package(String name, String version) {}

    record Vuln(String id, String cve, String summary, String severity) {}

    private record Query(Package pkg, String pageToken) {}

    Map<Package, List<Vuln>> query(List<Package> packages) throws IOException, InterruptedException {
        Map<Package, Set<String>> ids = queryIds(packages);

        // the batch endpoint returns bare ids, summary and severity need a lookup per vulnerability
        Map<String, Vuln> details = new LinkedHashMap<>();
        for (Set<String> perPackage : ids.values()) {
            for (String id : perPackage) {
                if (!details.containsKey(id)) details.put(id, fetch(id));
            }
        }

        Map<Package, List<Vuln>> result = new LinkedHashMap<>();
        ids.forEach((pkg, vulnIds) -> result.put(pkg, vulnIds.stream().map(details::get).toList()));
        return result;
    }

    private Map<Package, Set<String>> queryIds(List<Package> packages) throws IOException, InterruptedException {
        Map<Package, Set<String>> ids = new LinkedHashMap<>();
        for (int from = 0; from < packages.size(); from += MAX_BATCH) {
            List<Query> pending = packages.subList(from, Math.min(from + MAX_BATCH, packages.size())).stream()
                    .map(p -> new Query(p, null))
                    .toList();
            for (int page = 0; !pending.isEmpty() && page < MAX_PAGES; page++) {
                pending = queryPage(pending, ids);
            }
        }
        return ids;
    }

    // returns the queries that have another page of results
    private List<Query> queryPage(List<Query> queries, Map<Package, Set<String>> ids)
            throws IOException, InterruptedException {
        String body = post("/v1/querybatch", batchJson(queries));
        List<Query> next = new ArrayList<>();
        try {
            // results are positional, one per query
            List<?> results = list(JsonReader.parseObject(body).get("results"));
            if (results.size() != queries.size()) {
                throw new IOException("expected " + queries.size() + " results, got " + results.size());
            }
            for (int i = 0; i < results.size(); i++) {
                Package pkg = queries.get(i).pkg();
                Map<?, ?> result = map(results.get(i));
                for (Object vuln : list(result.get("vulns"))) {
                    if (map(vuln).get("id") instanceof String id) {
                        ids.computeIfAbsent(pkg, p -> new LinkedHashSet<>()).add(id);
                    }
                }
                if (result.get("next_page_token") instanceof String token && !token.isBlank()) {
                    next.add(new Query(pkg, token));
                }
            }
        } catch (IllegalStateException e) {
            throw new IOException("unexpected response: " + e.getMessage(), e);
        }
        return next;
    }

    private static String batchJson(List<Query> queries) {
        return queries.stream()
                .map(q -> "{\"package\":{\"name\":" + Json.quote(q.pkg().name())
                        + ",\"ecosystem\":\"Maven\"},\"version\":" + Json.quote(q.pkg().version())
                        + (q.pageToken() == null ? "" : ",\"page_token\":" + Json.quote(q.pageToken())) + "}")
                .collect(Collectors.joining(",", "{\"queries\":[", "]}"));
    }

    private Vuln fetch(String id) throws InterruptedException {
        try {
            Map<String, Object> vuln = JsonReader.parseObject(
                    get("/v1/vulns/" + URLEncoder.encode(id, StandardCharsets.UTF_8)));
            String cve = list(vuln.get("aliases")).stream()
                    .filter(a -> a instanceof String s && s.startsWith("CVE-"))
                    .map(String.class::cast)
                    .findFirst().orElse(null);
            String summary = vuln.get("summary") instanceof String s ? s : "";
            String severity = map(vuln.get("database_specific")).get("severity") instanceof String s
                    ? s.toUpperCase(Locale.ROOT) : cvssRating(vuln.get("severity"), id);
            return new Vuln(id, cve, summary, severity);
        } catch (IOException | IllegalStateException e) {
            // the vulnerability is confirmed either way, don't lose it over missing details
            return new Vuln(id, null, "", unrated(id));
        }
    }

    // some databases give no word, only a cvss vector, so the rating comes from its score
    private static String cvssRating(Object severities, String id) {
        // a malicious package is an error whatever its vector says
        if (id.startsWith("MAL-")) return MALICIOUS;
        for (Object entry : list(severities)) {
            Map<?, ?> severity = map(entry);
            if ("CVSS_V3".equals(severity.get("type")) && severity.get("score") instanceof String vector) {
                String rating = CvssV3.rating(vector);
                if (rating != null) return rating;
            }
        }
        return unrated(id);
    }

    private static String unrated(String id) {
        return id.startsWith("MAL-") ? MALICIOUS : "UNKNOWN";
    }

    private String post(String path, String body) throws IOException, InterruptedException {
        return send(request(path)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)));
    }

    private String get(String path) throws IOException, InterruptedException {
        return send(request(path).GET());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(timeout);
    }

    private String send(HttpRequest.Builder request) throws IOException, InterruptedException {
        HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode());
        return response.body();
    }

    private static List<?> list(Object value) {
        return value instanceof List<?> l ? l : List.of();
    }

    private static Map<?, ?> map(Object value) {
        return value instanceof Map<?, ?> m ? m : Map.of();
    }
}
