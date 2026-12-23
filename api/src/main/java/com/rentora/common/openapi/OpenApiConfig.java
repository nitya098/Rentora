package com.rentora.common.openapi;

import com.rentora.common.web.PublicEndpoint;
import io.swagger.v3.core.jackson.ModelResolver;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import java.beans.Introspector;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.springdoc.core.customizers.GlobalOpenApiCustomizer;
import org.springdoc.core.customizers.GlobalOperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.HandlerMethod;

/**
 * The OpenAPI description at {@code /api/openapi.json} and the reference page at {@code /api/docs} (ADR 0016).
 * The description is also committed as {@code contract/openapi.json}; the web app's types are generated from that
 * file, and CI fails if it no longer matches the code.
 */
@Configuration
public class OpenApiConfig {

    static final String BEARER = "bearer";

    static {
        // Enums become named schemas (RepairCategory, PaymentMethod...) that clients can refer to.
        ModelResolver.enumsAsRef = true;
    }

    @Bean
    OpenAPI rentoraOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Rentora API")
                        .version("1")
                        .description("""
                                The API behind Rentora, the shared record of a rental: tenancies, inspections, rent, \
                                repairs, move-out and the deposit settlement.

                                Sign in with an emailed one-time code (`POST /api/v1/auth/otp/request`, then \
                                `/otp/verify`) to get a 15-minute access token, and send it as \
                                `Authorization: Bearer <token>`. Endpoints without a lock need no token. Errors are \
                                RFC 9457 problem details. Amounts are integers in paise (1 rupee = 100 paise).""")
                        .license(new License().name("All rights reserved")))
                // Relative: the same description works on localhost, behind the web app's proxy and in production.
                .servers(List.of(new Server().url("/").description("This server")))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("Access token from /api/v1/auth/otp/verify or /api/v1/auth/refresh")));
    }

    /**
     * Stable operation ids that read well in generated clients: {@code <controller><Method>}, e.g.
     * {@code repairRaise}. Endpoints marked {@link PublicEndpoint} need no token; all others do.
     */
    @Bean
    GlobalOperationCustomizer rentoraOperations() {
        return (Operation operation, HandlerMethod handler) -> {
            String controller = handler.getBeanType().getSimpleName().replaceFirst("Controller$", "");
            String method = handler.getMethod().getName();
            operation.setOperationId(Introspector.decapitalize(controller) + Character.toUpperCase(method.charAt(0))
                    + method.substring(1));
            operation.setTags(List.of(tagFor(handler.getBeanType())));
            boolean open = handler.hasMethodAnnotation(PublicEndpoint.class)
                    || handler.getBeanType().isAnnotationPresent(PublicEndpoint.class);
            if (!open) {
                operation.addSecurityItem(new SecurityRequirement().addList(BEARER));
            }
            return operation;
        };
    }

    @Bean
    GlobalOpenApiCustomizer rentoraSchemas() {
        return openApi -> {
            documentProblems(openApi);
            ContractSchemas.apply(openApi);
            requireUniqueOperationIds(openApi);
            sortTags(openApi);
        };
    }

    static final String PROBLEM = "Problem";

    /**
     * Every error is an RFC 9457 problem (GlobalExceptionHandler): documented once, as each operation's default
     * response, because almost any operation can answer 400, 401, 404, 409 or 429.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void documentProblems(OpenAPI openApi) {
        Schema problem = new ObjectSchema()
                .description("An error, as RFC 9457 problem details")
                .addProperty("type", new StringSchema().description("Problem type URI; `about:blank` for most"))
                .addProperty("title", new StringSchema().description("Short summary, e.g. \"Tenancy in progress\""))
                .addProperty("status", new IntegerSchema().format("int32"))
                .addProperty("detail", new StringSchema().description("What happened and what to do, safe to show to people"))
                .addProperty("instance", new StringSchema().description("The request path"))
                .addProperty("requestId", new StringSchema().description("Quote this when reporting a problem"))
                .addProperty("errors", new ObjectSchema()
                        .additionalProperties(new StringSchema())
                        .description("Invalid fields and why, for validation errors"));
        problem.setRequired(List.of("title", "status"));
        problem.setAdditionalProperties(true);
        openApi.getComponents().addSchemas(PROBLEM, problem);
        ApiResponse error = new ApiResponse()
                .description("Error (problem details)")
                .content(new Content().addMediaType("application/problem+json",
                        new MediaType().schema(new Schema<>().$ref("#/components/schemas/" + PROBLEM))));
        for (PathItem item : openApi.getPaths().values()) {
            for (Operation operation : item.readOperations()) {
                operation.getResponses().addApiResponse("default", error);
            }
        }
    }

    /** The controller's module: {@code com.rentora.tenancy.invite.InviteController} → "invite". */
    static String tagFor(Class<?> controller) {
        String pkg = controller.getPackageName();
        return pkg.substring(pkg.lastIndexOf('.') + 1);
    }

    private static void requireUniqueOperationIds(OpenAPI openApi) {
        Map<String, String> seen = new HashMap<>();
        openApi.getPaths().forEach((path, item) -> item.readOperationsMap().forEach((verb, operation) -> {
            String previous = seen.put(operation.getOperationId(), verb + " " + path);
            if (previous != null) {
                throw new IllegalStateException("Operation id %s is used by %s and %s %s; rename a controller method."
                        .formatted(operation.getOperationId(), previous, verb, path));
            }
        }));
    }

    /** What each module's endpoints are for, shown as section headings on the reference page. */
    static final Map<String, String> TAGS = Map.ofEntries(
            Map.entry("admin", "Administrators: counts, system state, suspending accounts (no access to tenancies)"),
            Map.entry("agreement", "The rental agreement: upload, explanation with cited clauses, questions"),
            Map.entry("auth", "Sign-in with an emailed one-time code; sessions"),
            Map.entry("demo", "The one-click demo: fictional sandboxes that are deleted when they expire"),
            Map.entry("inspection", "Move-in and move-out inspections: items, photos, review, sign-off, reports"),
            Map.entry("invite", "Inviting the other party to a tenancy"),
            Map.entry("meta", "Build information"),
            Map.entry("moveout", "Notice to vacate and the move-out overview"),
            Map.entry("notify", "In-app notifications and email preferences"),
            Map.entry("privacy", "Your data: download it, or delete your account"),
            Map.entry("rent", "Rent: charges, payments, receipts, the ledger, online checkout"),
            Map.entry("repair", "Repair requests and their history"),
            Map.entry("settlement", "The deposit settlement: claims, responses, refund, statement"),
            Map.entry("tenancy", "Tenancies: property, terms, members, rooms, activity"),
            Map.entry("user", "Your profile and consent to the terms"),
            Map.entry("verify", "Checking that a Rentora PDF is genuine (public)"));

    private static void sortTags(OpenAPI openApi) {
        TreeSet<String> names = new TreeSet<>();
        for (PathItem item : openApi.getPaths().values()) {
            item.readOperations().forEach(o -> names.addAll(o.getTags()));
        }
        List<Tag> tags = new ArrayList<>();
        for (String name : names) {
            if (!TAGS.containsKey(name)) {
                throw new IllegalStateException("Describe the API module \"" + name + "\" in OpenApiConfig.TAGS");
            }
            tags.add(new Tag().name(name).description(TAGS.get(name)));
        }
        openApi.setTags(tags);
    }
}
