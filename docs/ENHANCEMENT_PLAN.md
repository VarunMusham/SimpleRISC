# SimpleRISC Emulator – Enhancement Plan

> **Status: implemented on branch `dev`** (all items of sections 3.1–3.3 are done, see the notes at the end of
> this file for the few deliberate deviations). Run `./run_tests.sh` for the ~550 automated checks and
> `./build.sh` to build; see `README.md` and `docs/USER_GUIDE.md`.

Goal: make the emulator a good **teaching instrument** for the lecture hall (projector-friendly,
every step explainable) and for the **lab** (students debug their own programs, TAs can
auto-check them).

## 1. What is wrong today (findings from the code review)

| Area | Finding | Why it matters for teaching |
|---|---|---|
| Execution model | The program is *interpreted straight from the source file* using `RandomAccessFile.seek()`. The "PC" is a byte offset into the text file, `RA` holds a file offset, labels map to file offsets. | No real instruction addresses, no way to show PC/RA values that mean anything, cannot step *backwards*, breaks if the editor and disk differ. |
| Global state | Everything is `static` and Swing-aware (`FrontEnd.statuswindow`, `exceptionraised`, `StepRun.callbbeq` …). Backend cannot run without the GUI. | Cannot be unit-tested, cannot be run headless for auto-grading. |
| Semantics bugs | `NOT` is implemented as `~x + 1` (negation). `LSR` is an *arithmetic* shift (same as `ASR`). `DIV`/`MOD` by zero is not handled. `BGT` hash loop iterates over `beq.length`. Hex immediates silently accept embedded spaces (`0x 4 d 4`). Immediates are not range-checked. | Students are taught wrong behaviour. |
| Memory | `HashMap<address,int>` — a store to address 1 and 4 are unrelated cells, no alignment, no byte view; table is capped at 512 rows and unordered. | Cannot demonstrate endianness, alignment, stack growth. |
| Debugging | Step into/over/out are three hand-rolled state machines (`StepRun`, `step_over`, `step_out`) with magic flags. No step-back, no breakpoints UI wired to run, no run-to-cursor, no instruction/cycle counters, no execution trace. | The core of a classroom demo is "step and watch". |
| Visibility | No machine-code view, no 5-stage (IF/OF/EX/MA/RW) explanation, no call stack, no changed-value highlighting, no hex/bin toggle on registers. | These are the concepts the course is trying to teach. |
| Usability | Fixed fonts (unreadable on a projector), no examples, no instruction reference, errors only as text in a log. | Lab friction. |
| Build | NetBeans/Ant only, Java 1.6 target, compiled `.class`/`.jar` files committed, no tests. | Hard to build on lab machines / CI. |

## 2. Approach

Keep the **same assembly language and the same look & feel concept** (editor + registers + memory +
console), but replace the engine underneath with a clean, GUI-independent core and put a new
teaching-oriented UI on top. The old `backend/` + `frontend/` packages are retired on this branch
(they stay available in git history / `main`). The old `Testcases/` are kept and used as regression
tests for the new engine.

```
src/
  Main.java                 launcher (GUI by default, `--cli` for headless)
  simplerisc/core/          NO Swing imports – unit-testable
      Assembler, Program, Instruction, Opcode, Encoding   (source → instructions → 32-bit words)
      Cpu, Memory, Registers, Flags                        (state + single-step with full undo log)
      StepTrace                                            (what each stage did: IF/OF/EX/MA/RW)
      Debugger                                             (breakpoints, step over/out, run-to, call stack)
      Cli                                                  (headless runner, trace output, for TAs)
  simplerisc/ui/            Swing front end built on the core
test/                       self-contained test runner (no external jars) + .asm/.expected pairs
examples/                   annotated teaching programs, also loadable from the UI
docs/                       this plan, ISA reference, user guide
```

## 3. Work items (in implementation order)

### Phase 1 – Core engine (correctness first)
1. **Assembler**: two-pass; labels with or without leading `.`, `label: instr` on one line, `//`, `@`,
   `;`, `/* */` comments, decimal / `0x` / `0b` / negative / char immediates, `sp`/`ra` aliases,
   `u`/`h` modifiers, `[rs]`, `imm[rs]` address forms. Errors carry **line, column and a friendly
   message** ("`mov r1` is missing its second operand"), plus *did-you-mean* for mistyped mnemonics and
   labels. Immediate range is checked (16-bit with sign/zero/high modifiers, 18-bit offsets).
2. **Real PC**: instruction *i* lives at address `4·i`; `call` writes a real return address into `ra`,
   `ret` jumps to it, branches use labels resolved to addresses. Execution starts at `.main` if present
   (same as today) else at address 0.
3. **Binary encoding / disassembly** following the SimpleRISC format (5-bit opcode, I bit, 4-bit
   register fields, 2-bit modifier + 16-bit immediate, 27-bit PC-relative branch offset). Used by the
   machine-code view and verified by an encode→decode round-trip test.
4. **CPU semantics fixed**: logical `LSR`, arithmetic `ASR`, `NOT` = bitwise complement, signed `CMP`
   setting `E`/`GT`, `u`/`h` modifiers, 32-bit wrap-around, divide/mod-by-zero → clean runtime error.
5. **Memory**: sparse, byte-addressed, little-endian, word `ld`/`st`, optional alignment enforcement
   (on by default; lesson: *why* the address must be a multiple of 4), "uninitialised read" warning,
   stack pointer starts at the same value as today (5000) and stack-overflow detection.
6. **Undo log**: every step records `(registers/flags/pc/memory deltas)` → unlimited **step back**.
7. **StepTrace** per instruction: fetched word, decoded fields, operand values, ALU result, memory
   access, write-back, next PC — a data structure the UI renders and the CLI prints.
8. **Run control**: run with instruction cap (infinite-loop protection), breakpoints, step over / out
   (call-depth tracking), run to cursor, halt reasons ("returned from main", "fell off end", "error").
9. **Statistics**: instructions executed, per-opcode histogram, loads/stores, branches taken/not taken.
10. **Tests**: port every file in `Testcases/*.inp/.out`, add encoding, error-message and semantics tests.

### Phase 2 – Teaching UI
1. Editor: line numbers, syntax colouring (mnemonics / registers / labels / numbers / comments),
   **error underline + gutter marker**, click-gutter **breakpoints**, current-instruction arrow,
   auto-scroll to PC.
2. Toolbar & shortcuts: Assemble, Run, **Step (F7)**, **Step Back (Shift+F7)**, Step Over (F8),
   Step Out (Shift+F8), Continue (F9), Run-to-cursor, Reset, Stop; **speed slider** for animated run.
3. **Registers panel**: R0–R15 with `sp`/`ra` names, PC, flags E/GT; dec / hex / bin / signed-unsigned
   toggle; **recently changed registers highlighted**; double-click to edit a value (demos).
4. **Pipeline-stage panel**: IF · OF · EX · MA · RW cards explaining *this* instruction with the real
   values ("EX: ALU add 5 + 3 = 8").
5. **Machine-code view**: address | hex word | binary split into fields | source line; PC row marked.
6. **Memory view**: sorted word table (dec/hex/bin), jump-to-address, stack region with SP marker,
   changed cell highlighted, byte-level (endianness) view.
7. **Call-stack view** (function label, return address) and **statistics** tab.
8. **Console** with clickable errors (jumps to the line) and `.print` output.
9. **Classroom mode**: font-size zoom (Ctrl +/–), light and high-contrast dark theme.
10. **Examples menu** (≈10 annotated programs: arithmetic, loop, factorial/recursion, Fibonacci,
    GCD, array sum, bubble sort, primes, bit tricks, call/ret), **Instruction reference** window,
    File open/save/new, export execution trace as CSV.

### Phase 3 – Packaging & docs
* `build.sh` (plain `javac --release 8`, no IDE required) + `run_tests.sh`, `.gitignore` for build
  output; keep the NetBeans project working (`src/` layout unchanged).
* `docs/ISA.md` (instruction set + encoding table), `docs/USER_GUIDE.md` (lecture & lab suggestions),
  updated `README.md`.

## 4. Explicitly out of scope (could be follow-ups)
* A full graphical datapath/pipeline-hazard simulator (the stage cards are the intended stepping stone).
* Byte / half-word loads, floating point, interrupts, an OS layer.
* Replacing the committed legacy binaries (`emuSimpleRisc.jar`, `dist/`, `emuSimpleRisc/*.class`);
  they are left untouched and can be deleted in a separate clean-up commit.

## 5. Compatibility notes for the reviewer
* Assembly syntax is a **superset** of what existed (labels with `.`, `.main`, `.print`, comments).
* Behaviour changes that are bug fixes: `NOT`, `LSR`, divide-by-zero, alignment, immediate ranges.
  Programs that relied on the old behaviour (e.g. unaligned stores) now get an explanatory error and
  can switch alignment checking off in the *Settings* menu.
* Known odd legacy test: `Testcases/immediate.inp` contains `mov r1, 0x1E 1` (invalid syntax that the
  old tokenizer glued into a number); it is kept but reported as an assembler error, with the
  expected message recorded in the test-suite.

## 6. Implementation notes and deviations (added after implementation)

* **Stage panel** is textual (five cards with the real values), as planned; no graphical datapath.
* **Step over / step out / run to cursor** execute synchronously (no animation); only *Run* is animated by the speed setting.
* **Execution trace**: single steps are logged one by one; after a multi-instruction action (step over, fast run)
  the table shows the last instruction plus a "… N instructions not listed" row. Undo history is kept for the
  last 200,000 instructions.
* **Themes** recolour the content areas (editor, tables, panels); the menu bar and toolbar follow the
  Java look-and-feel of the platform.
* **Breakpoints** are tracked by source line; a breakpoint on a label-only line stops at the next instruction.
  Lines are not renumbered when text is inserted above them.
* **Not done** (listed as out of scope or follow-ups): find/replace in the editor, `.data` / `.word` directives for
  pre-initialised memory (use `st` or edit registers/memory by hand), byte loads/stores, pipeline hazard
  visualisation, deleting the stale legacy binaries (`emuSimpleRisc.jar`, `dist/`, `emuSimpleRisc/*.class`).
* Besides `immediate.inp`, the "stress" programs `Testcases/newtestcases/amrstrong.asm` and `loadstore.asm` also rely on
  spaces inside hex numbers (`0x 00  0A`) and now report a syntax error; the two `Testcases/modified test cases/*.txt`
  files are deliberately broken programs and are reported with precise messages.
