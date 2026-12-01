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
 * Portions Copyrighted 2026 ConnId
 */
package org.identityconnectors.common.security;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

public final class SecurityUtil {

    private SecurityUtil() {
    }

    /**
     * Converts chars to bytes without using any external functions that might
     * allocate additional buffers for the potentially sensitive data.
     *
     * This guarantees the caller that they only need to cleanup the input and result.
     *
     * @param chars The chars
     * @return The bytes
     */
    public static byte[] charsToBytes(char[] chars) {
        byte[] bytes = new byte[chars.length * 2];

        for (int i = 0; i < chars.length; i++) {
            char v = chars[i];
            bytes[i * 2] = (byte) (0xff & (v >> 8));
            bytes[i * 2 + 1] = (byte) (0xff & (v));
        }
        return bytes;
    }

    /**
     * Converts bytes to chars without using any external functions that might
     * allocate additional buffers for the potentially sensitive data.
     *
     * This guarantees the caller that they only need to cleanup the input and result.
     *
     * @param bytes The bytes (to convert into characters).
     * @return The characters (converted from the specified bytes).
     */
    public static char[] bytesToChars(byte[] bytes) {
        char[] chars = new char[bytes.length / 2];
        for (int i = 0; i < chars.length; i++) {
            char v = (char) (((0xFF & (bytes[i * 2])) << 8) | (0xFF & bytes[i * 2 + 1]));
            chars[i] = v;
        }
        return chars;
    }

    /**
     * Clears an array of potentially sensitive bytes
     *
     * @param bytes The bytes. May be null.
     */
    public static void clear(byte[] bytes) {
        if (bytes != null) {
            Arrays.fill(bytes, (byte) 0);
        }
    }

    /**
     * Clears an array of potentially sensitive chars
     *
     * @param chars The characters. May be null.
     */
    public static void clear(char[] chars) {
        if (chars != null) {
            Arrays.fill(chars, (char) 0);
        }
    }

    /**
     * Returns the first non-blank candidate, trimmed. This is useful when a setting may come
     * from either a system property or an environment variable.
     *
     * @param first the first candidate, typically a system property value
     * @param second the second candidate, typically an environment variable value
     * @return the first non-blank trimmed value, or {@code null} if both are blank
     */
    public static String firstNonBlank(final String first, final String second) {
        if (first != null && !first.isBlank()) {
            return first.trim();
        }
        if (second != null && !second.isBlank()) {
            return second.trim();
        }
        return null;
    }

    /**
     * Decodes and validates a Base64-encoded key.
     *
     * @param encoded the Base64-encoded key
     * @param expectedLength the expected decoded length in bytes
     * @return the decoded key; the caller must clear it when done
     * @throws IllegalArgumentException if the value is blank, not valid Base64, or has the wrong length
     */
    public static byte[] decodeBase64Key(final String encoded, final int expectedLength) {
        if (encoded == null || encoded.isBlank()) {
            throw new IllegalArgumentException("Key is not configured");
        }

        final byte[] key;
        try {
            key = Base64.getDecoder().decode(encoded.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Key is not valid Base64", e);
        }
        if (key.length != expectedLength) {
            clear(key);
            throw new IllegalArgumentException(
                    "Key must decode to " + expectedLength + " bytes, but was " + key.length);
        }
        return key;
    }

    /**
     * Generates a random key of the requested length.
     *
     * @param length the number of bytes to generate
     * @return the generated key; the caller must clear it when done
     */
    public static byte[] generateRandomKey(final int length) {
        if (length <= 0) {
            throw new IllegalArgumentException("Key length must be positive");
        }
        byte[] key = new byte[length];
        new SecureRandom().nextBytes(key);
        return key;
    }

    /**
     * Computes the base 64 encoded SHA1 hash of the input.
     *
     * @param input The input chars
     * @return the hash
     */
    public static String computeBase64SHA1Hash(char[] input) {
        // convert the char [] to bytes. I know there are utility methods for doing this, but I don't
        // know what sort of buffering they use. because it is possibly sensitive data, we do this in line so
        // that we can clear out our bytes after we are done.
        byte[] bytes = null;
        try {
            bytes = SecurityUtil.charsToBytes(input);
            return SecurityUtil.computeBase64SHA1Hash(bytes);
        } finally {
            // clear the possibly sensitive bytes out
            SecurityUtil.clear(bytes);
            // no need to clear "data" since it is now just a hash
        }
    }

    /**
     * Computes the base 64 encoded SHA1 hash of the input.
     *
     * @param bytes The input bytes.
     * @return the hash (computed from the input bytes).
     */
    public static String computeBase64SHA1Hash(byte[] bytes) {
        byte[] data;
        try {
            MessageDigest hasher = MessageDigest.getInstance("SHA");
            data = hasher.digest(bytes);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return Base64.getEncoder().encodeToString(data);
    }

    /**
     * Verifies the base 64-encoded SHA1 hash of the input.
     *
     * @param input The input chars
     * @param hash The expected hash
     * @return true if the hash of the input characters matches the expected
     * hash.
     */
    public static boolean verifyBase64SHA1Hash(char[] input, String hash) {
        String inputHash = computeBase64SHA1Hash(input);
        return inputHash.equals(hash);
    }

    /**
     * Decrypts the value of a {@link GuardedString}.
     *
     * @param guardedString the guarded string value.
     * @return the clear string value.
     * @since 1.4
     */
    public static String decrypt(GuardedString guardedString) {
        String[] clearText = new String[1];
        guardedString.access((clearChars) -> {
            clearText[0] = new String(clearChars);
        });
        return clearText[0];
    }

    /**
     * Decrypts the value of a {@link GuardedByteArray}.
     *
     * @param guardedByteArray the guarded byte array value.
     * @return the clear byte array value.
     * @since 1.4
     */
    public static byte[] decrypt(GuardedByteArray guardedByteArray) {
        byte[][] clearByte = new byte[1][];
        guardedByteArray.access((clearBytes) -> {
            clearByte[0] = clearBytes;
        });
        return clearByte[0];
    }
}
