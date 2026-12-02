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
 * @run main NullableParserPosTest
 */

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

import combo.ComboInstance;
import combo.ComboParameter;
import combo.ComboTask.Result;
import combo.ComboTestHelper;

import javax.tools.Diagnostic;
import javax.tools.Diagnostic.Kind;

public class NullableParserPosTest extends ComboInstance<NullableParserPosTest> {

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
        FINAL("final"),
        ANNO("@A"),
        FINAL_ANNO("final @A"),
        ANNO_FINAL("@A final");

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
        new ComboTestHelper<NullableParserPosTest>()
                .withDimension("SOURCE", (x, sk) -> x.sk = sk, SourceKind.values())
                .withDimension("NULL", (x, nk) -> x.nk = nk, NullableKind.values())
                .withDimension("MODS", (x, mk) -> x.mk = mk, ModKind.values())
                .run(NullableParserPosTest::new);
    }

    NullableKind nk;
    ModKind mk;
    SourceKind sk;

    String template = """
            class Test {
                #{NULL} String x;
                volatile #{NULL} String x;
                #{NULL} volatile String y;

                void m_local() {
                    #{NULL} String s = null;
                    #{NULL} Foo.Bar s = null;
                    #{NULL} int s = null;
                }

                #{NULL} String m_ret() { }

                #{NULL} void m_void_ret() { }

                String m_param(#{NULL} String s) { }

                String m_param_2(String a, #{NULL} String s) { }

                #{NULL} native String m_n();
                native #{NULL} String m_n();

                #{NULL} synchronized String m_s() { }
                synchronized #{NULL} String m_s() { }

                void m_for(String sarr[]) {
                    for (#{NULL} String s = null ; ;) { }
                    for (#{NULL} String s : sarr) { }
                }

                void m_try() {
                    try (#{NULL} Foo ac = null) { } catch (#{NULL} E e) { }
                }

                void m_lambda_param() {
                    Runnable r = (#{NULL} String s) -> { };
                    Runnable r = (String s, #{NULL} Integer i) -> { };
                }

                void m_instanceof() {
                    if (o instanceof #{NULL} String s) { }
                    if (o instanceof Foo(#{NULL} String s)) { }
                    if (o instanceof Foo(_, #{NULL} String s)) { }
                }

                void m_switch() {
                    switch (e) {
                        case #{NULL} String s -> { }
                        case Foo(#{NULL} String s) -> { }
                        case Foo(_, #{NULL} String s) -> { }
                    }
                }

                void m_cast() {
                    O o = (nullable String)expr;
                    O o = (nullable String & Integer)expr;
                }

                void m_array() {
                    o = new nullable String[1];
                    o = new nullable @TA String[1];
                    o = new nullable int[] { 1 };
                    o = new nullable @TA int[] { 1 };
                }

                interface I_def {
                    default #{NULL} String m() { }
                    #{NULL} default String n() { }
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
        boolean failed = sk.previewEnabled != !res.hasErrors();

        for (Diagnostic<?> diag : res.diagnosticsForKind(Kind.ERROR)) {
            if (!sk.previewEnabled &&
                    !diag.getCode().equals("compiler.err.preview.feature.disabled.plural")) {
                failed = true;
                break;
            }
        }

        if (failed) {
            fail("invalid diagnostics for source:\n" +
                    res.compilationInfo() +
                    "\nFound error: " + res.hasErrors() +
                    "\nExpected error: " + !sk.previewEnabled);
        }
    }
}
