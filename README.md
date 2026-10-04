# SimpleRISC Emulator

An emulator for the **SimpleRISC** instruction set, built for teaching: single-step a program in
the lecture hall, let students debug their own code in the lab, and see *exactly* what the processor
does for every instruction.

![Stepping through a recursive factorial](docs/img/stepping.png)

## What it shows

| View | What students learn from it |
|---|---|
| **Editor** with colouring, red wavy error underlines, breakpoint gutter, current-instruction highlight | assembler syntax, labels, how errors are reported |
| **Stage panel** – Fetch · Decode/Operands · Execute · Memory · Write-back with the *real values* of the instruction just executed | the datapath, what each stage is responsible for |
| **Registers** (changed ones highlighted; signed / unsigned / hex / binary; double-click to edit), flags `E`/`GT`, PC | register file, two's complement, flags |
| **Machine code** – address, 32-bit word, and the instruction split into opcode / I / rd / rs1 / … boxes | instruction encoding and formats |
| **Memory** – sorted words, little-endian bytes, `sp` marker, "just read / written" highlight | memory layout, endianness, alignment, the stack |
| **Call stack** – function, call site, return address, `sp` at call | `call` / `ret`, recursion, saving `ra` |
| **Statistics** – instruction count, loads/stores, branches taken, ideal pipeline cycles, instruction mix | performance reasoning |
| **Step back** (undo any number of instructions), step over / out, run to cursor, breakpoints, adjustable run speed | debugging strategy |

Also: 13 annotated **example programs** (Examples menu), an **instruction reference** (F1), three
themes including a **high-contrast projector theme**, font zoom (Ctrl +/–), execution-trace
export to CSV, and a **command-line runner** for labs and auto-checking.

## Build and run

Requires a JDK (8 or newer). No other dependencies.

```sh
./build.sh                       # Windows: build.bat
java -jar out/emuSimpleRisc.jar  # starts the graphical emulator
```

The NetBeans project (`nbproject/`) still works too (`Main` is the entry point).

### Command line (no GUI)

```sh
java -jar out/emuSimpleRisc.jar --cli [options] program.asm
```

| Option | Effect |
|---|---|
| *(none)* | run the program and print everything it `.print`s |
| `--trace` | one line per executed instruction with its effect |
| `--stages` | the IF/OF/EX/MA/RW explanation for every instruction |
| `--listing` | machine-code listing (address, hex word, binary fields) and exit |
| `--regs`, `--stats` | registers / statistics at the end |
| `--max-steps N` | stop after N instructions (default 1,000,000) |
| `--no-align` | allow `ld`/`st` at addresses that are not multiples of 4 |

Exit status: `0` finished · `1` assembler errors · `2` runtime error · `3` step limit reached · `4` usage/I-O error.
Example auto-check: `java -jar out/emuSimpleRisc.jar --cli student.asm | diff - expected.txt`.

## The language

Same assembly language as the original emulator (a superset): `.label:` definitions, `.main:` as the
entry point, `.print reg`, `//` comments – plus `@`, `;` and `/* */` comments, optional leading dot
on labels, `0b` binary and `'c'` character literals, `u`/`h` immediate modifiers and `imm[reg]` / `[reg]`
addressing. See [docs/ISA.md](docs/ISA.md) for the full instruction set and encoding, and
[docs/USER_GUIDE.md](docs/USER_GUIDE.md) for lecture and lab ideas.

## Tests

```sh
./run_tests.sh
```

Runs ~550 checks without needing JUnit or a display: the old `Testcases/` programs, every bundled
example (with its expected output), assembler diagnostics, binary encoding round-trips, CPU
semantics, step-back correctness (state after every undo is compared with the recorded forward
state), step over/out, breakpoints, and the UI controller.

## Layout

```
src/Main.java              launcher (GUI, or --cli)
src/simplerisc/core/       assembler, encoding, CPU, memory, debugger, CLI   (no Swing)
src/simplerisc/ui/         Swing user interface
src/simplerisc/examples/   example programs (also used as tests)
test/                      test suites + a screenshot tool for UI work
docs/                      enhancement plan, ISA reference, user guide
Testcases/                 original test programs, still used as regression tests
```

## Credits

Original emulator by Nikhil and Tushar (CSE, IIT Delhi). The assembler, execution engine, tests and
user interface were reworked for classroom use; the original sources remain available in the git
history (`main` branch).
