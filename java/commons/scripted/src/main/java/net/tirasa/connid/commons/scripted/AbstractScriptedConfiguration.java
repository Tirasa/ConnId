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

import java.nio.file.Files;
import java.nio.file.Path;
import org.identityconnectors.common.logging.Log;
import org.identityconnectors.framework.spi.AbstractConfiguration;
import org.identityconnectors.framework.spi.ConfigurationProperty;

public abstract class AbstractScriptedConfiguration extends AbstractConfiguration {

    protected static final Log LOG = Log.getLog(AbstractScriptedConfiguration.class);

    /**
     * Scripting language.
     */
    private String scriptingLanguage = "GROOVY";

    public String getScriptingLanguage() {
        return scriptingLanguage;
    }

    public void setScriptingLanguage(String value) {
        this.scriptingLanguage = value;
    }

    /**
     * Should password be passed to scripts in clear text?
     */
    private boolean clearTextPasswordToScript = true;

    @ConfigurationProperty(displayMessageKey = "clearTextPasswordToScript.display",
            helpMessageKey = "clearTextPasswordToScript.help", order = 1)
    public boolean getClearTextPasswordToScript() {
        return clearTextPasswordToScript;
    }

    public void setClearTextPasswordToScript(boolean value) {
        this.clearTextPasswordToScript = value;
    }

    /**
     * By default, scripts are loaded and compiled when a connector instance ss created and initialized.
     * Setting reloadScriptOnExecution to true will make the connector load and compile the script every time it is
     * called.
     * Use only for test/debug purpose since this can have a significant impact on performance.
     */
    private boolean reloadScriptOnExecution = false;

    @ConfigurationProperty(displayMessageKey = "reloadScriptOnExecution.display",
            helpMessageKey = "reloadScriptOnExecution.help", order = 2)
    public boolean isReloadScriptOnExecution() {
        return reloadScriptOnExecution;
    }

    public void setReloadScriptOnExecution(boolean reloadScriptOnExecution) {
        this.reloadScriptOnExecution = reloadScriptOnExecution;
    }

    /**
     * Create script filename.
     */
    private String createScriptFileName = null;

    @ConfigurationProperty(displayMessageKey = "createScriptFileName.display",
            helpMessageKey = "createScriptFileName.help", order = 10)
    public String getCreateScriptFileName() {
        return createScriptFileName;
    }

    public void setCreateScriptFileName(String value) {
        this.createScriptFileName = value;
    }

    /**
     * Update script FileName.
     */
    private String updateScriptFileName = null;

    @ConfigurationProperty(displayMessageKey = "updateScriptFileName.display",
            helpMessageKey = "updateScriptFileName.help", order = 11)
    public String getUpdateScriptFileName() {
        return updateScriptFileName;
    }

    public void setUpdateScriptFileName(String value) {
        this.updateScriptFileName = value;
    }

    /**
     * Delete script FileName.
     */
    private String deleteScriptFileName = null;

    @ConfigurationProperty(displayMessageKey = "deleteScriptFileName.display",
            helpMessageKey = "deleteScriptFileName.help", order = 12)
    public String getDeleteScriptFileName() {
        return deleteScriptFileName;
    }

    public void setDeleteScriptFileName(String value) {
        this.deleteScriptFileName = value;
    }

    /**
     * Search script FileName.
     */
    private String searchScriptFileName = null;

    @ConfigurationProperty(displayMessageKey = "searchScriptFileName.display",
            helpMessageKey = "searchScriptFileName.help", order = 13)
    public String getSearchScriptFileName() {
        return searchScriptFileName;
    }

    public void setSearchScriptFileName(String value) {
        this.searchScriptFileName = value;
    }

    /**
     * Authenticate script FileName.
     */
    private String authenticateScriptFileName = null;

    @ConfigurationProperty(displayMessageKey = "authenticateScriptFileName.display",
            helpMessageKey = "authenticateScriptFileName.help", order = 14)
    public String getAuthenticateScriptFileName() {
        return authenticateScriptFileName;
    }

    public void setAuthenticateScriptFileName(String value) {
        this.authenticateScriptFileName = value;
    }

    /**
     * Resolve username script FileName.
     */
    private String resolveUsernameScriptFileName = null;

    @ConfigurationProperty(displayMessageKey = "resolveUsernameScriptFileName.display",
            helpMessageKey = "resolveUsernameScriptFileName.help", order = 15)
    public String getResolveUsernameScriptFileName() {
        return resolveUsernameScriptFileName;
    }

    public void setResolveUsernameScriptFileName(String value) {
        this.resolveUsernameScriptFileName = value;
    }

    /**
     * Sync script FileName.
     */
    private String syncScriptFileName = null;

    @ConfigurationProperty(displayMessageKey = "syncScriptFileName.display",
            helpMessageKey = "syncScriptFileName.help", order = 16)
    public String getSyncScriptFileName() {
        return syncScriptFileName;
    }

    public void setSyncScriptFileName(String value) {
        this.syncScriptFileName = value;
    }

    /**
     * Schema script FileName.
     */
    private String schemaScriptFileName = null;

    @ConfigurationProperty(displayMessageKey = "schemaScriptFileName.display",
            helpMessageKey = "schemaScriptFileName.help", order = 17)
    public String getSchemaScriptFileName() {
        return schemaScriptFileName;
    }

    public void setSchemaScriptFileName(String value) {
        this.schemaScriptFileName = value;
    }

    /**
     * Test script FileName.
     */
    private String testScriptFileName = null;

    @ConfigurationProperty(displayMessageKey = "testScriptFileName.display",
            helpMessageKey = "testScriptFileName.help", order = 18)
    public String getTestScriptFileName() {
        return testScriptFileName;
    }

    public void setTestScriptFileName(String value) {
        this.testScriptFileName = value;
    }

    /**
     * Base directory on the server where script files must reside.
     * When set, all script file names are resolved relative to this directory and must not escape it.
     * Script file names must be relative paths without absolute paths or path traversal components.
     */
    private String scriptDirectory = null;

    @ConfigurationProperty(displayMessageKey = "scriptDirectory.display",
            helpMessageKey = "scriptDirectory.help", order = 19)
    public String getScriptDirectory() {
        return scriptDirectory;
    }

    public void setScriptDirectory(String value) {
        this.scriptDirectory = value;
    }

    // =======================================================================
    // Configuration Interface
    // =======================================================================
    /**
     * Attempt to validate the arguments added to the Configuration.
     */
    @Override
    public void validate() {
        // Validate the actions
        LOG.info("Checking Create Script filename");
        checkFileIsReadable("Create", getCreateScriptFileName());
        LOG.info("Checking Update Script filename");
        checkFileIsReadable("Update", getUpdateScriptFileName());
        LOG.info("Checking Delete Script filename");
        checkFileIsReadable("Delete", getDeleteScriptFileName());
        LOG.info("Checking Search Script filename");
        checkFileIsReadable("Search", getSearchScriptFileName());
        LOG.info("Checking Sync Script filename");
        checkFileIsReadable("Sync", getSyncScriptFileName());
        LOG.info("Checking Test Script filename");
        checkFileIsReadable("Test", getTestScriptFileName());
    }

    /**
     * Format message with arguments.
     *
     * @param key key of the message
     * @param objects arguments
     * @return the localized message string
     */
    public String getMessage(String key, Object... objects) {
        final String fmt = getConnectorMessages().format(key, key, objects);
        LOG.ok("Get for a key {0} connector message {1}", key, fmt);
        return fmt;
    }

    protected void checkFileIsReadable(final String type, final String fileName) {
        if (fileName == null) {
            LOG.ok("{0} Script Filename is null", type);
        } else {
            // never allow absolute paths or path traversal components
            if (Path.of(fileName).isAbsolute() || fileName.contains("..")) {
                throw new IllegalArgumentException(
                        type + " script file name must be a relative path without traversal: " + fileName);
            }

            final Path base = scriptDirectory == null
                    ? Path.of(".").toAbsolutePath().normalize()
                    : Path.of(scriptDirectory).toAbsolutePath().normalize();

            // resolve variables first, then resolve against the base directory
            final String resolved = AbstractScriptedConnector.resolveVariables(fileName);
            final Path target = base.resolve(resolved).normalize();

            if (!target.equals(base) && !target.startsWith(base)) {
                throw new IllegalArgumentException(
                        type + " script file must be inside " + scriptDirectory + ": " + fileName);
            }

            try {
                if (Files.isReadable(target)) {
                    LOG.ok("{0} is readable", fileName);
                } else {
                    throw new IllegalArgumentException("Can't read " + fileName);
                }
            } catch (SecurityException e) {
                throw new IllegalArgumentException("Can't read " + fileName, e);
            }
        }
    }
}
