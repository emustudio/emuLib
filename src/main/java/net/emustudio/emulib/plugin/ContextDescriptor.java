/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin;

import net.jcip.annotations.Immutable;

import java.util.Optional;

/**
 * A context which a plugin provides or requires, as declared in its {@link PluginDescriptor}.
 * <p>
 * emuStudio uses it in the schema editor, to check connections and to name them. At run time, a plugin gets a context
 * from the context pool even if it is not declared.
 */
@Immutable
public final class ContextDescriptor {
    /**
     * ID of a context, or of an end of a connection, if none is given.
     */
    public static final String DEFAULT_ID = "default";

    private final String context;
    private final String id;
    private final String cellType;
    private final String label;
    private final boolean optional;

    private ContextDescriptor(DescriptorMap fields) {
        this.context = fields.getJavaName("context");
        this.id = fields.getOptionalText("id").orElse(DEFAULT_ID);
        this.cellType = fields.getOptionalJavaName("cellType").orElse(null);
        this.label = fields.getOptionalText("label").orElse(null);
        this.optional = fields.getBoolean("optional", false);
    }

    static ContextDescriptor provided(DescriptorMap fields) {
        fields.allowOnly("context", "id", "cellType", "label");
        return new ContextDescriptor(fields);
    }

    static ContextDescriptor required(DescriptorMap fields) {
        fields.allowOnly("context", "id", "cellType", "label", "optional");
        return new ContextDescriptor(fields);
    }

    /**
     * Returns the full name of the context interface.
     *
     * @return name of a Java interface, which does not have to be on the class path
     */
    public String getContext() {
        return context;
    }

    /**
     * Returns the ID of the context.
     *
     * @return for a provided context, the ID the plugin registers it with; for a required one, the name the plugin uses
     * for the connection
     */
    public String getId() {
        return id;
    }

    /**
     * Returns the full name of the cell or data type of the context.
     *
     * @return name of a Java class, or empty if the context has no such type or it does not matter
     */
    public Optional<String> getCellType() {
        return Optional.ofNullable(cellType);
    }

    /**
     * Returns the name of the context for users.
     *
     * @return label, or empty if there is none
     */
    public Optional<String> getLabel() {
        return Optional.ofNullable(label);
    }

    /**
     * Tells whether the plugin works without this context.
     *
     * @return true if a required context can be missing; always false for a provided one
     */
    public boolean isOptional() {
        return optional;
    }

    @Override
    public String toString() {
        return context + " (" + id + ")";
    }
}
