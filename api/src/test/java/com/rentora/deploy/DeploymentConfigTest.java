package com.rentora.deploy;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * M13: the deployment files and the configuration reference can't drift from what the API actually reads. A
 * misspelt variable in render.yaml would be silently ignored in production (and the API would quietly fall back
 * to its default), so this fails the build instead.
 */
class DeploymentConfigTest {

    private static final Path ROOT = Path.of("..");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([A-Z][A-Z0-9_]*)");
    private static final Pattern RENDER_KEY = Pattern.compile("^\\s+- key: ([A-Z][A-Z0-9_]*)\\s*$", Pattern.MULTILINE);
    private static final Pattern COMPOSE_KEY = Pattern.compile("^      ([A-Z][A-Z0-9_]*): ", Pattern.MULTILINE);

    /** Read by Spring or the JVM directly, not through a placeholder (relaxed binding of spring.* properties). */
    private static final Set<String> FRAMEWORK = Set.of("SPRING_PROFILES_ACTIVE", "JAVA_TOOL_OPTIONS", "SPRING_MAIL_USERNAME",
            "SPRING_MAIL_PASSWORD");

    /** What a production deployment must set or generate: without them it fails to start or can't work. */
    private static final Set<String> REQUIRED_IN_PRODUCTION = Set.of("SPRING_PROFILES_ACTIVE", "RENTORA_ENV", "RENTORA_JWT_SECRET",
            "RENTORA_OTP_PEPPER", "RENTORA_STORAGE_SIGNING_KEY", "DATABASE_URL", "DATABASE_USERNAME", "DATABASE_PASSWORD", "REDIS_URL",
            "MAIL_HOST", "MAIL_PORT", "SPRING_MAIL_USERNAME", "SPRING_MAIL_PASSWORD", "MAIL_SMTP_AUTH", "MAIL_STARTTLS",
            "RENTORA_MAIL_FROM", "RENTORA_WEB_URL", "RENTORA_CORS_ORIGINS", "RENTORA_STORAGE_TYPE", "RENTORA_S3_ENDPOINT",
            "RENTORA_S3_BUCKET", "RENTORA_S3_ACCESS_KEY", "RENTORA_S3_SECRET_KEY", "RENTORA_PAYMENTS_GATEWAY", "RENTORA_DEMO_ENABLED");

    @Test
    void everyVariableInRenderYamlIsOneTheApiReads() throws IOException {
        assertThat(keys(RENDER_KEY, read("render.yaml"))).isSubsetOf(known());
    }

    @Test
    void renderYamlSetsEverythingProductionNeeds() throws IOException {
        assertThat(keys(RENDER_KEY, read("render.yaml"))).containsAll(REQUIRED_IN_PRODUCTION);
    }

    @Test
    void renderYamlGeneratesSecretsAndNeverContainsThem() throws IOException {
        String render = read("render.yaml");
        for (String secret : Set.of("RENTORA_JWT_SECRET", "RENTORA_OTP_PEPPER", "RENTORA_STORAGE_SIGNING_KEY", "RENTORA_METRICS_TOKEN")) {
            assertThat(render).containsPattern("key: " + secret + "\\s+generateValue: true");
        }
        for (String credential : Set.of("DATABASE_PASSWORD", "SPRING_MAIL_PASSWORD", "RENTORA_S3_SECRET_KEY", "RAZORPAY_KEY_SECRET",
                "RAZORPAY_WEBHOOK_SECRET", "RENTORA_AI_API_KEY", "REDIS_URL", "DATABASE_URL")) {
            assertThat(render).as(credential).containsPattern("key: " + credential + "\\s+sync: false");
        }
    }

    @Test
    void dockerComposeOnlySetsVariablesTheApiReads() throws IOException {
        String compose = read("docker-compose.yml");
        String api = compose.substring(compose.indexOf("\n  api:"), compose.indexOf("\n  web:"));
        assertThat(keys(COMPOSE_KEY, api)).isNotEmpty().isSubsetOf(known());
    }

    @Test
    void theConfigurationReferenceDocumentsEveryVariable() throws IOException {
        String reference = read("docs/configuration.md");
        Set<String> missing = new TreeSet<>();
        for (String name : known()) {
            if (!reference.contains("`" + name + "`")) {
                missing.add(name);
            }
        }
        assertThat(missing).as("variables missing from docs/configuration.md").isEmpty();
    }

    private static Set<String> known() throws IOException {
        Set<String> names = new TreeSet<>(FRAMEWORK);
        for (String file : Set.of("application.yml", "application-prod.yml")) {
            names.addAll(keys(PLACEHOLDER, Files.readString(Path.of("src/main/resources", file))));
        }
        return names;
    }

    private static Set<String> keys(Pattern pattern, String text) {
        Set<String> found = new TreeSet<>();
        Matcher m = pattern.matcher(text);
        while (m.find()) {
            found.add(m.group(1));
        }
        return found;
    }

    private static String read(String file) throws IOException {
        return Files.readString(ROOT.resolve(file));
    }
}
