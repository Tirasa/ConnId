/*
 * ====================
 * DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS HEADER.
 *
 * Copyright 2008-2009 Sun Microsystems, Inc. All rights reserved.
 *
 * The contents of this file are subject to the terms of the Common Development
 * and Distribution License("CDDL") (the "License").  You may not use this file
 * except in compliance with the License.
 *
 * You can obtain a copy of the License at
 * http://opensource.org/licenses/cddl1.php
 * See the License for the specific language governing permissions and limitations
 * under the License.
 *
 * When distributing the Covered Code, include this CDDL Header Notice in each file
 * and include the License file at http://opensource.org/licenses/cddl1.php.
 * If applicable, add the following below this CDDL Header, with the fields
 * enclosed by brackets [] replaced by your own identifying information:
 * "Portions Copyrighted [year] [name of copyright owner]"
 * ====================
 * Portions Copyrighted 2018 ConnId
 */
package org.identityconnectors.common.script.groovy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.identityconnectors.common.script.ScriptExecutor;
import org.identityconnectors.common.script.ScriptExecutorFactory;
import org.junit.jupiter.api.Test;

public class GroovyScriptExecutorFactoryTests {

    @Test
    public void testValidScript() throws Exception {
        ScriptExecutor ex = getScriptExecutor("print 'Hello World\\n'");
        ex.execute(null);
        ex.execute(null);
        ex.execute(null);
        ex.execute(null);
    }

    @Test
    public void testWithVariables() throws Exception {
        Object actual;
        ScriptExecutor ex = getScriptExecutor("return y != null ? y : x;");
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 1);
        vars.put("y", null);
        actual = ex.execute(vars);
        assertEquals(actual, 1);
        actual = ex.execute(Map.<String, Object>of("x", 1, "y", 2));
        assertEquals(actual, 2);
        vars = new HashMap<>();
        vars.put("x", 3);
        vars.put("y", null);
        actual = ex.execute(vars);
        assertEquals(actual, 3);
    }

    @Test
    public void testCommonScriptConstructsStillWork() throws Exception {
        ScriptExecutor ex = getScriptExecutor(
                "def values = [1, 2, 3]\n"
                + "return values.findAll { it > 1 }.collect { it * 2 }.join(\",\") + \"-\""
                + " + (\"1\" as Integer)");
        assertEquals("4,6-1", ex.execute(null));
    }

    @Test
    public void testOperatorsIntroducedInGroovy6() throws Exception {
        assertEquals(1, getScriptExecutor("return 7 % 2").execute(null));
        assertEquals(1, getScriptExecutor("def a = 7\na %= 2\nreturn a").execute(null));
        assertEquals("2,4", getScriptExecutor(
                "return [1, 2, 3, 4].findAll { it % 2 == 0 }.join(\",\")").execute(null));
        assertEquals(true, getScriptExecutor(
                "def a = [1]\ndef b = a\nreturn (a === b) && (a !== [1])").execute(null));
    }

    @Test
    public void testCommandExecutionIsBlocked() {
        assertBlocked("\"echo should-not-run\".execute()");
        assertBlocked("new ProcessBuilder([\"echo\", \"should-not-run\"]).start()");
        assertBlocked("evaluate(\"1\")");
        assertBlocked("System.loadLibrary(\"should-not-load\")");
        assertBlocked("this.addShutdownHook { \"echo should-not-run\".execute() }");
    }

    @Test
    public void testGroovyEntryPointsAreBlocked() {
        assertBlocked("groovy.lang.GroovyShell.main([\"-e\", \"1\"] as String[])");
        assertBlocked("groovy.ui.GroovyMain.main([\"-e\", \"1\"] as String[])");
        assertBlocked("new groovy.util.GroovyScriptEngine(\"/tmp\")");
        assertBlocked("groovy.grape.Grape.grab(\"org.example:foo:1.0\")");
    }

    @Test
    public void testRuntimeIndirectionIsBlocked() {
        assertBlocked("org.codehaus.groovy.runtime.InvokerHelper.invokeStaticMethod("
                + "\"java.lang.Runtime\", \"getRuntime\", null)");
        assertBlocked("org.codehaus.groovy.runtime.DefaultGroovyMethods.invokeMethod("
                + "java.lang.Runtime, \"getRuntime\", null)");
        assertBlocked("this.metaClass.invokeMethod(this, \"evaluate\", \"1\")");
        assertBlocked("def a = [\"1\"] as Object[]\n"
                + "org.codehaus.groovy.runtime.ScriptBytecodeAdapter.invokeMethodN("
                + "this.class, this, \"evaluate\", a)");
    }

    @Test
    public void testFileModificationIsBlocked() throws Exception {
        Path file = Files.createTempFile("connid-groovy-sandbox", ".tmp");
        try {
            ScriptExecutor ex = getScriptExecutor("f.delete()");
            assertThrows(SecurityException.class,
                    () -> ex.execute(Map.<String, Object>of("f", file.toFile())));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private void assertBlocked(String script) {
        ScriptExecutor ex = getScriptExecutor(script);
        assertThrows(SecurityException.class, () -> ex.execute(null));
    }

    private ScriptExecutor getScriptExecutor(String script) {
        ClassLoader loader = getClass().getClassLoader();
        return ScriptExecutorFactory.newInstance("GROOVY").newScriptExecutor(loader, script, false);
    }
}
