package com.rentora.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rentora.security.EndpointSecurityIT;
import com.rentora.support.ContractCheck;
import com.rentora.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import tools.jackson.core.util.DefaultIndenter;
import tools.jackson.core.util.DefaultPrettyPrinter;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * The committed {@code contract/openapi.json} must be exactly what the code generates (ADR 0016). The web app's
 * types are generated from that file, so a change to the API that isn't committed there fails the build.
 *
 * <p>After changing the API on purpose, regenerate it and commit the result:
 * {@code mvn verify -Dit.test=OpenApiContractIT -Drentora.openapi.update=true}, then
 * {@code npm run api:types} in {@code web}.
 */
class OpenApiContractIT extends IntegrationTest {

    private static final ObjectMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    /**
     * Two-space indent and "\n" line breaks on every OS. Jackson's default printer uses the platform's line
     * separator, so on Windows it wrote CRLF and the file never matched the LF copy Git checks out.
     */
    private static final DefaultPrettyPrinter PRINTER = new DefaultPrettyPrinter()
            .withObjectIndenter(new DefaultIndenter("  ", "\n"));

    @Test
    void theCommittedDescriptionMatchesTheCode() throws Exception {
        String generated = canonical(mvc.perform(get("/api/openapi.json")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
        boolean update = Boolean.getBoolean("rentora.openapi.update") || "true".equals(System.getenv("RENTORA_OPENAPI_UPDATE"));
        if (update) {
            Files.writeString(ContractCheck.SPEC, generated, StandardCharsets.UTF_8);
            return;
        }
        // Compared as LF, whatever line endings the checkout has (core.autocrlf, an editor).
        String committed = Files.exists(ContractCheck.SPEC)
                ? Files.readString(ContractCheck.SPEC, StandardCharsets.UTF_8).replace("\r\n", "\n") : "";
        if (!generated.equals(committed)) {
            fail("""
                    contract/openapi.json is out of date with the API: %s
                    If the API change is intended, regenerate the contract and the web types, then commit both:
                      cd api && mvn verify -Dit.test=OpenApiContractIT -Drentora.openapi.update=true
                      cd web && npm run api:types""".formatted(firstDifference(committed, generated)));
        }
    }

    @Test
    void theReferencePageIsServedWithItsOwnPolicy() throws Exception {
        mvc.perform(get("/api/docs")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/api/swagger-ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", containsString("script-src 'self'")))
                .andExpect(header().string("Content-Security-Policy", containsString("frame-ancestors 'none'")));
        // The rest of the API keeps the strict policy.
        mvc.perform(get("/api/v1/meta"))
                .andExpect(header().string("Content-Security-Policy", startsWith("default-src 'none'")));
    }

    @Test
    void everyOperationIsDocumentedAndProtectedEndpointsRequireAToken() throws Exception {
        @SuppressWarnings("unchecked")
        Map<String, Object> spec = JSON.readValue(mvc.perform(get("/api/openapi.json")).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8), Map.class);
        @SuppressWarnings("unchecked")
        Map<String, Map<String, Map<String, Object>>> paths = (Map<String, Map<String, Map<String, Object>>>) spec.get("paths");
        List<String> open = new ArrayList<>();
        paths.forEach((path, operations) -> operations.forEach((verb, operation) -> {
            assertThat(operation.get("operationId")).as(verb + " " + path).isNotNull();
            assertThat(operation.get("tags")).as(verb + " " + path).isNotNull();
            if (operation.get("security") == null) {
                open.add(verb.toUpperCase() + " " + path);
            }
        }));
        assertThat(open).containsExactlyInAnyOrderElementsOf(EndpointSecurityIT.PUBLIC);
    }

    /** Sorted keys, two-space indent, LF line breaks, trailing newline: the same bytes on every OS and run. */
    static String canonical(String json) {
        Object tree = sort(JSON.readValue(json, Object.class));
        return JSON.writer().with(PRINTER).writeValueAsString(tree) + "\n";
    }

    @SuppressWarnings("unchecked")
    private static Object sort(Object node) {
        if (node instanceof Map<?, ?> map) {
            TreeMap<String, Object> sorted = new TreeMap<>();
            map.forEach((k, v) -> sorted.put((String) k, sort(v)));
            return sorted;
        }
        if (node instanceof List<?> list) {
            return list.stream().map(OpenApiContractIT::sort).toList();
        }
        return node;
    }

    private static String firstDifference(String committed, String generated) {
        String[] a = committed.split("\n", -1);
        String[] b = generated.split("\n", -1);
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            String left = i < a.length ? a[i] : "<end>";
            String right = i < b.length ? b[i] : "<end>";
            if (!left.equals(right)) {
                return "line %d: committed `%s`, generated `%s`".formatted(i + 1, left.strip(), right.strip());
            }
        }
        return "";
    }
}
