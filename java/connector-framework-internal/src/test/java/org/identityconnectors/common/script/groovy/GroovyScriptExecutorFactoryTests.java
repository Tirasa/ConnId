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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import org.identityconnectors.common.CollectionUtil;
import org.identityconnectors.common.script.ScriptExecutor;
import org.identityconnectors.common.script.ScriptExecutorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

public class GroovyScriptExecutorFactoryTests {

    @BeforeAll
    public static void warmUpCommonPool() throws Exception {
        // Create the common pool workers before any interceptor is registered, so that they do not
        // inherit it and the tests actually verify the callback wrapping.
        ForkJoinPool.commonPool().submit(() -> {
        }).get();
    }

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
        actual = ex.execute(CollectionUtil.<String, Object>newMap("x", 1, "y", null));
        assertEquals(actual, 1);
        actual = ex.execute(CollectionUtil.<String, Object>newMap("x", 1, "y", 2));
        assertEquals(actual, 2);
        actual = ex.execute(CollectionUtil.<String, Object>newMap("x", 3, "y", null));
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
    public void testRemainderAndIdentityOperators() throws Exception {
        assertEquals(1, getScriptExecutor("return 7 % 2").execute(null));
        // The %= compound assignment cannot be supported here: with the sandbox version available on
        // this branch the Groovy 5 compiler transformation drops the assignment, so it is left
        // failing with IllegalArgumentException instead of silently returning a wrong value.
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
                    () -> ex.execute(CollectionUtil.<String, Object>newMap("f", file.toFile())));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void testAsynchronousExecutionIsSandboxed() throws Exception {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        // Create the worker thread before the sandbox is registered for the execution.
        executor.submit(() -> {
        }).get();
        Path file = Files.createTempFile("connid-groovy-async", ".tmp");
        try {
            ScriptExecutor ex = getScriptExecutor(
                    "exec.submit({ f.delete() } as java.util.concurrent.Callable).get()");
            ExecutionException failure = assertThrows(ExecutionException.class,
                    () -> ex.execute(CollectionUtil.<String, Object>newMap(
                            "exec", executor, "f", file.toFile())));
            assertTrue(failure.getCause() instanceof SecurityException);
            assertTrue(Files.exists(file));
        } finally {
            Files.deleteIfExists(file);
            executor.shutdownNow();
        }
    }

    @Test
    public void testExecutorExecuteIsSandboxed() throws Exception {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        executor.submit(() -> {
        }).get();
        Path file = Files.createTempFile("connid-groovy-async-execute", ".tmp");
        CountDownLatch latch = new CountDownLatch(1);
        try {
            ScriptExecutor ex = getScriptExecutor(
                    "exec.execute({ latch.countDown(); try { f.delete() } catch (Throwable ignored) { } }"
                    + " as Runnable)");
            ex.execute(CollectionUtil.<String, Object>newMap(
                    "exec", executor, "f", file.toFile(), "latch", latch));
            assertTrue(latch.await(5, TimeUnit.SECONDS));
            assertTrue(Files.exists(file));
        } finally {
            Files.deleteIfExists(file);
            executor.shutdownNow();
        }
    }

    @Test
    public void testCompletionStageCallbackIsSandboxed() throws Exception {
        Path file = Files.createTempFile("connid-groovy-stage", ".tmp");
        try {
            ScriptExecutor ex = getScriptExecutor(
                    "java.util.concurrent.CompletableFuture.supplyAsync({ f.delete() }).get()");
            ExecutionException failure = assertThrows(ExecutionException.class,
                    () -> ex.execute(CollectionUtil.<String, Object>newMap("f", file.toFile())));
            assertTrue(failure.getCause() instanceof SecurityException);
            assertTrue(Files.exists(file));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void testParallelStreamCallbacksAreSandboxed() throws Exception {
        Path file = Files.createTempFile("connid-groovy-parallel", ".tmp");
        try {
            ScriptExecutor ex = getScriptExecutor(
                    "[1, 2, 3, 4].parallelStream().forEach {"
                    + " try { f.delete() } catch (Throwable ignored) { } }");
            ex.execute(CollectionUtil.<String, Object>newMap("f", file.toFile()));
            assertTrue(Files.exists(file));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void testStreamFactoryCallbacksAreSandboxed() throws Exception {
        Path file = Files.createTempFile("connid-groovy-generate", ".tmp");
        try {
            ScriptExecutor ex = getScriptExecutor(
                    "java.util.stream.Stream.generate({\n"
                    + "  try { f.delete() } catch (Throwable ignored) { }\n"
                    + "  'x'\n"
                    + "}).parallel().limit(2).forEach { }");
            ex.execute(CollectionUtil.<String, Object>newMap("f", file.toFile()));
            assertTrue(Files.exists(file));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void testForkJoinTaskCallbacksAreSandboxed() throws Exception {
        Path file = Files.createTempFile("connid-groovy-forkjoin", ".tmp");
        try {
            ScriptExecutor ex = getScriptExecutor(
                    "java.util.concurrent.ForkJoinTask.adapt({"
                    + " try { f.delete() } catch (Throwable ignored) { } } as Runnable).fork().join()");
            ex.execute(CollectionUtil.<String, Object>newMap("f", file.toFile()));
            assertTrue(Files.exists(file));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void testExecutorCompletionServiceCallbacksAreSandboxed() throws Exception {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        executor.submit(() -> {
        }).get();
        Path file = Files.createTempFile("connid-groovy-completion", ".tmp");
        try {
            ScriptExecutor ex = getScriptExecutor(
                    "def service = new java.util.concurrent.ExecutorCompletionService(exec)\n"
                    + "service.submit({ f.delete() } as java.util.concurrent.Callable).get()");
            ExecutionException failure = assertThrows(ExecutionException.class,
                    () -> ex.execute(CollectionUtil.<String, Object>newMap(
                            "exec", executor, "f", file.toFile())));
            assertTrue(failure.getCause() instanceof SecurityException);
            assertTrue(Files.exists(file));
        } finally {
            Files.deleteIfExists(file);
            executor.shutdownNow();
        }
    }

    @Test
    public void testParallelCollectorCallbacksAreSandboxed() throws Exception {
        Path file = Files.createTempFile("connid-groovy-collector", ".tmp");
        try {
            ScriptExecutor ex = getScriptExecutor(
                    "[1, 2, 3, 4].parallelStream().collect("
                    + "java.util.stream.Collectors.mapping({\n"
                    + "  try { f.delete() } catch (Throwable ignored) { }\n"
                    + "  it\n"
                    + "}, java.util.stream.Collectors.toList()))");
            ex.execute(CollectionUtil.<String, Object>newMap("f", file.toFile()));
            assertTrue(Files.exists(file));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void testAsynchronousExecutionStillWorks() throws Exception {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        executor.submit(() -> {
        }).get();
        try {
            ScriptExecutor ex = getScriptExecutor(
                    "exec.submit({ 40 + 2 } as java.util.concurrent.Callable).get()");
            assertEquals(42, ex.execute(CollectionUtil.<String, Object>newMap("exec", executor)));
        } finally {
            executor.shutdownNow();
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
