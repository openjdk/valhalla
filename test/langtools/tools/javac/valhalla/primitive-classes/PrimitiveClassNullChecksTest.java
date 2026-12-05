/*
 * Copyright (c) 2026, Oracle and/or its affiliates. All rights reserved.
 * DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS FILE HEADER.
 *
 * This code is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License version 2 only, as
 * published by the Free Software Foundation.
 *
 * This code is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE.  See the GNU General Public License
 * version 2 for more details (a copy is included in the LICENSE file that
 * accompanied this code).
 *
 * You should have received a copy of the GNU General Public License version
 * 2 along with this work; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin St, Fifth Floor, Boston, MA 02110-1301 USA.
 *
 * Please contact Oracle, 500 Oracle Parkway, Redwood Shores, CA 94065 USA
 * or visit www.oracle.com if you need additional information or have any
 * questions.
 */

/*
 * @test
 * @summary Javac should generate null checks for stores to null-checked storages
 * @enablePreview
 * @modules
 *     jdk.compiler/com.sun.tools.javac.util
 * @run main PrimitiveClassNullChecksTest
 */

import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.MethodModel;
import java.lang.classfile.instruction.InvokeInstruction;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.sun.tools.javac.util.Assert;

public class PrimitiveClassNullChecksTest {

    // AutoCloseable for the resource variable case
    primitive class primitiveclass implements AutoCloseable {
        public primitiveclass() {}

        public void close() {}
    }

    interface Maker {
        primitiveclass make();
    }

    interface Converter {
        primitiveclass convert(primitiveclass p);
    }

    static class Holder {
        Holder(primitiveclass p) {}
    }

    static final List<primitiveclass> NULLS = Collections.singletonList(null);
    static final List<primitiveclass> NON_NULLS = List.of(new primitiveclass());

    primitiveclass field;

    // parameters are checked on entry to the method, constructor or lambda body
    void param(primitiveclass p) {}

    <T> void generic(T t) {}

    void takesObject(Object o) {}

    primitiveclass fromObject(Object o) {
        return new primitiveclass();
    }

    primitiveclass ret(List<primitiveclass> l) {
        return l.get(0);
    }

    primitiveclass retNew() {
        return new primitiveclass();
    }

    primitiveclass retParam(primitiveclass p) {
        return p;
    }

    <T> T id(T t) {
        return t;
    }

    Maker getFirstRef(List<primitiveclass> l) {
        return l::getFirst;
    }

    void local(List<primitiveclass> l) {
        primitiveclass p = l.get(0);
    }

    void assign(List<primitiveclass> l) {
        primitiveclass p = new primitiveclass();
        p = l.get(0);
    }

    void assignParam(primitiveclass p, List<primitiveclass> l) {
        p = l.get(0);
    }

    void loop(List<primitiveclass> l) {
        for (primitiveclass p : l) {}
    }

    void resource(List<primitiveclass> l) {
        try (primitiveclass r = l.get(0)) {}
    }

    void inferred(List<primitiveclass> l) {
        var p = l.get(0);
    }

    Object cast(Object o) {
        return (primitiveclass) o;
    }

    void cast2(Object o) {
        primitiveclass p = (primitiveclass) o;
    }

    Object cast3(List<primitiveclass> l) {
        return (Object) l.get(0);
    }

    // values that are known to be non-null are not checked
    void knownNonNull(primitiveclass p, boolean b) {
        primitiveclass a = new primitiveclass();
        primitiveclass c = p;
        primitiveclass d = (c);
        primitiveclass e = b ? a : d;
        primitiveclass f;
        f = e;
        Object g = (primitiveclass) f;
    }

    // fields and array components are left to the VM
    void heap(List<primitiveclass> l) {
        field = l.get(0);
        primitiveclass[] array = new primitiveclass[1];
        array[0] = l.get(0);
    }

    public static void main(String... args) throws Exception {
        new PrimitiveClassNullChecksTest().run();
    }

    void run() throws Exception {
        assertNPE("param", () -> param(null));
        generic(null);
        assertNPE("<init>", () -> new Holder(null));
        Consumer<primitiveclass> implicitParam = p -> {};
        assertNPE("lambda$", () -> implicitParam.accept(null));
        BiFunction<primitiveclass, primitiveclass, String> explicitParams = (primitiveclass p1, primitiveclass p2) -> "";
        assertNPE("lambda$", () -> explicitParams.apply(new primitiveclass(), null));
        // method references leave their parameters to the referenced method
        Consumer<primitiveclass> methodRef = this::takesObject;
        methodRef.accept(null);
        Converter convertedMethodRef = this::fromObject;
        convertedMethodRef.convert(null); // no NPE the referred method accepts Object
        Converter retParamRef = this::retParam;
        assertNPE("retParam", () -> retParamRef.convert(null)); // the referred method checks its parameter

        assertNPE("ret", () -> ret(NULLS));
        ret(NON_NULLS);
        assertNPE("retParam", () -> retParam(null));
        Assert.check(id(null) == null);
        Maker declaredPrimitiveClass = () -> NULLS.get(0);
        assertNPE("lambda$", () -> declaredPrimitiveClass.make());
        Maker blockBody = () -> { return NULLS.get(0); };
        assertNPE("lambda$", () -> blockBody.make());
        Supplier<primitiveclass> declaredT = () -> NULLS.get(0);
        Assert.check(declaredT.get() == null);
        assertNPE("lambda$getFirstRef", () -> getFirstRef(NULLS).make());
        Supplier<primitiveclass> declaredTRef = NULLS::getFirst;
        Assert.check(declaredTRef.get() == null);

        assertNPE("local", () -> local(NULLS));
        local(NON_NULLS);
        assertNPE("assign", () -> assign(NULLS));
        assertNPE("assignParam", () -> assignParam(new primitiveclass(), NULLS));
        assertNPE("loop", () -> loop(NULLS));
        loop(NON_NULLS);
        assertNPE("resource", () -> resource(NULLS));
        resource(NON_NULLS);
        assertNPE("inferred", () -> inferred(NULLS));
        assertNPE("cast", () -> cast(null));
        cast(new primitiveclass());
        assertNPE("cast2", () -> cast2(null));
        Assert.check(cast3(NULLS) == null);

        knownNonNull(new primitiveclass(), true);
        heap(NULLS);
        Assert.check(field == null);

        checkNullChecks();
    }

    /**
     * Checks how many null checks each method has
     */
    void checkNullChecks() throws Exception {
        Map<String, Integer> expected = new HashMap<>();
        expected.put("param", 1);
        expected.put("generic", 0);
        expected.put("ret", 1);
        expected.put("retNew", 0);
        expected.put("retParam", 1);
        expected.put("id", 0);
        expected.put("local", 1);
        expected.put("assign", 1);
        expected.put("assignParam", 2);
        expected.put("loop", 1);
        expected.put("resource", 1);
        expected.put("inferred", 1);
        expected.put("cast", 1);
        expected.put("cast2", 1);
        expected.put("cast3", 0);
        expected.put("knownNonNull", 1);
        expected.put("heap", 0);
        byte[] bytes;
        try (var in = PrimitiveClassNullChecksTest.class.getResourceAsStream("PrimitiveClassNullChecksTest.class")) {
            bytes = in.readAllBytes();
        }
        ClassModel cm = ClassFile.of().parse(bytes);
        Map<String, Integer> found = new HashMap<>();
        for (MethodModel m : cm.methods()) {
            String name = m.methodName().stringValue();
            if (expected.containsKey(name)) {
                found.put(name, nullChecks(m));
            }
        }
        Assert.check(found.equals(expected), "expected " + expected + ", found " + found);
    }

    int nullChecks(MethodModel m) {
        return (int) m.code().orElseThrow().elementStream()
                .filter(e -> e instanceof InvokeInstruction i &&
                        i.owner().asInternalName().equals("java/util/Objects") &&
                        i.name().equalsString("requireNonNull"))
                .count();
    }

    /**
     * Checks that {@code r} throws a NullPointerException from a method whose name starts with
     * {@code method}
     */
    void assertNPE(String method, Runnable r) {
        try {
            r.run();
        } catch (NullPointerException e) {
            StackTraceElement frame = Arrays.stream(e.getStackTrace())
                    .filter(f -> !f.getClassName().equals("java.util.Objects"))
                    .findFirst()
                    .orElseThrow();
            Assert.check(frame.getMethodName().startsWith(method),
                    "expected the null check in " + method + ", found it in " + frame);
            return;
        }
        throw new AssertionError(method + ": no NullPointerException");
    }
}
