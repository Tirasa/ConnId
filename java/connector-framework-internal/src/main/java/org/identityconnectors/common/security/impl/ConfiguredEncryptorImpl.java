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

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.identityconnectors.common.security.Encryptor;
import org.identityconnectors.common.security.SecurityUtil;

/**
 * AES-CBC encryptor with a random IV and an encrypt-then-MAC layer, keyed by a master key
 * supplied from configuration rather than from the class sources.
 *
 * <p>Ciphertext layout: {@code MAGIC || IV || AES-CBC ciphertext || HMAC-SHA256}. The magic prefix
 * makes the format distinguishable from the legacy {@link EncryptorImpl} output.</p>
 */
final class ConfiguredEncryptorImpl implements Encryptor {

    static final int MASTER_KEY_LENGTH = 32;

    private static final byte[] MAGIC = { 0x43, 0x49, 0x44, 0x45, 0x01 };

    private static final int IV_LENGTH = 16;

    private static final int AES_KEY_LENGTH = 32;

    private static final int MAC_LENGTH = 32;

    private static final byte[] AES_KEY_LABEL =
            "connid-configured-aes-key".getBytes(StandardCharsets.US_ASCII);

    private static final byte[] MAC_KEY_LABEL =
            "connid-configured-hmac-key".getBytes(StandardCharsets.US_ASCII);

    private static final SecureRandom RANDOM = new SecureRandom();

    private final SecretKeySpec aesKey;

    private final SecretKeySpec macKey;

    ConfiguredEncryptorImpl(final byte[] masterKey) {
        byte[] aesKeyBytes = deriveKey(masterKey, AES_KEY_LABEL, AES_KEY_LENGTH);
        byte[] macKeyBytes = deriveKey(masterKey, MAC_KEY_LABEL, MAC_LENGTH);
        try {
            aesKey = new SecretKeySpec(aesKeyBytes, "AES");
            macKey = new SecretKeySpec(macKeyBytes, "HmacSHA256");
        } finally {
            SecurityUtil.clear(aesKeyBytes);
            SecurityUtil.clear(macKeyBytes);
        }
    }

    @Override
    public byte[] encrypt(final byte[] bytes) {
        byte[] iv = new byte[IV_LENGTH];
        RANDOM.nextBytes(iv);
        byte[] ciphertext = null;
        byte[] mac = null;
        try {
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.ENCRYPT_MODE, aesKey, new IvParameterSpec(iv));
            ciphertext = cipher.doFinal(bytes);

            int ciphertextOffset = MAGIC.length + IV_LENGTH;
            byte[] result = new byte[ciphertextOffset + ciphertext.length + MAC_LENGTH];
            System.arraycopy(MAGIC, 0, result, 0, MAGIC.length);
            System.arraycopy(iv, 0, result, MAGIC.length, IV_LENGTH);
            System.arraycopy(ciphertext, 0, result, ciphertextOffset, ciphertext.length);

            mac = computeMac(result, ciphertextOffset + ciphertext.length);
            System.arraycopy(mac, 0, result, ciphertextOffset + ciphertext.length, MAC_LENGTH);
            return result;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot encrypt with the configured key", e);
        } finally {
            SecurityUtil.clear(iv);
            if (ciphertext != null) {
                SecurityUtil.clear(ciphertext);
            }
            if (mac != null) {
                SecurityUtil.clear(mac);
            }
        }
    }

    @Override
    public byte[] decrypt(final byte[] bytes) {
        int minLength = MAGIC.length + IV_LENGTH + 16 + MAC_LENGTH;
        if (bytes == null || bytes.length < minLength || !startsWithMagic(bytes)) {
            throw new IllegalArgumentException(
                    "Encrypted bytes are not in the configured-encryptor format");
        }

        int macOffset = bytes.length - MAC_LENGTH;
        byte[] expectedMac = computeMac(bytes, macOffset);
        byte[] actualMac = Arrays.copyOfRange(bytes, macOffset, bytes.length);
        boolean valid = MessageDigest.isEqual(expectedMac, actualMac);
        SecurityUtil.clear(expectedMac);
        SecurityUtil.clear(actualMac);
        if (!valid) {
            throw new IllegalArgumentException("Encrypted bytes failed the integrity check");
        }

        byte[] iv = Arrays.copyOfRange(bytes, MAGIC.length, MAGIC.length + IV_LENGTH);
        byte[] ciphertext = Arrays.copyOfRange(bytes, MAGIC.length + IV_LENGTH, macOffset);
        try {
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.DECRYPT_MODE, aesKey, new IvParameterSpec(iv));
            return cipher.doFinal(ciphertext);
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("Cannot decrypt configured-encrypted bytes", e);
        } finally {
            SecurityUtil.clear(iv);
            SecurityUtil.clear(ciphertext);
        }
    }

    private byte[] computeMac(final byte[] data, final int length) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(macKey);
            mac.update(data, 0, length);
            return mac.doFinal();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }

    private static byte[] deriveKey(final byte[] masterKey, final byte[] label, final int length) {
        byte[] derived = null;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(masterKey, "HmacSHA256"));
            mac.update(label);
            mac.update((byte) 0x01);
            derived = mac.doFinal();
            return Arrays.copyOf(derived, length);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        } finally {
            if (derived != null) {
                SecurityUtil.clear(derived);
            }
        }
    }

    private static boolean startsWithMagic(final byte[] bytes) {
        for (int i = 0; i < MAGIC.length; i++) {
            if (bytes[i] != MAGIC[i]) {
                return false;
            }
        }
        return true;
    }
}
