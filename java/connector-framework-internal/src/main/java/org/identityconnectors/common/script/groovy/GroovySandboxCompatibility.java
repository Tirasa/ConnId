/*
 * ====================
 * DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS HEADER.
 *
 * Copyright 2026 ConnId. All rights reserved.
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
package org.identityconnectors.common.script.groovy;

import java.lang.reflect.Field;
import java.util.Map;
import org.codehaus.groovy.syntax.Types;
import org.identityconnectors.common.logging.Log;
import org.jenkinsci.plugins.scriptsecurity.sandbox.groovy.SandboxInterceptor;

/**
 * Workarounds for Groovy runtime changes which are not handled by the version of the Groovy
 * sandbox used by this branch.
 */
final class GroovySandboxCompatibility {

    private static final Log LOG = Log.getLog(GroovySandboxCompatibility.class);

    private static final String OPS_CLASS = "org.kohsuke.groovy.sandbox.impl.Ops";

    private static boolean PATCHED;

    private GroovySandboxCompatibility() {
    }

    /**
     * Adds the operator mappings missing from the sandbox tables.
     * <p>
     * Groovy uses dedicated {@link Types} constants for the remainder operator and for identity
     * comparisons, while the sandbox only knows the older constants. Without these mappings,
     * sandboxed scripts using {@code %}, {@code %=}, {@code ===} or {@code !==} fail with an
     * {@link IllegalArgumentException} instead of running.
     * </p>
     */
    static synchronized void patchOperatorMappings() {
        if (PATCHED) {
            return;
        }
        PATCHED = true;

        patchBinaryOperator(Types.REMAINDER, "mod");
        patchBinaryOperator(Types.COMPARE_IDENTICAL, "compareIdentical");
        patchBinaryOperator(Types.COMPARE_NOT_IDENTICAL, "compareNotIdentical");
        patchCompoundAssignmentOperator(Types.REMAINDER_EQUAL, Types.REMAINDER);
    }

    private static void patchBinaryOperator(final int type, final String method) {
        Map<Integer, String> mappings = mappings("binaryOperatorMethods");
        if (mappings != null && !mappings.containsKey(type)) {
            try {
                mappings.put(type, method);
            } catch (RuntimeException e) {
                LOG.warn(e, "Unable to patch Groovy sandbox binary operator {0}", method);
            }
        }
    }

    private static void patchCompoundAssignmentOperator(final int type, final int binaryOperatorType) {
        Map<Integer, Integer> mappings = mappings("compoundAssignmentToBinaryOperator");
        if (mappings != null && !mappings.containsKey(type)) {
            try {
                mappings.put(type, binaryOperatorType);
            } catch (RuntimeException e) {
                LOG.warn(e, "Unable to patch Groovy sandbox compound assignment operator {0}", type);
            }
        }
    }

    /**
     * Returns the requested private map of the sandbox {@code Ops} class, or {@code null} when the
     * sandbox cannot be patched.
     *
     * @param name the name of the field holding the map
     * @param <K> the key type of the map
     * @param <V> the value type of the map
     * @return the map, or {@code null} if it is not available
     */
    @SuppressWarnings("unchecked")
    private static <K, V> Map<K, V> mappings(final String name) {
        Class<?> ops = opsClass();
        if (ops == null) {
            return null;
        }

        try {
            Field field = ops.getDeclaredField(name);
            field.setAccessible(true);
            return (Map<K, V>) field.get(null);
        } catch (NoSuchFieldException e) {
            // A newer sandbox version already knows about these operators.
            return null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn(e, "Unable to patch Groovy sandbox operator mappings");
            return null;
        }
    }

    /**
     * Loads the sandbox {@code Ops} class through the sandbox class loader, so that no hard
     * dependency on the (optional) sandbox internals is added to the ConnId bundle.
     *
     * @return the {@code Ops} class, or {@code null} if it is not available
     */
    private static Class<?> opsClass() {
        try {
            return Class.forName(OPS_CLASS, false, SandboxInterceptor.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            try {
                return Class.forName(OPS_CLASS);
            } catch (ClassNotFoundException | LinkageError e2) {
                // The sandbox layout changed or the sandbox is not available at all.
                return null;
            }
        }
    }
}
