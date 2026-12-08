/*
 * Copyright 2026 LIFS Tools Consortium.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.lifstools.mztab2.cli;

import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.util.Converter;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import org.junit.jupiter.api.Test;
import org.lifstools.mztab2.io.MzTabWriterDefaults;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.ValidationMessage;

/**
 * The native validator reads and writes the model with Jackson, which needs
 * reflection. Native-image only allows reflection on the classes that its
 * configuration registers, so a model class or a (de)serializer that is
 * missing there fails only in the native binary, e.g. --fromJson ends with
 * an exception, or --toJson writes part of the model. This test finds them
 * in the jar build.
 */
public class NativeImageReflectionConfigTest {

    private static final String CONFIG_DIR = "/META-INF/native-image/org.lifs-tools/jmztabm-cli/";
    private static final String MODEL_PACKAGE = MzTab.class.getPackageName() + ".";
    private static final ObjectMapper JSON = new ObjectMapper();

    /**
     * Model classes: every member, for Jackson's introspection, so that a
     * property added later is found too. Enums may be registered in either
     * file.
     */
    @Test
    void everyModelClassIsRegisteredWithAllMembers() throws IOException {
        Set<String> registered = new TreeSet<>();
        for (JsonNode entry : read("reflect-config.json")) {
            if (entry.path("allDeclaredConstructors").asBoolean()
                && entry.path("allDeclaredMethods").asBoolean()
                && entry.path("allDeclaredFields").asBoolean()) {
                registered.add(entry.path("name").asText());
            }
        }
        Set<String> registeredAnyhow = registeredTypes();
        List<String> missing = modelClasses().stream()
            .filter(type -> !(type.isEnum() && registeredAnyhow.contains(type.getName())))
            .map(Class::getName)
            .filter(name -> !registered.contains(name))
            .sorted()
            .toList();
        assertEquals(List.of(), missing,
            "add these to " + CONFIG_DIR + "reflect-config.json with all declared members");
    }

    /** Classes that Jackson creates from an annotation: their constructor. */
    @Test
    void everyAnnotatedSerializerAndDeserializerIsRegistered() throws IOException {
        Set<String> registered = registeredTypes();
        Set<Class<?>> annotated = new LinkedHashSet<>(modelClasses());
        annotated.addAll(mixIns());
        Set<String> missing = new TreeSet<>();
        for (Class<?> type : annotated) {
            for (Class<?> using : annotatedUsing(type)) {
                if (!registered.contains(using.getName())) {
                    missing.add(using.getName() + " (used by " + type.getName() + ")");
                }
            }
        }
        assertEquals(Set.of(), missing,
            "register the no-arg constructor of these in " + CONFIG_DIR + "reachability-metadata.json");
    }

    private static Set<String> registeredTypes() throws IOException {
        Set<String> registered = new TreeSet<>();
        for (JsonNode entry : read("reflect-config.json")) {
            registered.add(entry.path("name").asText());
        }
        for (JsonNode entry : read("reachability-metadata.json").path("reflection")) {
            registered.add(entry.path("type").asText());
        }
        return registered;
    }

    private static JsonNode read(String file) throws IOException {
        try (InputStream in = NativeImageReflectionConfigTest.class.getResourceAsStream(CONFIG_DIR + file)) {
            assertNotNull(in, CONFIG_DIR + file);
            return JSON.readTree(in);
        }
    }

    /** The model classes that Jackson reaches from the documents it reads and writes. */
    private static Set<Class<?>> modelClasses() {
        Set<Class<?>> found = new LinkedHashSet<>();
        Deque<Class<?>> todo = new ArrayDeque<>(List.of(MzTab.class, ValidationMessage.class));
        while (!todo.isEmpty()) {
            Class<?> type = todo.pop();
            if (!type.getName().startsWith(MODEL_PACKAGE) || !found.add(type)) {
                continue;
            }
            todo.add(type.getSuperclass() == null ? Object.class : type.getSuperclass());
            todo.addAll(List.of(type.getDeclaredClasses()));
            for (Method method : type.getDeclaredMethods()) {
                List<Type> types = new ArrayList<>(List.of(method.getGenericParameterTypes()));
                types.add(method.getGenericReturnType());
                for (Type t : types) {
                    rawClasses(t, todo);
                }
            }
        }
        return found;
    }

    private static void rawClasses(Type type, Deque<Class<?>> out) {
        switch (type) {
            case Class<?> c -> out.add(c.isArray() ? c.getComponentType() : c);
            case ParameterizedType p -> {
                rawClasses(p.getRawType(), out);
                for (Type arg : p.getActualTypeArguments()) {
                    rawClasses(arg, out);
                }
            }
            case GenericArrayType a -> rawClasses(a.getGenericComponentType(), out);
            case WildcardType w -> {
                for (Type bound : w.getUpperBounds()) {
                    rawClasses(bound, out);
                }
            }
            default -> {
            }
        }
    }

    /** The mix-ins that the mzTab writer adds to the model classes. */
    private static Set<Class<?>> mixIns() {
        MzTabWriterDefaults defaults = new MzTabWriterDefaults();
        List<ObjectMapper> mappers = List.of(defaults.defaultMapper(), defaults.metadataMapper(),
            defaults.smallMoleculeSummaryMapper(), defaults.smallMoleculeFeatureMapper(),
            defaults.smallMoleculeEvidenceMapper());
        Set<Class<?>> mixIns = new LinkedHashSet<>();
        for (Class<?> model : modelClasses()) {
            for (ObjectMapper mapper : mappers) {
                Class<?> mixIn = mapper.findMixInClassFor(model);
                if (mixIn != null) {
                    mixIns.add(mixIn);
                }
            }
        }
        return mixIns;
    }

    private static Set<Class<?>> annotatedUsing(Class<?> type) {
        List<AnnotatedElement> elements = new ArrayList<>();
        elements.add(type);
        elements.addAll(List.of(type.getDeclaredFields()));
        elements.addAll(List.of(type.getDeclaredMethods()));
        Set<Class<?>> using = new LinkedHashSet<>();
        for (AnnotatedElement element : elements) {
            JsonSerialize ser = element.getAnnotation(JsonSerialize.class);
            if (ser != null) {
                Stream.of(ser.using(), ser.contentUsing(), ser.keyUsing(), ser.nullsUsing(),
                    ser.converter(), ser.contentConverter()).forEach(using::add);
            }
            JsonDeserialize deser = element.getAnnotation(JsonDeserialize.class);
            if (deser != null) {
                Stream.of(deser.using(), deser.contentUsing(), deser.keyUsing(),
                    deser.converter(), deser.contentConverter(), deser.builder()).forEach(using::add);
            }
        }
        using.removeAll(Set.of(JsonSerializer.None.class, JsonDeserializer.None.class,
            com.fasterxml.jackson.databind.KeyDeserializer.None.class, Converter.None.class, Void.class));
        return using;
    }
}
