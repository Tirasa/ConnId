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

import org.identityconnectors.common.logging.Log;
import org.identityconnectors.common.security.Encryptor;
import org.identityconnectors.common.security.EncryptorFactory;
import org.identityconnectors.common.security.SecurityUtil;

public class EncryptorFactoryImpl extends EncryptorFactory {

    private static final Log LOG = Log.getLog(EncryptorFactoryImpl.class);

    private final Encryptor defaultEncryptor;

    private volatile Encryptor configuredEncryptor;

    public EncryptorFactoryImpl() {
        defaultEncryptor = new EncryptorImpl(true);
    }

    @Override
    public Encryptor getDefaultEncryptor() {
        return defaultEncryptor;
    }

    @Override
    public Encryptor newRandomEncryptor() {
        return new EncryptorImpl(false);
    }

    @Override
    public synchronized Encryptor getConfiguredEncryptor() {
        if (configuredEncryptor == null) {
            String propertyValue = System.getProperty(CONFIGURED_KEY_PROPERTY);
            String envValue = System.getenv(CONFIGURED_KEY_ENV);
            String source = configuredKeySource(propertyValue);
            byte[] key = readConfiguredKey(propertyValue, envValue);
            try {
                configuredEncryptor = new ConfiguredEncryptorImpl(key);
            } finally {
                SecurityUtil.clear(key);
            }
            LOG.ok("Using configured encryptor with key from {0}", source);
        }
        return configuredEncryptor;
    }

    static String configuredKeySource(final String propertyValue) {
        return propertyValue != null && !propertyValue.isBlank()
                ? CONFIGURED_KEY_PROPERTY : CONFIGURED_KEY_ENV;
    }

    static byte[] readConfiguredKey(final String propertyValue, final String envValue) {
        String source = configuredKeySource(propertyValue);
        try {
            return SecurityUtil.decodeBase64Key(
                    SecurityUtil.firstNonBlank(propertyValue, envValue),
                    ConfiguredEncryptorImpl.MASTER_KEY_LENGTH);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Configured encryptor key from " + source + ": "
                    + e.getMessage(), e);
        }
    }

}
