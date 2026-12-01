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
package org.identityconnectors.common.security.impl;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import org.identityconnectors.common.security.Encryptor;
import org.identityconnectors.common.security.EncryptorFactory;
import org.identityconnectors.common.security.SecurityUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

public class ConfiguredEncryptorTests {

    private static final byte[] MASTER_KEY = filledKey((byte) 0x2A);

    private static final String ENCODED_KEY = Base64.getEncoder().encodeToString(MASTER_KEY);

    @AfterEach
    public void clearProperty() {
        System.clearProperty(EncryptorFactory.CONFIGURED_KEY_PROPERTY);
    }

    @Test
    public void testSamePlaintextProducesDifferentCiphertext() {
        System.setProperty(EncryptorFactory.CONFIGURED_KEY_PROPERTY, ENCODED_KEY);
        Encryptor encryptor = new EncryptorFactoryImpl().getConfiguredEncryptor();
        byte[] plain = "secret".getBytes(StandardCharsets.UTF_8);

        byte[] first = encryptor.encrypt(plain);
        byte[] second = encryptor.encrypt(plain);

        assertFalse(Arrays.equals(first, second));
        assertArrayEquals(plain, encryptor.decrypt(first));
        assertArrayEquals(plain, encryptor.decrypt(second));
    }

    @Test
    public void testConfiguredEncryptorIsPortableAcrossInstances() {
        System.setProperty(EncryptorFactory.CONFIGURED_KEY_PROPERTY, ENCODED_KEY);
        byte[] plain = "shared secret".getBytes(StandardCharsets.UTF_8);

        byte[] ciphertext = new EncryptorFactoryImpl().getConfiguredEncryptor().encrypt(plain);
        byte[] decrypted = new EncryptorFactoryImpl().getConfiguredEncryptor().decrypt(ciphertext);

        assertArrayEquals(plain, decrypted);
    }

    @Test
    public void testDefaultEncryptorIsUnchanged() {
        Encryptor encryptor = new EncryptorFactoryImpl().getDefaultEncryptor();
        byte[] plain = "secret".getBytes(StandardCharsets.UTF_8);

        assertTrue(Arrays.equals(encryptor.encrypt(plain), encryptor.encrypt(plain)));
    }

    @Test
    public void testConfiguredEncryptorRejectsLegacyCiphertext() {
        System.setProperty(EncryptorFactory.CONFIGURED_KEY_PROPERTY, ENCODED_KEY);
        Encryptor configured = new EncryptorFactoryImpl().getConfiguredEncryptor();
        byte[] legacy = new EncryptorFactoryImpl().getDefaultEncryptor()
                .encrypt("secret".getBytes(StandardCharsets.UTF_8));

        assertThrows(IllegalArgumentException.class, () -> configured.decrypt(legacy));
    }

    @Test
    public void testConfigurationPrecedence() {
        byte[] fromProperty = filledKey((byte) 0x11);
        String property = Base64.getEncoder().encodeToString(fromProperty);

        assertArrayEquals(fromProperty, EncryptorFactoryImpl.readConfiguredKey(property, ENCODED_KEY));
        assertArrayEquals(MASTER_KEY, EncryptorFactoryImpl.readConfiguredKey("  ", ENCODED_KEY));
        SecurityUtil.clear(fromProperty);
    }

    @Test
    public void testConfigurationValidation() {
        assertThrows(IllegalStateException.class,
                () -> EncryptorFactoryImpl.readConfiguredKey(null, null));
        assertThrows(IllegalStateException.class,
                () -> EncryptorFactoryImpl.readConfiguredKey("!!!", null));
        assertThrows(IllegalStateException.class, () -> EncryptorFactoryImpl.readConfiguredKey(
                Base64.getEncoder().encodeToString(new byte[16]), null));
    }

    @Test
    public void testConfiguredKeySource() {
        assertEquals(EncryptorFactory.CONFIGURED_KEY_PROPERTY,
                EncryptorFactoryImpl.configuredKeySource("key"));
        assertEquals(EncryptorFactory.CONFIGURED_KEY_ENV,
                EncryptorFactoryImpl.configuredKeySource("  "));
    }

    private static byte[] filledKey(final byte value) {
        byte[] key = new byte[ConfiguredEncryptorImpl.MASTER_KEY_LENGTH];
        Arrays.fill(key, value);
        return key;
    }
}
