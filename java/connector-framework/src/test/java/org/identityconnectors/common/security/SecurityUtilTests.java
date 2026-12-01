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
 * Portions Copyrighted 2026 ConnId
 */
package org.identityconnectors.common.security;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.Base64;
import org.junit.jupiter.api.Test;

public class SecurityUtilTests {

    @Test
    public void testFirstNonBlank() {
        assertEquals("property", SecurityUtil.firstNonBlank(" property ", " env "));
        assertEquals("env", SecurityUtil.firstNonBlank("  ", " env "));
        assertEquals("env", SecurityUtil.firstNonBlank(null, "env"));
        assertNull(SecurityUtil.firstNonBlank("", "  "));
    }

    @Test
    public void testDecodeBase64Key() {
        byte[] key = SecurityUtil.generateRandomKey(32);
        String encoded = Base64.getEncoder().encodeToString(key);
        assertArrayEquals(key, SecurityUtil.decodeBase64Key(" " + encoded + " ", 32));
        SecurityUtil.clear(key);
    }

    @Test
    public void testDecodeBase64KeyRejectsInvalidInput() {
        assertThrows(IllegalArgumentException.class, () -> SecurityUtil.decodeBase64Key(null, 32));
        assertThrows(IllegalArgumentException.class, () -> SecurityUtil.decodeBase64Key("!!!", 32));
        assertThrows(IllegalArgumentException.class, () -> SecurityUtil.decodeBase64Key(
                Base64.getEncoder().encodeToString(new byte[16]), 32));
    }

    @Test
    public void testGenerateRandomKey() {
        byte[] first = SecurityUtil.generateRandomKey(32);
        byte[] second = SecurityUtil.generateRandomKey(32);
        assertEquals(32, first.length);
        assertFalse(Arrays.equals(first, second));
        SecurityUtil.clear(first);
        SecurityUtil.clear(second);
        assertThrows(IllegalArgumentException.class, () -> SecurityUtil.generateRandomKey(0));
    }

    @Test
    public void testClear() {
        byte[] bytes = { 1, 2, 3 };
        SecurityUtil.clear(bytes);
        assertArrayEquals(new byte[3], bytes);
        char[] chars = { 'a', 'b', 'c' };
        SecurityUtil.clear(chars);
        assertArrayEquals(new char[3], chars);
        SecurityUtil.clear((byte[]) null);
        SecurityUtil.clear((char[]) null);
    }
}
