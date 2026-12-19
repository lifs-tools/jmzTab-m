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
package org.lifstools.mztab2.model;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.net.URI;
import java.net.URL;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import org.opentest4j.TestAbortedException;

/**
 * Reflection helpers for baseline model tests (#292 follow-up). The
 * openapi-generated model classes are plain POJOs whose
 * equals/hashCode/toString contracts and fluent setters were never
 * exercised: most of the generated test stubs are empty TODO methods.
 * These helpers let the contract sweep ({@link ModelContractTest}) and
 * the generated per-property baseline tests cover that boilerplate
 * without hand-writing hundreds of tests.
 *
 * <p>Properties without an accessor pair, or with a type no sample value
 * can be generated for, are skipped via JUnit assumptions rather than
 * failing, so newly added model properties show up as skips instead of
 * breaking the build.</p>
 */
public final class ModelTestSupport {

    private ModelTestSupport() {
    }

    private static final int MAX_DEPTH = 3;

    /**
     * equals/hashCode/toString smoke contract for one model instance:
     * toString must not return null, hashCode must not throw, equals must
     * be reflexive and false for null, and a second fresh instance must not
     * break any of the three.
     */
    public static void contractSmoke(Object model) {
        assertNotNull(model);
        assertNotNull(model.toString(), "toString must not return null");
        model.hashCode(); // must not throw
        assertTrue(model.equals(model), "equals must be reflexive");
        assertFalse(model.equals(null), "equals(null) must be false");
        Object other = newInstance(model.getClass());
        if (other != null) {
            model.equals(other); // must not throw
            other.hashCode();
            assertNotNull(other.toString());
        }
    }

    /**
     * Setter -&gt; getter round trip for one bean property, addressed by its
     * field name. Finds the getter (getX/isX/fluent x()) and the setter
     * (setX(v)/fluent x(v)), generates a sample value from the getter's
     * return type, sets it and asserts the getter reads it back. Properties
     * without an accessor pair or sample value are skipped.
     */
    public static void propertyRoundTrip(Object model, String property) {
        Class<?> cls = model.getClass();
        TestAbortedException addItemSkip = null;
        Method getter = findGetter(cls, property);
        assumeTrue(getter != null,
            () -> "no getter found for property '" + property + "' on " + cls.getSimpleName());
        if (List.class.isAssignableFrom(getter.getReturnType())) {
            // Independent of the setter: uses its own fresh instance. A skip
            // here is deferred (not thrown) so that it cannot abort the
            // setter round trip below - a list property without an
            // addXxxItem helper must still get its setter tested. The
            // deferred skip is re-thrown at the end, once the round trip
            // has run, so it stays visible in the test report.
            try {
                addItemRoundTrip(cls, property,
                    Character.toUpperCase(property.charAt(0)) + property.substring(1));
            } catch (TestAbortedException skip) {
                addItemSkip = skip;
            }
        }
        Method setter = findSetter(cls, property, getter.getReturnType());
        assumeTrue(setter != null,
            () -> "no setter found for property '" + property + "' on " + cls.getSimpleName());
        Object value = sampleValue(getter.getGenericReturnType(), 0);
        assumeTrue(value != null,
            () -> "no sample value for type " + getter.getGenericReturnType() + " of property '"
                + property + "' on " + cls.getSimpleName());
        invoke(setter, model, value);
        Object read = invoke(getter, model);
        if (value instanceof List) {
            assertTrue(read instanceof List,
                () -> "getter for list property '" + property + "' must return a List");
            assertTrue(((List<?>) read).containsAll((List<?>) value),
                () -> "list property '" + property + "' must read back the set values");
        } else if (isValueType(value)) {
            assertEquals(value, read, () -> "property '" + property + "' must round-trip");
        } else {
            assertSame(value, read,
                () -> "property '" + property + "' must read back the same reference");
        }
        if (addItemSkip != null) {
            // the setter round trip ran; now report the deferred add-item skip
            throw addItemSkip;
        }
    }

    /**
     * For list properties, exercise the generated add&lt;Property&gt;Item
     * convenience method on a fresh instance (the setter round trip may have
     * installed an immutable list) and assert that the item shows up in the
     * getter's list. These lazy-list helpers were among the missed
     * instructions in the api module coverage report.
     */
    private static void addItemRoundTrip(Class<?> cls, String property, String suffix) {
        Method addItem = null;
        for (Method m : cls.getMethods()) {
            if (m.getName().equals("add" + suffix + "Item") && m.getParameterCount() == 1) {
                addItem = m;
                break;
            }
        }
        assumeTrue(addItem != null,
            () -> "no add" + suffix + "Item method on " + cls.getSimpleName());
        Object item = sampleValue(addItem.getGenericParameterTypes()[0], 0);
        assumeTrue(item != null,
            () -> "no sample value for add" + suffix + "Item on " + cls.getSimpleName());
        Object fresh = newInstance(cls);
        assumeTrue(fresh != null, () -> "no no-arg constructor on " + cls.getSimpleName());
        invoke(addItem, fresh, item);
        Method getter = findGetter(cls, property);
        Object read = invoke(getter, fresh);
        assertTrue(read instanceof List && ((List<?>) read).contains(item),
            () -> "add" + suffix + "Item must append to property '" + property
                + "' of " + cls.getSimpleName());
    }

    /**
     * The property names of a model class, from its declared instance
     * fields (static and synthetic fields excluded).
     */
    public static List<String> propertiesOf(Class<?> cls) {
        List<String> properties = new ArrayList<>();
        for (java.lang.reflect.Field field : cls.getDeclaredFields()) {
            if (!java.lang.reflect.Modifier.isStatic(field.getModifiers())
                && !field.isSynthetic()) {
                properties.add(field.getName());
            }
        }
        return properties;
    }

    /**
     * All concrete classes of the model package, discovered from the
     * classpath (target/classes when running under surefire). Interfaces,
     * enums, anonymous/inner classes and classes without a no-arg
     * constructor are excluded.
     */
    public static Stream<Class<?>> modelClasses() {
        String packagePath = "org/lifstools/mztab2/model";
        List<Class<?>> classes = new ArrayList<>();
        try {
            Enumeration<java.net.URL> roots = ModelTestSupport.class.getClassLoader()
                .getResources(packagePath);
            while (roots.hasMoreElements()) {
                java.net.URL root = roots.nextElement();
                if (!"file".equals(root.getProtocol())) {
                    continue; // jar classpaths are not walked
                }
                java.nio.file.Path dir = java.nio.file.Paths.get(root.toURI());
                try (Stream<java.nio.file.Path> walk = java.nio.file.Files.walk(dir)) {
                    walk.filter(p -> p.toString().endsWith(".class"))
                        .forEach(p -> {
                            String relative = dir.relativize(p).toString();
                            String className = packagePath.replace('/', '.') + "."
                                + relative.substring(0, relative.length() - ".class".length())
                                    .replace(java.io.File.separatorChar, '.');
                            if (className.contains("$")) {
                                return; // inner/anonymous classes
                            }
                            if (className.endsWith("Test") || className.endsWith("TestSupport")) {
                                return; // test classes share the package on the test classpath
                            }
                            try {
                                Class<?> cls = Class.forName(className);
                                if (cls.isInterface() || cls.isEnum()
                                    || java.lang.reflect.Modifier.isAbstract(cls.getModifiers())) {
                                    return;
                                }
                                if (newInstance(cls) != null) {
                                    classes.add(cls);
                                }
                            } catch (Throwable t) {
                                // unloadable class: skip
                            }
                        });
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("cannot enumerate model classes", e);
        }
        return classes.stream().sorted((a, b) -> a.getSimpleName().compareTo(b.getSimpleName()));
    }

    /** Instantiate via the declared no-arg constructor, or null if none. */
    public static Object newInstance(Class<?> cls) {
        try {
            Constructor<?> ctor = cls.getDeclaredConstructor();
            ctor.setAccessible(true);
            return ctor.newInstance();
        } catch (Throwable t) {
            return null;
        }
    }

    private static Method findGetter(Class<?> cls, String property) {
        String suffix = Character.toUpperCase(property.charAt(0)) + property.substring(1);
        for (String name : new String[] {"get" + suffix, "is" + suffix, property}) {
            try {
                Method m = cls.getMethod(name);
                if (m.getParameterCount() == 0 && m.getReturnType() != void.class) {
                    return m;
                }
            } catch (NoSuchMethodException e) {
                // try next spelling
            }
        }
        return null;
    }

    private static Method findSetter(Class<?> cls, String property, Class<?> type) {
        String suffix = Character.toUpperCase(property.charAt(0)) + property.substring(1);
        Class<?> boxedType = box(type);
        for (String name : new String[] {"set" + suffix, property}) {
            for (Method m : cls.getMethods()) {
                if (m.getName().equals(name) && m.getParameterCount() == 1
                    && box(m.getParameterTypes()[0]).isAssignableFrom(boxedType)) {
                    return m;
                }
            }
        }
        return null;
    }

    /** Primitive -> wrapper mapping so e.g. boolean setter / Boolean getter match. */
    private static Class<?> box(Class<?> type) {
        if (!type.isPrimitive()) {
            return type;
        }
        if (type == boolean.class) {
            return Boolean.class;
        }
        if (type == byte.class) {
            return Byte.class;
        }
        if (type == short.class) {
            return Short.class;
        }
        if (type == int.class) {
            return Integer.class;
        }
        if (type == long.class) {
            return Long.class;
        }
        if (type == float.class) {
            return Float.class;
        }
        if (type == double.class) {
            return Double.class;
        }
        if (type == char.class) {
            return Character.class;
        }
        return type; // void.class
    }

    private static Object invoke(Method method, Object target, Object... args) {
        try {
            method.setAccessible(true);
            return method.invoke(target, args);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("cannot invoke " + method + " on " + target.getClass(), e);
        }
    }

    private static boolean isValueType(Object value) {
        return value instanceof String || value instanceof Number || value instanceof Boolean
            || value instanceof Character || value instanceof Enum || value instanceof URI
            || value instanceof URL || value instanceof BigDecimal || value instanceof BigInteger;
    }

    /**
     * A sample value for the given type, or null if none can be generated.
     * Model classes are instantiated recursively up to {@link #MAX_DEPTH}.
     */
    static Object sampleValue(Type type, int depth) {
        if (depth > MAX_DEPTH) {
            return null;
        }
        if (type instanceof Class) {
            Class<?> cls = (Class<?>) type;
            if (cls == String.class) {
                return "test";
            }
            if (cls == Integer.class || cls == int.class) {
                return 1;
            }
            if (cls == Long.class || cls == long.class) {
                return 1L;
            }
            if (cls == Double.class || cls == double.class) {
                return 1.5d;
            }
            if (cls == Float.class || cls == float.class) {
                return 1.5f;
            }
            if (cls == Short.class || cls == short.class) {
                return (short) 1;
            }
            if (cls == Byte.class || cls == byte.class) {
                return (byte) 1;
            }
            if (cls == Boolean.class || cls == boolean.class) {
                return true;
            }
            if (cls == Character.class || cls == char.class) {
                return 'x';
            }
            if (cls == BigDecimal.class) {
                return BigDecimal.ONE;
            }
            if (cls == BigInteger.class) {
                return BigInteger.ONE;
            }
            if (cls == URI.class) {
                return URI.create("https://example.org/test");
            }
            if (cls == URL.class) {
                try {
                    return URI.create("https://example.org/test").toURL();
                } catch (java.net.MalformedURLException e) {
                    return null;
                }
            }
            if (cls.isEnum()) {
                Object[] constants = cls.getEnumConstants();
                return constants.length > 0 ? constants[0] : null;
            }
            if (List.class.isAssignableFrom(cls)) {
                return new ArrayList<>();
            }
            if (Map.class.isAssignableFrom(cls)) {
                return Map.of();
            }
            if (cls.getName().startsWith("org.lifstools.mztab2.model")
                || cls.getName().startsWith("uk.ac.ebi.pride.jmztab2.model")) {
                return newInstance(cls);
            }
            return null;
        }
        if (type instanceof ParameterizedType) {
            ParameterizedType pt = (ParameterizedType) type;
            if (List.class.isAssignableFrom((Class<?>) pt.getRawType())) {
                Object element = sampleValue(pt.getActualTypeArguments()[0], depth + 1);
                return element == null ? new ArrayList<>() : List.of(element);
            }
            if (Map.class.isAssignableFrom((Class<?>) pt.getRawType())) {
                return Map.of();
            }
        }
        return null;
    }
}
