/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application.debugging;

import net.emustudio.emulib.application.annotations.Annotations;

import java.util.List;
import java.util.Map;

/**
 * Debugger, watches and the status panel of the CPU, built from expressions.
 * <p>
 * Plugins {@link #register(Symbol) register} named values and functions, and say with expressions what should be shown.
 * The user can write expressions too, e.g. as watches. emuStudio evaluates them and draws everything, so plugins need no
 * widgets for it. An example of a CPU:
 * <pre>{@code
 * debugging.register(Symbol.value("hl", "HL register pair", ValueType.number(16), () -> engine.hl()));
 * debugging.addDebugColumn("Length", "dec(len())");
 * debugging.addStatusEntry("Registers", "HL", "hl");
 * debugging.addStatusEntry("Registers", "(HL)", "mem(hl)");
 * debugging.addStatusEntry("Flags", "Zero", "(f >> 6) & 1");
 * }</pre>
 *
 * The debugger begins with the {@link #DEFAULT_DEBUG_COLUMNS default columns}. A plugin can add more columns after them, or
 * {@link #clearDebugColumns() remove} them and add its own, for example only some of the default ones and a column of its
 * own between them.
 *
 * <h2>Expressions</h2>
 * An expression reads the state of the computer and never changes it. Spaces do not matter.
 * <pre>
 * expression  = binary [ "?" expression ":" expression ]
 * binary      = unary { operator unary }
 * unary       = [ "+" | "-" | "~" | "!" ] unary | primary
 * primary     = number | character | text | call | "(" expression ")"
 * call        = name [ "(" [ expression { "," expression } ] ")" ]
 * number      = see {@link net.emustudio.emulib.number.Numbers}, e.g. 12, 0x1F, 1Fh, 0b101, 17o
 * character   = 'c'
 * text        = "text"
 * name        = letter { letter | digit | "_" }, see {@link Symbol}; upper and lower case are the same
 * </pre>
 * Operators have the same priority as in C, from the highest one:
 * <pre>
 * *  /  %
 * +  -
 * &lt;&lt;  &gt;&gt;
 * &lt;  &lt;=  &gt;  &gt;=
 * ==  !=
 * &amp;
 * ^
 * |
 * &amp;&amp;
 * ||
 * </pre>
 * <ul>
 *     <li>A token which begins with a digit is a number, others are names: {@code 0FFh} is a number, {@code ffh} is a
 *     name.</li>
 *     <li>Calculations use 64-bit numbers. They are signed if one of the operands is a signed number, see
 *     {@link ValueType#signed(int)}, otherwise unsigned: {@code acc < 0} works for a signed {@code acc}. Division by zero
 *     is an error.</li>
 *     <li>Comparisons, {@code !}, {@code &&} and {@code ||} return 1 or 0; every number except 0 is true.
 *     {@code &&}, {@code ||} and {@code ?:} evaluate only the operands they need.</li>
 *     <li>If a symbol registered by a plugin is a text and a number is needed, the text is read as a signed number:
 *     {@code r(1) > 10} works if registers are texts. An empty text is 0, another text which is not a number is an
 *     error.</li>
 *     <li>{@code ==} and {@code !=} compare numbers, texts, or a text with a number. {@code +} joins texts if one operand
 *     is a text literal or a built-in text, e.g. {@code "r1=" + r(1)}; texts of plugins alone are added as numbers.</li>
 *     <li>If a function wants a number with fewer bits than the argument has, the higher bits are dropped:
 *     {@code mem(hl + 1)} works for {@code hl = 0xFFFF}.</li>
 *     <li>A signed number is shown in decimal digits, another number in hexadecimal digits, as many as the widest used
 *     symbol needs. Use a formatter for another form.</li>
 * </ul>
 *
 * <h2>Built-in symbols</h2>
 * The parameter {@code a} is an address and it is optional. If it is missing, {@code addr} is used.
 * <table>
 *     <caption>Symbols which always exist</caption>
 *     <tr><th>Symbol</th><th>Value</th></tr>
 *     <tr><td>{@code pc}</td><td>address of the next executed instruction</td></tr>
 *     <tr><td>{@code addr}</td><td>address of the row in a debugger column, {@code pc} elsewhere</td></tr>
 *     <tr><td>{@code state}</td><td>run state of the CPU, a text</td></tr>
 *     <tr><td>{@code freq}</td><td>measured frequency of the CPU with its unit, a text</td></tr>
 *     <tr><td>{@code instr(a)}</td><td>text of the instruction</td></tr>
 *     <tr><td>{@code opcode(a)}</td><td>all bytes of the instruction, a text</td></tr>
 *     <tr><td>{@code len(a)}</td><td>length of the instruction in memory cells</td></tr>
 *     <tr><td>{@code next(a)}</td><td>address of the following instruction in memory</td></tr>
 *     <tr><td>{@code label(a)}</td><td>text of the labels at the address, see {@link Annotations}</td></tr>
 *     <tr><td>{@code comment(a)}</td><td>text of the comments at the address</td></tr>
 *     <tr><td>{@code hex(x, bits)}</td><td>hexadecimal digits of a number</td></tr>
 *     <tr><td>{@code dec(x)}</td><td>decimal number</td></tr>
 *     <tr><td>{@code sdec(x, bits)}</td><td>decimal number read as signed, with {@code bits} bits</td></tr>
 *     <tr><td>{@code oct(x, bits)}</td><td>octal digits of a number</td></tr>
 *     <tr><td>{@code bin(x, bits)}</td><td>binary digits of a number</td></tr>
 *     <tr><td>{@code chr(x)}</td><td>character with the given code</td></tr>
 *     <tr><td>{@code flt(x, bits)}</td><td>floating-point number with 32 or 64 bits</td></tr>
 * </table>
 * The formatters return a text in the same form as {@link net.emustudio.emulib.number.Numbers}. Their parameter
 * {@code bits} is optional; the width of the widest used symbol is used if it is missing.
 * <p>
 * If a plugin registers {@code mem(address)} which returns a byte, the application adds functions which read bigger numbers:
 * {@code mem16} and {@code mem32} in little endian, {@code mem16be} and {@code mem32be} in big endian. A plugin can
 * register its own function with such a name.
 *
 * <h2>When values are shown</h2>
 * While the CPU is running, the debugger and the watches are not updated. Status entries which use only {@code state} and
 * {@code freq} are refreshed about twice a second, others are blank. Everything is updated after the CPU stops.
 */
public interface Debugging {

    /**
     * Columns which the debugger has before plugins change them, in this order. Each entry is the title and the expression
     * of a column: the address, labels, text of the instruction, its bytes, and comments.
     */
    List<Map.Entry<String, String>> DEFAULT_DEBUG_COLUMNS = List.of(
            Map.entry("Address", "hex(addr)"),
            Map.entry("Label", "label()"),
            Map.entry("Instruction", "instr()"),
            Map.entry("Opcode", "opcode()"),
            Map.entry("Comment", "comment()")
    );

    /**
     * Adds a value or a function which all expressions can use. Plugins call it only in
     * {@link net.emustudio.emulib.plugin.Plugin#initialize()}.
     *
     * @param symbol symbol
     * @throws IllegalArgumentException if the name is already used by a built-in symbol or by a symbol of any plugin
     * @throws IllegalStateException    if plugins are already initialized
     */
    void register(Symbol<?> symbol);

    /**
     * Removes all columns of the debugger, also the {@link #DEFAULT_DEBUG_COLUMNS default ones}. Plugins call it only in
     * {@link net.emustudio.emulib.plugin.Plugin#initialize()}, before they add their own columns.
     *
     * @throws IllegalStateException if plugins are already initialized
     */
    void clearDebugColumns();

    /**
     * Adds a column to the debugger, after the existing ones. Plugins call it only in
     * {@link net.emustudio.emulib.plugin.Plugin#initialize()}.
     * <p>
     * The expression is compiled after all plugins are initialized, so it can use symbols of every plugin. If it is not
     * valid, the column shows the error.
     *
     * @param title      title of the column
     * @param expression evaluated for each row, with {@code addr} set to the address of the row
     * @throws IllegalStateException if plugins are already initialized
     */
    void addDebugColumn(String title, String expression);

    /**
     * Adds a value to the status panel of the CPU. Plugins call it only in
     * {@link net.emustudio.emulib.plugin.Plugin#initialize()}.
     * <p>
     * The expression is compiled after all plugins are initialized, so it can use symbols of every plugin. If it is not
     * valid, the panel shows the error.
     *
     * @param group      title of the group; entries with the same group are shown together
     * @param label      label of the value
     * @param expression expression
     * @throws IllegalStateException if plugins are already initialized
     */
    void addStatusEntry(String group, String label, String expression);

    /**
     * Compiles an expression, so that the plugin can evaluate it many times. The expression can use symbols which are
     * registered at the time of the call.
     *
     * @param expression expression
     * @return compiled expression
     * @throws ExpressionException if the expression is not valid
     */
    Expression compile(String expression) throws ExpressionException;
}
