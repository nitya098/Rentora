package com.rentora.common.openapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class ContractSchemasTest {

    /** Stand-ins shaped like the real view holders. */
    static final class ThingViews {
        record PhotoView(String url, @Nullable String caption) {}

        record ThingSummary(String name) {}
    }

    static final class OtherViews {
        record PhotoView(String path) {}
    }

    record EditRequest(String name, @Nullable String note) {}

    @Test
    void nestedTypesAreNamedAfterTheirModule() {
        assertThat(ContractSchemas.nameFor(ThingViews.PhotoView.class)).isEqualTo("ContractSchemasTestThingPhotoView");
        assertThat(ContractSchemas.nameFor(ThingViews.ThingSummary.class)).endsWith("ThingSummary");
        assertThat(ContractSchemas.nameFor(ContractSchemasTest.class)).isEqualTo("ContractSchemasTest");
        assertThat(ContractSchemas.nameFor(com.rentora.repair.RepairViews.PhotoView.class)).isEqualTo("RepairPhotoView");
        assertThat(ContractSchemas.nameFor(com.rentora.repair.RepairViews.TicketSummary.class)).isEqualTo("RepairTicketSummary");
    }

    @Test
    void findsNestedClassesFromSpringdocsDottedNames() {
        assertThat(ContractSchemas.classFor("com.rentora.repair.RepairViews.PhotoView"))
                .isEqualTo(com.rentora.repair.RepairViews.PhotoView.class);
        assertThat(ContractSchemas.classFor("com.rentora.NoSuchThing")).isNull();
    }

    @Test
    void responsesRequireEveryPropertyAndAllowNullOnlyWhereAnnotated() {
        OpenAPI api = api(fqn(ThingViews.PhotoView.class), photoSchema(), false);
        ContractSchemas.apply(api);
        Schema<?> photo = api.getComponents().getSchemas().get("ContractSchemasTestThingPhotoView");
        assertThat(photo.getRequired()).containsExactlyInAnyOrder("url", "caption");
        assertThat(photo.getProperties().get("url").getTypes()).doesNotContain("null");
        assertThat(photo.getProperties().get("caption").getTypes()).contains("string", "null");
        // References are rewritten to the new name.
        Schema<?> body = api.getPaths().get("/x").getGet().getResponses().get("200").getContent().get("application/json").getSchema();
        assertThat(body.get$ref()).isEqualTo("#/components/schemas/ContractSchemasTestThingPhotoView");
    }

    @Test
    void inRequestBodiesNullableMeansOptional() {
        Schema<?> schema = new ObjectSchema().addProperty("name", new StringSchema()).addProperty("note", new StringSchema());
        OpenAPI api = api(fqn(EditRequest.class), schema, true);
        ContractSchemas.apply(api);
        Schema<?> edit = api.getComponents().getSchemas().get("ContractSchemasTestEditRequest");
        assertThat(edit.getRequired()).containsExactly("name");
        assertThat(edit.getProperties().get("note").getTypes()).contains("null");
    }

    @Test
    void twoTypesThatWouldShareANameFailLoudly() {
        OpenAPI api = api(fqn(ThingViews.PhotoView.class), photoSchema(), false);
        // A different class whose short name collides.
        api.getComponents().addSchemas("com.rentora.common.openapi.Collide.ContractSchemasTestThingPhotoView", new ObjectSchema());
        api.getComponents().addSchemas("ContractSchemasTestThingPhotoView", new ObjectSchema());
        assertThatThrownBy(() -> ContractSchemas.apply(api)).hasMessageContaining("share the schema name");
    }

    private static Schema<?> photoSchema() {
        return new ObjectSchema().addProperty("url", new StringSchema()).addProperty("caption", new StringSchema());
    }

    private static String fqn(Class<?> type) {
        return type.getName().replace('$', '.');
    }

    private static OpenAPI api(String schemaName, Schema<?> schema, boolean asRequest) {
        Content content = new Content().addMediaType("application/json",
                new MediaType().schema(new Schema<>().$ref("#/components/schemas/" + schemaName)));
        Operation operation = new Operation();
        if (asRequest) {
            operation.requestBody(new RequestBody().content(content))
                    .responses(new ApiResponses().addApiResponse("204", new ApiResponse()));
        } else {
            operation.responses(new ApiResponses().addApiResponse("200", new ApiResponse().content(content)));
        }
        return new OpenAPI()
                .components(new Components().addSchemas(schemaName, schema))
                .paths(new Paths().addPathItem("/x", asRequest ? new PathItem().post(operation) : new PathItem().get(operation)));
    }

}
