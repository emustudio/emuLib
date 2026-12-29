# emuLib 13 philosophy

Java 11. No compatibility layer for the 12.x API.

emuLib defines APIs and helpers; emuStudio implements everything in `application` and `ui`. For those two packages, the
behaviour described here is the contract which emuStudio has to fulfil. emuLib contains only the interfaces.

Principles:
- Plugins talk to each other only through contexts, and only if they are connected in the schema.
- Connections do not change while a computer is open.
- The main plugin interfaces (`Compiler`, `CPU`, `Memory`, `Device`) are called only by emuStudio.
- Only the user starts a compilation and chooses where the program is loaded.
- Settings need a restart. What can change at runtime belongs to the window of the plugin.
- Plugins do not use a GUI toolkit.

See also [architecture.adoc](architecture.adoc) for threads and automation, and [plugins.adoc](plugins.adoc) for complete
examples of plugins.

## 1. Packages

| Package `net.emustudio.emulib.*` | Content |
|---|---|
| `plugin` | `Plugin`, `AbstractPlugin`, `Context`, `PluginDescriptor`, `PluginSetting`, `ContextDescriptor`, `PluginInitializationException` |
| `plugin.compiler` (+ `.antlr`), `plugin.cpu`, `plugin.memory`, `plugin.device` | plugin types, their contexts and base classes |
| `application` | `ApplicationApi`, `MachineControl`, `RunStateListener`, `Console`, `PluginSettings`, `RunMode` |
| `application.plugins` | `ContextPool`, `ContextNotFoundException`, `AmbiguousContextException` |
| `application.annotations` | `Annotations`, `Annotation`, `AnnotationListener` |
| `application.debugging` | `Debugging`, `Symbol`, `ValueType`, `Expression`, `ExpressionException` |
| `ui` | toolkit-neutral widgets, `GUI`, `Dialogs`, `Key`, `KeyEvent` |
| `io` (+ `.audio`, `.recording`, `.cpmfs`) | file formats, audio, recording, CP/M disk images |
| `number` | `Numbers`, `Bits` |
| `emulation` | `CpuClock`, `PassedCyclesListener`, `Sleep`, `ReadWriteLockSupport`, `Unchecked` |

Dependencies:
- provided by emuStudio as shared libraries: snakeyaml-engine, jcodec, slf4j-api, antlr4-runtime
- slf4j, ANTLR and jcip-annotations are compile-only in emuLib

## 2. Descriptor: `META-INF/emustudio/plugin.yaml`

```yaml
type: device                      # compiler | cpu | memory | device
pluginClass: net.emustudio.plugins.device.mits88sio.DeviceImpl
title: MITS 88-SIO
version: 2.0.0
description: Serial interface board     # optional, as are the next two
documentationUrl: https://www.emustudio.net/...
copyright: (c) ...
category: communication           # required for devices, forbidden for others

provides:
  - context: net.emustudio.emulib.plugin.device.DeviceContext
    id: port-a                    # default: "default"
    cellType: java.lang.Byte      # optional
    label: Serial port            # optional
requires:
  - context: net.emustudio.plugins.cpu.intel8080.api.Context8080
    optional: false

settings:
  - name: input_files
    label: Input files
    description: Read at each reset  # optional
    type: list
    itemType: file                # required for lists, forbidden for others
    extensions: [txt]             # files only, without a leading dot
    itemLabels: [Port 1, Port 2]  # lists only, optional
    default: ["-"]
```

- Categories: `bus`, `cpu`, `storage`, `communication`, `display`, `sound`, `input`, `other`.
- Setting types: `string`, `integer` (64-bit), `float`, `boolean`, `file`, `directory`, `local_date`, `local_time`, `local_date_time`, `offset_date_time`, `key` (text of `Key.Code`, set by pressing the key), and `list`. Each may have `default` and `choices`.
- Keep the `label` of a setting short. Allowed values, defaults and conditions belong to its `description`, which the Settings dialog shows in gray below the label.
- In a `list`, `choices` and `extensions` apply to each item and `default` is a list.
- `itemLabels` name positions of a `list`, such as disk drives. The Settings dialog shows a row for each label. A cleared item before a set one is stored as an empty text or path, `false` or `0`; the plugin handles it as a missing item. Lists with `choices`, dates or times cannot have it.
- Integers can have `min` and `max`, which apply to `choices` too, and `format: hex` for ports and addresses. The user can write numbers in every format of `Numbers`; the format tells only how they are shown.
- `section: Connection with CPU` puts settings of the same section together, with a button which sets their defaults.
- `presets` fill in other settings when the user selects a choice, e.g. ports of a known machine: `presets: {spectrum: {select_port: 0xFFFD}}`. They are checked like defaults. The user can still change the values.
- An entry in `requires` takes the same keys as one in `provides`, plus `optional` (default `false`).
- The descriptor is strict: an unknown key, a duplicate context with the same ID, or a duplicate setting is an error. The message names the file, the key and the reason.
- A version which looks like a number must be quoted: `"2.0"`.
- `"-"` for the console is a convention among plugins. emuLib gives it no meaning.
- `PluginDescriptor.forClass(Class<?>)` parses and validates it; `fromJar(Path)` does so without loading the plugin.

## 3. Lifecycle

```java
interface Plugin {
    PluginDescriptor getDescriptor();
    boolean isAutomationSupported();          // no default: the author must decide
    void initialize() throws PluginInitializationException;
    void reset();
    void destroy();
}
// constructor: (long pluginId, ApplicationApi applicationApi, PluginSettings settings)
```

1. Constructors run; plugins register contexts here and only here.
2. `initialize()` in the order compiler, memory, CPU, devices. Plugins look up contexts and register debugging symbols here.
3. Run, `reset()`, ...
4. `destroy()`, once, even if `initialize()` failed.

Automation is refused if any plugin returns `false` from `isAutomationSupported()`.

## 4. ApplicationApi

One instance per plugin, so no method takes a plugin ID. A plugin must not give it to another plugin.

```java
interface ApplicationApi {
    RunMode getRunMode();
    ContextPool getContextPool();
    MachineControl getMachineControl();
    Annotations getAnnotations();
    Console getConsole();
    Debugging getDebugging();
    GUI getGUI();
    Dialogs getDialogs();
}
enum RunMode { GUI, CLI, GUI_AUTO, CLI_AUTO; boolean isGui(); boolean isAutomation(); }
```

### ContextPool

```java
<T extends Context> void register(Class<T> type, T context);
<T extends Context> void register(Class<T> type, String id, T context);
<T extends Context> Optional<T> get(Class<T> type) throws AmbiguousContextException;
<T extends Context> Optional<T> get(Class<T> type, String id) throws AmbiguousContextException;
<T extends Context> T getOrThrow(Class<T> type) throws ContextNotFoundException, AmbiguousContextException;
<T extends Context> T getOrThrow(Class<T> type, String id) throws ContextNotFoundException, AmbiguousContextException;
```

- A connection has an ID at each end, `default` unless set in the schema editor. `get(type, id)` follows the connections with `id` at the caller's end and looks for `type` under the ID at the other end.
- Only if no connection has `id` at the caller's end, it looks for `type` under `id` in all connected plugins.
- `type` is the interface under which the context was registered, not its super-interface.
- `register` accepts only what the descriptor lists in `provides`, else `IllegalArgumentException`. After the constructor, or for a duplicate: `IllegalStateException`.
- Both exceptions of lookups are checked and extend `PluginInitializationException`, so `initialize()` can let them through.

### PluginSettings

Mutable view; typed `get...` return Optional of the stored value, `set` accepts declared keys only and validates, `remove` deletes the key.
- An undeclared name or a wrong type is an `IllegalArgumentException`.
- `get...` never returns the declared default. emuStudio writes declared defaults when a plugin is placed in a schema and when the Settings dialog is saved.
- One generated Settings dialog. Besides the settings of the plugin, it has two options for the window of each device and memory: "always on top", which can be changed also in the window, and "show at startup". emuStudio keeps them; the plugin does not know about them. Changes made by the user need a restart; the plugin sees its own changes at once.
- In automation, writes are not saved.

### MachineControl

```java
RunState getRunState();
void addRunStateListener(RunStateListener listener);
void removeRunStateListener(RunStateListener listener);
CompletableFuture<Void> start();
CompletableFuture<Void> pause();
CompletableFuture<Void> step();
CompletableFuture<Void> stop();
CompletableFuture<Void> reset();
CompletableFuture<Void> resetCpu(int address);
CompletableFuture<Void> resetDevices();
```

- emuStudio owns the emulation thread. Commands of the user and of all plugins go through one queue, in order.
- `start()` completes when the CPU begins to run, not when it stops.
- A command which is impossible in the current state fails with `IllegalStateException`.
- Cancelling the future does not cancel the command.
- The emulation thread must not wait for a command: it would wait for itself.

### Annotations

```java
interface Annotations {
    enum Kind { LABEL, COMMENT, SOURCE, BREAKPOINT }

    Annotation add(int start, int end, Kind kind, String text);
    Annotation add(int start, int end, Kind kind, String text, SourceCodePosition source);
    void remove(Annotation annotation);              // own only, else IllegalStateException
    void removeAll();                                // own only

    boolean contains(int address, Kind kind);        // hot path
    List<Annotation> get(int address);
    List<Annotation> get(int start, int end);
    OptionalInt getColor(Annotation annotation);     // 0xRRGGBB, as emuStudio marks it

    void addListener(AnnotationListener listener);
    void removeListener(AnnotationListener listener);
}
interface AnnotationListener { void added(Annotation annotation); void removed(Annotation annotation); }
```

- `Annotation` is immutable: owner (plugin ID, or empty for the user), start, end (exclusive), kind, text, optional source position. An edit is a removal and an addition.
- Addresses are the ones the CPU sees, regardless of banking.
- **Performance contract of `contains`:** constant time, no locks, no allocation, callable per instruction from the emulation thread, sees a change immediately. It never throws; outside the memory it returns `false`.
- `get(...)` is for the debugger and editor, not for per-instruction use.
- Users add, edit and delete `COMMENT` and `BREAKPOINT`. `LABEL` and `SOURCE` come from compilers. Plugins remove only their own; emuStudio may erase all.

### Debugging

```java
interface Debugging {
    void register(Symbol<?> symbol);                                  // these three in initialize() only,
    void addDebugColumn(String title, String expression);             // else IllegalStateException
    void addStatusEntry(String group, String label, String expression);
    Expression compile(String expression) throws ExpressionException;
}
interface Expression { String evaluate(); }                           // read-only, never throws

Symbol.value("hl", "HL register pair", ValueType.number(16), () -> engine.hl());
Symbol.function("mem", "Byte at address", ValueType.number(8), List.of(ValueType.number(16)), args -> ...);
```

Built-ins: `pc`, `addr`, `state`, `freq`, `instr(a)`, `opcode(a)`, `len(a)`, `next(a)`, `label(a)`, `comment(a)`, formatters `hex`, `dec`, `sdec`, `bin`, `chr`, `flt`.
- `a` defaults to `addr`: the row's address in a debug column, `pc` elsewhere.
- Values are numbers (`ValueType.number(bits)`, `ValueType.signed(bits)`) or texts (`ValueType.TEXT`). Number suppliers are `LongSupplier`: fast, no allocation, no side effects.
- Names: `[a-z][a-z0-9_]*`, short; lookup ignores case. Duplicates are rejected.
- Operators as in C including `?:`, on 64-bit numbers, which are unsigned unless an operand is signed; literals use `Numbers` syntax, `'c'`, `"text"`.
- A text of a plugin is read as a signed decimal number where a number is needed, so `r(1) > 10` works if registers are texts.
- If `mem(address)` returns a byte, emuStudio adds `mem16`, `mem16be`, `mem32` and `mem32be`, unless a plugin has registered them.
- Columns and status entries are compiled after all plugins are initialized, so they can use symbols of any plugin. An invalid expression shows its error in place of the value.
- `evaluate()` works while running, from any thread; the value may be stale. An error becomes the text.
- While running: debugger and watches are not updated; status entries using only `state` and `freq` refresh about twice a second; other status entries are blank.

### Console

```java
interface Console { InputStream in(); OutputStream out(); }
```

- Available in `GUI_AUTO` and `CLI_AUTO`; otherwise `getConsole()` throws `IllegalStateException`.
- **Input is copied to every plugin**: each plugin's `in()` delivers all input from its beginning, no matter when the plugin first reads. Output of all plugins goes to the same stream; each write stays in one piece.
- Do not wait for input on the emulation thread.

## 5. Compiler

```java
interface Compiler extends Plugin {
    boolean compile(Path source, Path output);          // extension of output selects the format
    List<FileType> getSourceFileTypes();
    List<FileType> getOutputFileTypes();
    LexicalAnalyzer createLexer();
    void addCompilerListener(CompilerListener listener);     // onStart, onMessage, onFinish
    void removeCompilerListener(CompilerListener listener);
}
interface CompilerContext<P> extends Context {
    Optional<CompiledProgram<P>> getCompiledProgram();
    void addProgramLoader(String label, ProgramLoader<P> loader);
    void removeProgramLoader(ProgramLoader<P> loader);
    Map<ProgramLoader<P>, String> getProgramLoaders();       // for emuStudio
}
interface ProgramLoader<P> { boolean canLoad(CompiledProgram<P> program); void load(CompiledProgram<P> program) throws IOException; }
```

- `AbstractCompiler` implements everything around the compilation; a compiler implements `compileInternal(source, output)`. `DefaultCompilerContext` holds the program and its loaders.
- `CompiledProgram<P>`: `{P payload, Path outputFile, OptionalInt entryPoint}`. Standard payload: `ByteCode`, a list of (address, bytes); where blocks overlap, the later one wins.
- After a successful compilation, emuStudio shows one button per loader whose `canLoad` returns `true`, named "Load to" plus its label. Plugins cannot trigger compilation.
- Loading never resets and may overlap earlier programs.
- After success the compiler replaces its program and annotations; after failure it removes both.
- An unexpected exception in a compiler becomes an error message.
- After a memory plugin loaded a program, the next reset starts the CPU at its `entryPoint`.
- `TokenType` enum, including `INCLUDE_PATH`; the editor opens such tokens relative to the edited file.
- `AntlrLexer(Lexer, Map<Integer, TokenType>)`; `SyntaxErrorListener` reports every ANTLR syntax error as a `CompilerMessage` with `SourceCodePosition(file, line, column)`. Lines start at 1, columns at 0.

## 6. CPU

```java
interface CPU extends Plugin {
    RunState run();                       // blocks, emulation thread
    RunState step();
    void pause();                         // any thread, returns at once
    void stop();                          // any thread, returns at once
    void reset(int address);
    void setInstructionLocation(int address);     // only while not running
    int getAddressSpaceSize();
    boolean isBreakpointSupported();
    void setTargetFrequencyKHz(double kHz);       // immediate, saved
    void setStepObserver(StepObserver observer);  // see 6a
}
interface CPUContext extends Context {
    RunState getRunState();
    int getInstructionLocation();
    Decoder getDecoder();
    double getTargetFrequencyKHz();       // NaN: the CPU does not support frequency; infinity: unlimited
    double getMeasuredFrequencyKHz();     // NaN: unknown
    boolean isPassedCyclesSupported();
    void add/removeCPUListener(CPUListener listener);              // runStateChanged, internalStateChanged
    void add/removePassedCyclesListener(PassedCyclesListener listener);
}
interface Decoder { DecodedInstruction decode(int address) throws InvalidInstructionException; }
// DecodedInstruction: address, length, text, opcode
```

- `AbstractCPU` owns the clock and the run loop. A CPU implements `stepInternal()` and may override `runInternal()` for batch execution; there it asks `canContinue(pc)` between instructions.
- `run()` and `step()` do something only in the state `STATE_STOPPED_BREAK`.
- `whileStopped(supplier)` lets a CPU's own context change state safely while stopped. While running it throws `IllegalStateException`.
- `IndexOutOfBoundsException` from an instruction stops the CPU with `STATE_STOPPED_ADDR_FALLOUT`, any other exception with `STATE_STOPPED_BAD_INSTR`.
- A decoder has no side effects: it reads memory with `peek`.
- Interrupts belong to CPU-specific contexts.

Breakpoints: `AbstractCPU` asks `annotations.contains(pc, BREAKPOINT)` before each instruction except the first one after a start. If the program returns to the address where it started, it stops there. The CPU keeps no list of its own.

Frequency:
- A CPU supports frequency by declaring the setting `frequency_khz` (type `float`) in its descriptor.
- `AbstractCPU` starts `CpuClock` from the saved value. If it is missing or invalid, it uses the declared default, then unlimited speed.
- A change applies at once and is saved to the same setting. In automation it applies, but the setting is not written.
- `CpuClock` prefers precision to low load: one core of the host is fully used.

## 6a. Instruction recording

emuLib reports executed instructions; emuStudio stores, saves and shows them.

```java
interface StepObserver {                                         // called on the emulation thread
    void beforeStep(int address);
    void read(int address, Object value);
    void input(String source, int address, Object value);
    void output(String source, int address, Object value);
    void interrupt(String description);
    void afterStep(int nextAddress, long cycles, RunState state);
}
// AbstractCPU, called by CPU plugins from stepInternal(); no effect without an observer
protected final <C> MemoryContext<C> observeReads(MemoryContext<C> memory)     // called from initialize()
protected final void reportInput(String source, int address, Object value)
protected final void reportOutput(String source, int address, Object value)
protected final void reportInterrupt(String description)
```

- `setStepObserver` is for emuStudio only. It can be called from any thread and takes effect between two instructions; `null` ends it. There is one observer at a time.
- `AbstractCPU` calls `beforeStep` and always a matching `afterStep`. `cycles` is 0 if the CPU does not count them.
- While observed, the CPU runs instruction by instruction; `runInternal()` is not used.
- Registers come from the number symbols (`Symbol.value`) of plugins, registered once for debugger, panel and recording.
- Memory writes come from `MemoryListener`; `stepInternal()` must write through the memory context.
- Memory reads come from the memory returned by `observeReads`. A CPU reads data from it, and fetches instructions from the original memory, so that only data are recorded.
- Accepting an interrupt is a step of its own.
- A failing observer is removed and logged; the program goes on.

## 7. Memory

```java
interface Memory extends Plugin { boolean isGuiSupported(); void showGUI(); }
interface MemoryContext<C> extends Context {
    C read(int address);
    C[] read(int address, int count);
    void write(int address, C value);
    void write(int address, C[] values);
    C peek(int address);                  // no side effects
    Class<C> getCellType();
    void addMemoryListener(MemoryListener listener);        // memoryChanged(from, to), both inclusive
    void removeMemoryListener(MemoryListener listener);
}
```

- Out of range: `IndexOutOfBoundsException`. A write of several cells then writes nothing.
- A write to a read-only cell does nothing.
- Switching a bank is a change of memory: listeners are told about the whole switched range.
- `AbstractMemoryContext` keeps the listeners; a memory calls `notifyMemoryChanged`.

## 8. Device

```java
interface Device extends Plugin { boolean isGuiSupported(); void showGUI(); }
interface DeviceContext<T> extends Context {
    Class<T> getDataType();
    boolean canRead();                    // asked once
    boolean canWrite();                   // asked once
    T read(int address);
    void write(int address, T value);
}
```

- Capability missing: `UnsupportedOperationException`.
- Unsupported address: write does nothing, read throws `IllegalArgumentException`.
- A device attaches itself in `initialize()`, through a method of the bus or CPU context, such as `attachDevice(port, context)`. That method belongs to the CPU or bus plugin, not to emuLib.

## 9. GUI

- No Swing or AWT types. emuStudio renders Swing in GUI mode and a full-screen text UI in CLI mode.
- `GUI` makes the roots: `window(title)`, `dialog(title)` and `panel()`. Every other widget is created by its container. The windows of emuStudio itself use the same API.
- `GUI.dialog(title)`: other windows cannot be used while it is open, and `show()` returns after it is closed. In automation, a dialog of a plugin is not opened and `show()` returns at once. `GUI.panel()` belongs to no window; it is for the main window of emuStudio.
- `Window.dock(group)`: open windows of the same group are next to each other and move together, until the user undocks them. Use it for windows which are watched at once, e.g. tapes of an abstract machine.
- Containers: `Window`, `Panel`, `Section`, `Tabs`, `Split`, `Toolbar`.
- Controls: `Label`, `Image`, `Lamp`, `Button`, `Toggle`, `Choice`, `TextField`, `ComboField`, `NumberField`, `Slider`, `Progress`, `TextArea`.
- `Toolbar.slider(...)` is a button which opens a vertical slider, e.g. volume. Use it where a slider in the window would take too much space.
- Data: `Table`, `ListBox` (`multiSelect()` for files to be copied or deleted). A `TableModel` gives columns (`Column.of("Size").length(5).numeric()`) and cells (`Cell.of(text).marks(...)` tints a cell with colors of its annotations, `choices(...)` makes an editable cell a combo box). Edits come to `Table.onEdit(...)`.
- Screens: `TextScreen`, `PixelScreen`.
- `Image` can be a picture of a real device, e.g. a keyboard or a monitor. `button`, `toggle`, `slider`, `lamp`, `textScreen` and `pixelScreen` place an ordinary widget at an `Area` of the picture. The picture itself draws the parts, e.g. a slider in a circle turns like a knob. `Button.pressed(...)` shows keys which the user holds on the real keyboard.
- Interfaces have no default methods: emuStudio implements everything, and a method which only combines others does not belong there. A new special case should be a combination of existing widgets, not a new method.
- A panel can look like the original device: `Panel.colors/margin/gap`, `Lamp.images`, and `toggleButton` with an icon for each state. Use it only for that; other windows follow the theme.
- `PixelScreen` in CLI mode: `UnsupportedOperationException`; check `getRunMode().isGui()`.
- Layout by structure (`row`, `column`, `grid`, `scroll`, `tiles` for equally large places, `stack` for pages in one place, and `grow()` for the widget which takes free space); styles `BOLD`, `MUTED`, `WARNING`, `ERROR`, `HIGHLIGHT`, `MONOSPACE`.
- An `on...` method sets the only callback of its kind, and reports only actions of the user, not changes made by the plugin.
- Texts which are too long for their place are shortened by lists, tables and combo boxes themselves. A `Label` does it only with `shorten()`, meant for names of files.
- `Key` and `KeyEvent` (press and release), delivered only to the focused window or screen. `onFocus(...)` tells when to release held keys. `KeyEvent.isRight()` distinguishes the right Shift, Ctrl and Alt. CLI mode generates the release.
- Widgets may be updated from any thread; drawing is limited to 60 times a second. Callbacks, table models and `showGUI()` run on the UI thread.
- Closing disposes the window. The same `Window` can be shown again with its content; `onClose(...)` for clean-up.
- `GUI_AUTO`: emuStudio calls `showGUI()` on every memory and device whose `isGuiSupported()` is `true`. `CLI_AUTO`: it is not called.
- `Dialogs`: `showInfo`, `showError`, `ask`, `readString`, `readInteger`, `readDouble`, `openFile`, `saveFile`, `chooseDirectory`. In automation messages are logged and questions return empty or `CANCEL`.

## 10. Helpers

- `Numbers`: number parsing and formatting for emuStudio, plugins and generated decoders (64-bit). Input `12`, `12d`, `0x1F`, `1Fh`, `0b101`, `101b`, `17o`, `17q`, sign. It also reverses bits, reads and writes integers in a given byte order, and converts BCD.
- `Numbers.formatOperand(char, Bits)` formats operands for decoders generated by edigen.
- `Bits`: immutable, up to 32 bits.
- `io`: `FileType`, `IntelHEX` (16-bit addresses), `FileLoader` (BIN, HEX, TAP, TZX), `TapeListener`, `SpectrumTape`.
- `io.audio`: `AudioSink`, `SamplePlayer`, `WavRecorder`.
- `io.recording`: `RecordingSession` writes MP4 from raw `0xRRGGBB` pixels and stereo PCM.
- `io.cpmfs`: files on CP/M disk images. The format of a disk comes from outside, because a CP/M disk does not describe itself.
- `CpuClock` slows the CPU down to its target frequency, measures the real one and tells listeners about passed cycles.
- `Sleep.precise(nanos)` never returns early, unless interrupted. It sleeps by milliseconds while more than `SLEEP_PRECISION` is left, then waits busily.
- `SLEEP_PRECISION` is measured once, when `Sleep` or `CpuClock` is loaded: 600 sleeps of 1 ms, at least 0.6 s. For a CPU based on `AbstractCPU` it happens at its creation, not during emulation.
