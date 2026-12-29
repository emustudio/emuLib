/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application.debugging;

import net.jcip.annotations.Immutable;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;
import java.util.regex.Pattern;

/**
 * A named value or function which expressions can use, e.g. a register or a read from memory.
 * <p>
 * The name is a short word made of lower-case letters, digits and underscores, which begins with a letter: {@code hl},
 * {@code mem}, {@code int_mode}. Do not use names like {@code ah} for hexadecimal numbers; numbers always begin with a
 * digit.
 * <p>
 * The code of a symbol must be fast, must not change the state of the computer, and must be safe to call from any thread,
 * also while the CPU is running. The value can be out of date then. If instructions are recorded, all number values are
 * read after every instruction, therefore reading of a number does not allocate anything.
 *
 * @param <T> Java type of the result
 */
@Immutable
public final class Symbol<T> {
    private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9_]*");
    private static final Arguments NO_ARGUMENTS = new Arguments() {
        @Override
        public long number(int index) {
            throw new IndexOutOfBoundsException("The symbol has no parameters");
        }

        @Override
        public String text(int index) {
            throw new IndexOutOfBoundsException("The symbol has no parameters");
        }
    };

    private final String name;
    private final String description;
    private final ValueType<T> type;
    private final List<ValueType<?>> parameters;
    private final boolean function;
    private final ToLongFunction<Arguments> numberCode;
    private final Function<Arguments, String> textCode;

    private Symbol(String name, String description, ValueType<T> type, List<ValueType<?>> parameters, boolean function,
                   ToLongFunction<Arguments> numberCode, Function<Arguments, String> textCode) {
        if (!NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("Invalid symbol name '" + name + "'; it must match " + NAME.pattern());
        }
        this.name = name;
        this.description = Objects.requireNonNull(description);
        this.type = Objects.requireNonNull(type);
        this.parameters = List.copyOf(parameters);
        this.function = function;
        this.numberCode = numberCode;
        this.textCode = textCode;
    }

    /**
     * Creates a number value, e.g. a register.
     *
     * @param name        name
     * @param description description for the user
     * @param type        type of the value
     * @param value       returns the current value; bits which do not fit into the type are dropped
     * @return symbol
     * @throws IllegalArgumentException if the name is not valid
     */
    public static Symbol<Long> value(String name, String description, ValueType<Long> type, LongSupplier value) {
        Objects.requireNonNull(value);
        return new Symbol<>(name, description, type, List.of(), false, arguments -> value.getAsLong(), null);
    }

    /**
     * Creates a text value.
     *
     * @param name        name
     * @param description description for the user
     * @param type        {@link ValueType#TEXT}
     * @param value       returns the current value
     * @return symbol
     * @throws IllegalArgumentException if the name is not valid
     */
    public static Symbol<String> value(String name, String description, ValueType<String> type, Supplier<String> value) {
        Objects.requireNonNull(value);
        return new Symbol<>(name, description, type, List.of(), false, null, arguments -> value.get());
    }

    /**
     * Creates a function which returns a number, e.g.
     * <pre>{@code
     * Symbol.function("mem", "Byte at address", ValueType.number(8), List.of(ValueType.number(16)),
     *     args -> memory.peek((int) args.number(0)))
     * }</pre>
     *
     * @param name        name
     * @param description description for the user
     * @param type        type of the result
     * @param parameters  types of parameters
     * @param code        computes the result; bits which do not fit into the type are dropped
     * @return symbol
     * @throws IllegalArgumentException if the name is not valid
     */
    public static Symbol<Long> function(String name, String description, ValueType<Long> type,
                                        List<ValueType<?>> parameters, ToLongFunction<Arguments> code) {
        return new Symbol<>(name, description, type, parameters, true, Objects.requireNonNull(code), null);
    }

    /**
     * Creates a function which returns a text.
     *
     * @param name        name
     * @param description description for the user
     * @param type        {@link ValueType#TEXT}
     * @param parameters  types of parameters
     * @param code        computes the result
     * @return symbol
     * @throws IllegalArgumentException if the name is not valid
     */
    public static Symbol<String> function(String name, String description, ValueType<String> type,
                                          List<ValueType<?>> parameters, Function<Arguments, String> code) {
        return new Symbol<>(name, description, type, parameters, true, null, Objects.requireNonNull(code));
    }

    /**
     * Returns the name.
     *
     * @return name
     */
    public String getName() {
        return name;
    }

    /**
     * Returns the description for the user.
     *
     * @return description
     */
    public String getDescription() {
        return description;
    }

    /**
     * Returns the type of the result.
     *
     * @return type
     */
    public ValueType<T> getType() {
        return type;
    }

    /**
     * Returns the types of parameters.
     *
     * @return unmodifiable list; empty for values
     */
    public List<ValueType<?>> getParameters() {
        return parameters;
    }

    /**
     * Tells whether the symbol is a function. Only values are recorded with instructions.
     *
     * @return true for a function, false for a value
     */
    public boolean isFunction() {
        return function;
    }

    /**
     * Reads a number value. It does not allocate anything.
     *
     * @return current value, as {@link ValueType#truncate(long)} returns it
     * @throws IllegalStateException if the result is not a number
     */
    public long getNumber() {
        return getNumber(NO_ARGUMENTS);
    }

    /**
     * Computes a number. emuStudio calls it while it evaluates an expression.
     *
     * @param arguments arguments of the function
     * @return result, as {@link ValueType#truncate(long)} returns it
     * @throws IllegalStateException if the result is not a number
     */
    public long getNumber(Arguments arguments) {
        if (numberCode == null) {
            throw new IllegalStateException("Symbol '" + name + "' is not a number");
        }
        return type.truncate(numberCode.applyAsLong(arguments));
    }

    /**
     * Reads a text value.
     *
     * @return current value
     * @throws IllegalStateException if the result is not a text
     */
    public String getText() {
        return getText(NO_ARGUMENTS);
    }

    /**
     * Computes a text. emuStudio calls it while it evaluates an expression.
     *
     * @param arguments arguments of the function
     * @return result
     * @throws IllegalStateException if the result is not a text
     */
    public String getText(Arguments arguments) {
        if (textCode == null) {
            throw new IllegalStateException("Symbol '" + name + "' is not a text");
        }
        return textCode.apply(arguments);
    }

    @Override
    public String toString() {
        return name + (function ? parameters : "") + ": " + type;
    }

    /**
     * Arguments of a function. Their number and types are the same as the parameters of the symbol.
     */
    public interface Arguments {

        /**
         * Returns a number.
         *
         * @param index index of the argument, from 0
         * @return number, as {@link ValueType#truncate(long)} of the parameter returns it
         */
        long number(int index);

        /**
         * Returns a text.
         *
         * @param index index of the argument, from 0
         * @return text
         */
        String text(int index);
    }
}
