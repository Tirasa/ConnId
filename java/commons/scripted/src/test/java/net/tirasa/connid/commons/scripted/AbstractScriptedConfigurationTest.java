/*
 * ====================
 * DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS HEADER.
 *
 * Copyright 2016 ConnId. All rights reserved.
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
 */
package net.tirasa.connid.commons.scripted;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * Tests that script file names are confined to the configured script directory
 * and that absolute paths or path traversal components are rejected.
 */
public class AbstractScriptedConfigurationTest {

    private static class TestConfiguration extends AbstractScriptedConfiguration {
        TestConfiguration(final String scriptDirectory) {
            setScriptDirectory(scriptDirectory);
        }
    }

    @Test
    public void testRelativePathInsideScriptDirectoryIsAccepted() throws IOException {
        final Path scriptDir = Files.createTempDirectory("script-dir-test");
        try {
            final Path scriptFile = scriptDir.resolve("test.groovy");
            Files.writeString(scriptFile, "return true");

            final TestConfiguration config = new TestConfiguration(scriptDir.toString());
            config.setTestScriptFileName("test.groovy");
            assertDoesNotThrow(config::validate);
        } finally {
            Files.walk(scriptDir).
                    sorted(java.util.Comparator.reverseOrder()).
                    forEach(p -> {
                        try {
                            Files.delete(p);
                        } catch (IOException e) {
                            // ignore
                        }
                    });
        }
    }

    @Test
    public void testAbsolutePathIsRejected() throws IOException {
        final Path scriptDir = Files.createTempDirectory("script-dir-test");
        try {
            final Path scriptFile = scriptDir.resolve("test.groovy");
            Files.writeString(scriptFile, "return true");

            final TestConfiguration config = new TestConfiguration(scriptDir.toString());
            config.setTestScriptFileName(scriptFile.toAbsolutePath().toString());
            assertThrows(IllegalArgumentException.class, config::validate);
        } finally {
            Files.walk(scriptDir).
                    sorted(java.util.Comparator.reverseOrder()).
                    forEach(p -> {
                        try {
                            Files.delete(p);
                        } catch (IOException e) {
                            // ignore
                        }
                    });
        }
    }

    @Test
    public void testPathTraversalIsRejected() throws IOException {
        final Path scriptDir = Files.createTempDirectory("script-dir-test");
        try {
            final TestConfiguration config = new TestConfiguration(scriptDir.toString());
            config.setTestScriptFileName("../outside.groovy");
            assertThrows(IllegalArgumentException.class, config::validate);
        } finally {
            Files.walk(scriptDir).
                    sorted(java.util.Comparator.reverseOrder()).
                    forEach(p -> {
                        try {
                            Files.delete(p);
                        } catch (IOException e) {
                            // ignore
                        }
                    });
        }
    }

    @Test
    public void testPathOutsideScriptDirectoryIsRejected() throws IOException {
        final Path scriptDir = Files.createTempDirectory("script-dir-test");
        final Path otherDir = Files.createTempDirectory("other-dir-test");
        try {
            final Path outsideFile = otherDir.resolve("outside.groovy");
            Files.writeString(outsideFile, "return true");

            final TestConfiguration config = new TestConfiguration(scriptDir.toString());
            config.setTestScriptFileName("../" + otherDir.getFileName() + "/outside.groovy");
            assertThrows(IllegalArgumentException.class, config::validate);
        } finally {
            Files.walk(scriptDir).
                    sorted(java.util.Comparator.reverseOrder()).
                    forEach(p -> {
                        try {
                            Files.delete(p);
                        } catch (IOException e) {
                            // ignore
                        }
                    });
            Files.walk(otherDir).
                    sorted(java.util.Comparator.reverseOrder()).
                    forEach(p -> {
                        try {
                            Files.delete(p);
                        } catch (IOException e) {
                            // ignore
                        }
                    });
        }
    }

    @Test
    public void testNullFileNameIsAccepted() throws IOException {
        final Path scriptDir = Files.createTempDirectory("script-dir-test");
        try {
            final TestConfiguration config = new TestConfiguration(scriptDir.toString());
            config.setTestScriptFileName(null);
            assertDoesNotThrow(config::validate);
        } finally {
            Files.walk(scriptDir).
                    sorted(java.util.Comparator.reverseOrder()).
                    forEach(p -> {
                        try {
                            Files.delete(p);
                        } catch (IOException e) {
                            // ignore
                        }
                    });
        }
    }
}
