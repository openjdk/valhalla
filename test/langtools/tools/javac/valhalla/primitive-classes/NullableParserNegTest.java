/*
 * Copyright (c) 2026, Oracle and/or its affiliates. All rights reserved.
 * DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS FILE HEADER.
 *
 * This code is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License version 2 only, as
 * published by the Free Software Foundation.  Oracle designates this
 * particular file as subject to the "Classpath" exception as provided
 * by Oracle in the LICENSE file that accompanied this code.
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
 * @summary Smoke test for nullable declaration parsing
 * @library /tools/javac/lib
 * @modules jdk.compiler/com.sun.tools.javac.api
 *          jdk.compiler/com.sun.tools.javac.file
 *          jdk.compiler/com.sun.tools.javac.util
 * @build combo.ComboTestHelper
 *
 * @run main NullableParserNegTest
 */

import combo.ComboInstance;
import combo.ComboParameter;
import combo.ComboTask.Result;
import combo.ComboTestHelper;

import javax.tools.Diagnostic;
import javax.tools.Diagnostic.Kind;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntUnaryOperator;

public class NullableParserNegTest extends ComboInstance<NullableParserNegTest> {

    enum NullableKind implements ComboParameter {
        NULLABLE_PRE("nullable #{MODS}"),
        NULLABLE_POST("#{MODS} nullable");

        final String nullableTemplate;

        NullableKind(String nullableTemplate) {
            this.nullableTemplate = nullableTemplate;
        }

        @Override
        public String expand(String optParameter) {
            return nullableTemplate;
        }
    }

    enum ModKind implements ComboParameter {
        NONE(""),
        ABSTRACT("abstract"),
        FINAL("final"),
        ANNO("@A"),
        STATIC("static"),
        PUBLIC("public"),
        PROTECTED("protected"),
        PRIVATE("private"),
        STRICT("strictfp");

        final String modStr;

        ModKind(String modStr) {
            this.modStr = modStr;
        }

        @Override
        public String expand(String optParameter) {
            return modStr;
        }
    }

    enum SourceKind {
        N(false, x -> x),
        N_PREVIEW(true, x -> x),
        N_MIN_ONE(false, x -> x - 1);

        final boolean previewEnabled;
        final IntUnaryOperator sourceOp;

        SourceKind(boolean previewEnabled, IntUnaryOperator sourceOp) {
            this.previewEnabled = previewEnabled;
            this.sourceOp = sourceOp;
        }

        String source(int version) {
            return "" + sourceOp.applyAsInt(version);
        }
    }

    public static void main(String... args) throws Exception {
        new ComboTestHelper<NullableParserNegTest>()
                .withDimension("SOURCE", (x, sk) -> x.sk = sk, SourceKind.values())
                .withDimension("NULL", (x, nk) -> x.nk = nk, NullableKind.values())
                .withDimension("MODS", (x, mk) -> x.mk = mk, ModKind.values())
                .run(NullableParserNegTest::new);
    }

    NullableKind nk;
    ModKind mk;
    SourceKind sk;

    String template = """
            class Test {
                #{NULL} class C1 { }

                #{NULL} interface I1 { }

                #{NULL} record R1() { }

                #{NULL} enum E1 { }

                #{NULL} @interface A1 { }

                void newClass() {
                    new nullable Foo();
                    outer.new nullable Foo();
                }
            }
            """;

    @Override
    public void doWork() throws IOException {
        int version = Runtime.version().feature();
        List<String> options = new ArrayList<>();
        options.add("-source");
        options.add(sk.source(version));
        if (sk.previewEnabled) {
            options.add("--enable-preview");
        }
        newCompilationTask()
                .withOptions(options)
                .withSourceFromTemplate(template)
                .parse(this::check);
    }

    void check(Result<?> res) {
        boolean failed = !res.hasErrors();

        Set<String> expectedErrors = new HashSet<>();
        expectedErrors.add("compiler.err.nullable.not.allowed.here");
        if (res.diagnosticsForKey("compiler.err.nullable.not.allowed.here").size() != 7) {
            failed = true;
        }
        if (!sk.previewEnabled) {
            expectedErrors.add("compiler.err.preview.feature.disabled.plural");
            if (res.diagnosticsForKey("compiler.err.preview.feature.disabled.plural").size() != 1) {
                failed = true;
            }
        }

        for (Diagnostic<?> diag : res.diagnosticsForKind(Kind.ERROR)) {
            if (!expectedErrors.contains(diag.getCode())) {
                failed = true;
                break;
            }
        }

        if (failed) {
            fail("invalid diagnostics for source:\n" +
                    res.compilationInfo() +
                    "\nFound error: " + res.hasErrors() +
                    "\nExpected errors: " + expectedErrors);
        }
    }
}
