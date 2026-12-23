package com.rentora.common.openapi;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * Makes the generated OpenAPI description say exactly what the API sends, so clients generated from it can be
 * trusted (ADR 0016). Springdoc's defaults get two things wrong for this code base:
 *
 * <ul>
 *   <li><b>Names.</b> Schemas are named by simple class name, and several modules have a nested {@code PhotoView}
 *       or {@code ItemView}: one silently replaced the other. Springdoc runs with fully qualified names and they
 *       are rewritten here to {@code <Module><Name>}, e.g. {@code RepairViews.PhotoView} becomes
 *       {@code RepairPhotoView}. Two classes that would still share a name fail the build.
 *   <li><b>Required and null.</b> Every property comes out optional. Jackson always writes every record
 *       component, so each one is required here, and may be {@code null} only if the component is annotated
 *       {@link Nullable}. The integration tests check real responses against this (ContractCheck).
 * </ul>
 */
public final class ContractSchemas {

    private static final String REF_PREFIX = "#/components/schemas/";
    private static final List<String> HOLDER_SUFFIXES = List.of("Views", "Controller", "Service", "Records");

    private ContractSchemas() {}

    public static void apply(OpenAPI openApi) {
        Components components = openApi.getComponents();
        if (components == null || components.getSchemas() == null) {
            return;
        }
        Set<String> inputs = requestSchemas(openApi);
        Set<String> outputs = responseSchemas(openApi);
        Map<String, String> renames = new HashMap<>();
        Map<String, Schema> renamed = new TreeMap<>();
        Map<String, String> owners = new HashMap<>();
        for (Map.Entry<String, Schema> entry : components.getSchemas().entrySet()) {
            String key = entry.getKey();
            Class<?> type = classFor(key);
            String name = type == null ? simpleName(key) : nameFor(type);
            String previous = owners.putIfAbsent(name, key);
            if (previous != null) {
                throw new IllegalStateException("Two API types would share the schema name %s: %s and %s. Rename one."
                        .formatted(name, previous, key));
            }
            if (type != null && type.isRecord()) {
                describeRecord(type, entry.getValue(), inputs.contains(key) && !outputs.contains(key));
            }
            renames.put(key, name);
            renamed.put(name, entry.getValue());
        }
        components.setSchemas(renamed);
        for (Schema schema : renamed.values()) {
            rewrite(schema, renames);
        }
        if (openApi.getPaths() != null) {
            for (PathItem path : openApi.getPaths().values()) {
                for (Operation operation : path.readOperations()) {
                    rewrite(operation, renames);
                }
            }
        }
    }

    /** Schemas reachable from a request body. */
    static Set<String> requestSchemas(OpenAPI openApi) {
        Set<String> roots = new LinkedHashSet<>();
        forEachOperation(openApi, operation -> {
            if (operation.getRequestBody() != null && operation.getRequestBody().getContent() != null) {
                operation.getRequestBody().getContent().values().forEach(m -> collectRefs(m.getSchema(), roots));
            }
        });
        return closure(openApi, roots);
    }

    /** Schemas reachable from a response. */
    static Set<String> responseSchemas(OpenAPI openApi) {
        Set<String> roots = new LinkedHashSet<>();
        forEachOperation(openApi, operation -> {
            if (operation.getResponses() != null) {
                operation.getResponses().values().stream().filter(r -> r.getContent() != null)
                        .forEach(r -> r.getContent().values().forEach(m -> collectRefs(m.getSchema(), roots)));
            }
        });
        return closure(openApi, roots);
    }

    private static Set<String> closure(OpenAPI openApi, Set<String> roots) {
        Map<String, Schema> all = openApi.getComponents().getSchemas();
        Set<String> seen = new LinkedHashSet<>();
        List<String> queue = new ArrayList<>(roots);
        while (!queue.isEmpty()) {
            String name = queue.removeLast();
            if (seen.add(name) && all.get(name) != null) {
                Set<String> next = new LinkedHashSet<>();
                collectRefs(all.get(name), next);
                queue.addAll(next);
            }
        }
        return seen;
    }

    @SuppressWarnings("unchecked")
    private static void collectRefs(Schema<?> schema, Set<String> into) {
        if (schema == null) {
            return;
        }
        if (schema.get$ref() != null && schema.get$ref().startsWith(REF_PREFIX)) {
            into.add(schema.get$ref().substring(REF_PREFIX.length()));
        }
        if (schema.getProperties() != null) {
            schema.getProperties().values().forEach(p -> collectRefs(p, into));
        }
        collectRefs(schema.getItems(), into);
        if (schema.getAdditionalProperties() instanceof Schema<?> additional) {
            collectRefs(additional, into);
        }
        for (List<Schema> group : new List[] {schema.getAnyOf(), schema.getOneOf(), schema.getAllOf()}) {
            if (group != null) {
                group.forEach(s -> collectRefs(s, into));
            }
        }
    }

    private static void forEachOperation(OpenAPI openApi, Consumer<Operation> action) {
        if (openApi.getPaths() != null) {
            openApi.getPaths().values().forEach(item -> item.readOperations().forEach(action));
        }
    }

    /** {@code RepairViews.PhotoView} → {@code RepairPhotoView}; top-level types keep their name. */
    static String nameFor(Class<?> type) {
        if (type.getEnclosingClass() == null) {
            return type.getSimpleName();
        }
        String outer = nameFor(type.getEnclosingClass());
        for (String suffix : HOLDER_SUFFIXES) {
            if (outer.endsWith(suffix) && outer.length() > suffix.length()) {
                outer = outer.substring(0, outer.length() - suffix.length());
                break;
            }
        }
        String inner = type.getSimpleName();
        return inner.startsWith(outer) ? inner : outer + inner;
    }

    /**
     * In a response every component is required (Jackson writes them all) and a {@link Nullable} one may be
     * {@code null}. In a request body a {@link Nullable} component is optional: it may be left out or sent as null.
     */
    private static void describeRecord(Class<?> type, Schema<?> schema, boolean input) {
        if (schema.getProperties() == null) {
            return;
        }
        Set<String> required = new LinkedHashSet<>();
        for (RecordComponent component : type.getRecordComponents()) {
            Schema<?> property = schema.getProperties().get(component.getName());
            if (property == null) {
                continue;
            }
            if (enumKeys(component) instanceof Class<?> keys && property.getAdditionalProperties() instanceof Schema<?> values) {
                property = enumKeyedMap(keys, values);
                schema.getProperties().put(component.getName(), property);
            }
            boolean optional = isNullable(component);
            if (!(input && optional)) {
                required.add(component.getName());
            }
            if (optional) {
                schema.getProperties().put(component.getName(), nullable(property));
            }
        }
        schema.setRequired(new ArrayList<>(required));
    }

    /** The key type of a {@code Map<SomeEnum, V>} component, or null. */
    private static @Nullable Class<?> enumKeys(RecordComponent component) {
        if (Map.class.isAssignableFrom(component.getType())
                && component.getGenericType() instanceof ParameterizedType map
                && map.getActualTypeArguments()[0] instanceof Class<?> key && key.isEnum()) {
            return key;
        }
        return null;
    }

    /**
     * JSON keys of an enum-keyed map are the enum's names, each one optional. OpenAPI's {@code propertyNames}
     * says the same but code generators ignore it, so the keys are spelled out as properties.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Schema<?> enumKeyedMap(Class<?> keys, Schema<?> values) {
        Schema map = new ObjectSchema();
        for (Object constant : keys.getEnumConstants()) {
            map.addProperty(((Enum<?>) constant).name(), values);
        }
        map.setAdditionalProperties(false);
        return map;
    }

    static boolean isNullable(RecordComponent component) {
        AnnotatedType use = component.getAnnotatedType();
        return use.isAnnotationPresent(Nullable.class) || component.isAnnotationPresent(Nullable.class);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Schema<?> nullable(Schema<?> property) {
        if (property.get$ref() != null) {
            Schema wrapper = new Schema<>();
            wrapper.addAnyOfItem(new Schema<>().$ref(property.get$ref()));
            wrapper.addAnyOfItem(new Schema<>().types(Set.of("null")));
            wrapper.setDescription(property.getDescription());
            return wrapper;
        }
        Set<String> types = new LinkedHashSet<>();
        if (property.getTypes() != null) {
            types.addAll(property.getTypes());
        } else if (property.getType() != null) {
            types.add(property.getType());
        }
        types.add("null");
        property.setTypes(types);
        if (property.getEnum() != null && !property.getEnum().contains(null)) {
            List values = new ArrayList<>(property.getEnum());
            values.add(null);
            property.setEnum(values);
        }
        return property;
    }

    private static void rewrite(Operation operation, Map<String, String> renames) {
        if (operation.getParameters() != null) {
            for (Parameter parameter : operation.getParameters()) {
                rewrite(parameter.getSchema(), renames);
            }
        }
        if (operation.getRequestBody() != null) {
            rewrite(operation.getRequestBody().getContent(), renames);
        }
        if (operation.getResponses() != null) {
            for (ApiResponse response : operation.getResponses().values()) {
                rewrite(response.getContent(), renames);
                if (response.getHeaders() != null) {
                    for (Header header : response.getHeaders().values()) {
                        rewrite(header.getSchema(), renames);
                    }
                }
            }
        }
    }

    private static void rewrite(Content content, Map<String, String> renames) {
        if (content != null) {
            for (MediaType media : content.values()) {
                rewrite(media.getSchema(), renames);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void rewrite(Schema<?> schema, Map<String, String> renames) {
        if (schema == null) {
            return;
        }
        String ref = schema.get$ref();
        if (ref != null && ref.startsWith(REF_PREFIX)) {
            String target = renames.get(ref.substring(REF_PREFIX.length()));
            if (target != null) {
                schema.set$ref(REF_PREFIX + target);
            }
        }
        if (schema.getProperties() != null) {
            schema.getProperties().values().forEach(p -> rewrite(p, renames));
        }
        rewrite(schema.getItems(), renames);
        if (schema.getAdditionalProperties() instanceof Schema<?> additional) {
            rewrite(additional, renames);
        }
        for (List<Schema> group : new List[] {schema.getAnyOf(), schema.getOneOf(), schema.getAllOf()}) {
            if (group != null) {
                group.forEach(s -> rewrite(s, renames));
            }
        }
    }

    /** Springdoc writes nested classes as {@code pkg.Outer.Inner}; the binary name is {@code pkg.Outer$Inner}. */
    static @Nullable Class<?> classFor(String schemaName) {
        String[] parts = schemaName.split("\\.");
        StringBuilder binary = new StringBuilder();
        boolean inClass = false;
        for (String part : parts) {
            if (!binary.isEmpty()) {
                binary.append(inClass ? '$' : '.');
            }
            binary.append(part);
            inClass |= !part.isEmpty() && Character.isUpperCase(part.charAt(0));
        }
        try {
            return Class.forName(binary.toString(), false, ContractSchemas.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    private static String simpleName(String schemaName) {
        String name = schemaName.substring(schemaName.lastIndexOf('.') + 1);
        return name.replace('$', '_');
    }
}
