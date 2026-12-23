package com.rentora.support;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultHandler;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Checks every API response the integration tests receive against the committed OpenAPI description
 * ({@code contract/openapi.json}), so the description can't claim something the API doesn't do (ADR 0016):
 *
 * <ul>
 *   <li>the endpoint and status code are documented;
 *   <li>a JSON body matches the documented schema: every required property is there, {@code null} only where the
 *       schema allows it, no undocumented properties, and the right types and enum values;
 *   <li>a non-JSON body (PDF, image, ZIP) is documented with its media type.
 * </ul>
 *
 * <p>Error responses are checked against the operation's default response (problem details). Set
 * {@code RENTORA_CONTRACT_REPORT} to a file path to collect all violations there instead of failing tests.
 */
public final class ContractCheck implements ResultHandler {

    public static final Path SPEC = Path.of("..", "contract", "openapi.json");

    private static final ObjectMapper JSON = JsonMapper.builder().build();
    private static final Set<String> SKIPPED = Set.of("/api/openapi.json", "/api/docs");

    private final JsonNode spec;
    private final List<Route> routes = new ArrayList<>();
    private final List<String> violations = new CopyOnWriteArrayList<>();
    private final Path report = System.getenv("RENTORA_CONTRACT_REPORT") == null
            ? null : Path.of(System.getenv("RENTORA_CONTRACT_REPORT"));

    private record Route(String method, String template, Pattern pattern, JsonNode operation) {}

    public ContractCheck() {
        try {
            spec = JSON.readTree(Files.readString(SPEC));
        } catch (IOException e) {
            throw new IllegalStateException("Missing " + SPEC.toAbsolutePath().normalize()
                    + ". Generate it: mvn verify -Dit.test=OpenApiContractIT -Drentora.openapi.update=true", e);
        }
        for (Map.Entry<String, JsonNode> path : spec.get("paths").properties()) {
            String regex = Pattern.quote(path.getKey()).replaceAll("\\{[^}]+}", "\\\\E[^/]+\\\\Q");
            Pattern pattern = Pattern.compile(regex);
            for (Map.Entry<String, JsonNode> op : path.getValue().properties()) {
                routes.add(new Route(op.getKey().toUpperCase(), path.getKey(), pattern, op.getValue()));
            }
        }
    }

    /** Violations seen since the last call, cleared. */
    public List<String> drain() {
        List<String> seen = new ArrayList<>(violations);
        violations.clear();
        if (report != null && !seen.isEmpty()) {
            try {
                Files.writeString(report, String.join("\n", seen) + "\n", StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            return List.of();
        }
        return seen;
    }

    @Override
    public void handle(MvcResult result) throws Exception {
        String uri = result.getRequest().getRequestURI();
        if (!uri.startsWith("/api/") || SKIPPED.stream().anyMatch(uri::startsWith) || uri.startsWith("/api/swagger-ui")) {
            return;
        }
        String method = result.getRequest().getMethod();
        int status = result.getResponse().getStatus();
        Route route = routes.stream()
                .filter(r -> r.method().equals(method) && r.pattern().matcher(uri).matches())
                .min((a, b) -> Long.compare(a.template().chars().filter(c -> c == '{').count(),
                        b.template().chars().filter(c -> c == '{').count()))
                .orElse(null);
        if (route == null) {
            if (status != 404 && status != 405 && status != 401) {
                violations.add("%s %s -> %d: endpoint not in the OpenAPI description".formatted(method, uri, status));
            }
            return;
        }
        String where = "%s %s -> %d".formatted(method, route.template(), status);
        JsonNode responses = route.operation().path("responses");
        JsonNode response = responses.get(String.valueOf(status));
        if (response == null && status >= 400) {
            response = responses.get("default");
        }
        if (response == null) {
            if (status < 400) {
                violations.add(where + ": status not documented (documents " + names(responses) + ")");
            }
            return;
        }
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        String contentType = result.getResponse().getContentType();
        JsonNode content = response.get("content");
        if (body.isEmpty() && result.getResponse().getContentAsByteArray().length == 0) {
            return;
        }
        if (content == null) {
            violations.add(where + ": sends a body (" + contentType + ") but documents none");
            return;
        }
        boolean json = contentType != null && (contentType.contains("json"));
        if (!json) {
            String base = contentType == null ? "" : contentType.split(";")[0].trim();
            if (!content.has(base) && !content.has("*/*")) {
                violations.add(where + ": sends " + base + " but documents " + names(content));
            }
            return;
        }
        JsonNode media = content.has("application/json") ? content.get("application/json")
                : content.has("application/problem+json") ? content.get("application/problem+json")
                : content.has("*/*") ? content.get("*/*") : null;
        if (media == null) {
            violations.add(where + ": sends JSON but documents " + names(content));
            return;
        }
        JsonNode schema = media.get("schema");
        if (schema == null) {
            return;
        }
        List<String> problems = new ArrayList<>();
        validate(schema, JSON.readTree(body), "$", problems, 0);
        problems.forEach(p -> violations.add(where + ": " + p));
    }

    private void validate(JsonNode schema, JsonNode value, String at, List<String> problems, int depth) {
        if (depth > 40) {
            return;
        }
        if (schema.has("$ref")) {
            validate(resolve(schema.get("$ref").asString()), value, at, problems, depth + 1);
            return;
        }
        if (schema.has("anyOf") || schema.has("oneOf")) {
            JsonNode options = schema.has("anyOf") ? schema.get("anyOf") : schema.get("oneOf");
            List<String> best = null;
            for (JsonNode option : options) {
                List<String> attempt = new ArrayList<>();
                validate(option, value, at, attempt, depth + 1);
                if (attempt.isEmpty()) {
                    return;
                }
                if (best == null || attempt.size() < best.size()) {
                    best = attempt;
                }
            }
            if (best != null) {
                problems.addAll(best);
            }
            return;
        }
        Set<String> types = types(schema);
        if (value.isNull()) {
            if (!types.isEmpty() && !types.contains("null")) {
                problems.add(at + " is null but the schema doesn't allow null");
            }
            return;
        }
        if (schema.has("enum")) {
            boolean listed = false;
            for (JsonNode option : schema.get("enum")) {
                listed |= option.equals(value);
            }
            if (!listed) {
                problems.add(at + " = " + value + " is not one of " + schema.get("enum"));
            }
        }
        if (types.isEmpty()) {
            return;
        }
        String actual = value.isObject() ? "object" : value.isArray() ? "array" : value.isString() ? "string"
                : value.isIntegralNumber() ? "integer" : value.isNumber() ? "number" : value.isBoolean() ? "boolean" : "?";
        boolean typeOk = types.contains(actual) || (actual.equals("integer") && types.contains("number"));
        if (!typeOk) {
            problems.add(at + " is " + actual + " but the schema says " + types);
            return;
        }
        if (value.isObject()) {
            JsonNode properties = schema.path("properties");
            for (JsonNode required : schema.path("required")) {
                if (!value.has(required.asString())) {
                    problems.add(at + "." + required.asString() + " is required but missing");
                }
            }
            JsonNode additional = schema.get("additionalProperties");
            for (Iterator<Map.Entry<String, JsonNode>> it = value.properties().iterator(); it.hasNext(); ) {
                Map.Entry<String, JsonNode> field = it.next();
                JsonNode property = properties.get(field.getKey());
                if (property != null) {
                    validate(property, field.getValue(), at + "." + field.getKey(), problems, depth + 1);
                } else if (additional != null && additional.isObject()) {
                    validate(additional, field.getValue(), at + "." + field.getKey(), problems, depth + 1);
                } else if (schema.has("properties") && !(additional != null && additional.asBoolean(false))) {
                    problems.add(at + "." + field.getKey() + " is not documented");
                }
            }
        } else if (value.isArray() && schema.has("items")) {
            int i = 0;
            for (JsonNode item : value) {
                validate(schema.get("items"), item, at + "[" + i++ + "]", problems, depth + 1);
            }
        }
    }

    private static Set<String> types(JsonNode schema) {
        JsonNode type = schema.get("type");
        if (type == null) {
            return Set.of();
        }
        if (type.isArray()) {
            Set<String> all = new HashSet<>();
            type.forEach(t -> all.add(t.asString()));
            return all;
        }
        return Set.of(type.asString());
    }

    private JsonNode resolve(String ref) {
        JsonNode node = spec;
        for (String part : ref.substring(2).split("/")) {
            node = node.path(part);
        }
        return node;
    }

    private static String names(JsonNode object) {
        List<String> names = new ArrayList<>();
        object.propertyNames().forEach(names::add);
        return names.toString();
    }
}
