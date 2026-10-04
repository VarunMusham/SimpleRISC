# User guide – lectures and labs

## Screen tour

![Machine code view](img/machine-code.png)

1. **Toolbar / menus** – *Run* (F5, becomes *Pause*), *Step* (F7), *Back* (Shift+F7), *Step over* (F8),
   *Step out* (Shift+F8), *Reset* (Ctrl+R), **Speed** for animated runs, **A− / A+** font size.
2. **Editor** (left) – the program is assembled while you type. Red wavy underlines and gutter
   triangles mark errors (hover for the message). Click the gutter to set a **breakpoint**; the blue
   arrow is the next instruction to execute. Hover over an instruction for a one-line description.
3. **Tabs** (right) – *Registers*, *Machine code*, *Memory*, *Call stack*, *Statistics*.
4. **Stage panel** (middle) – what each of the five processor stages did for the instruction that
   just executed, with the real numbers. Stages not used by the instruction are greyed out. *Next:* shows
   the instruction you are about to execute – ask students to predict the outcome first.
5. **Output / Problems / Execution trace** (bottom) – `.print` output, assembler errors (click one to
   jump to the line), and a log of executed instructions (double-click a row to jump to its line;
   *Export CSV…* saves it).

Useful details: registers changed by the last action are highlighted; double-click a register value to
overwrite it (accepts decimal, `0x…`, `0b…`); the *Show as* box switches all number displays between
signed, unsigned, hex and binary; the *Memory* tab lets you watch any address.

## Debugging controls

| Control | Use it to… |
|---|---|
| **Step** | execute one instruction and read the stage panel |
| **Back** | undo the last instruction (up to 200,000). State, memory, flags, output and call stack all go back |
| **Step over** | run a whole `call` in one go; on other instructions it is the same as *Step* |
| **Step out** | run until the current function returns |
| **Run to cursor** (Ctrl+F8) | run until the line with the text cursor |
| **Breakpoints** (gutter click, F9) | stop *Run* before an instruction; also stops *Step over/out* |
| **Run** at a slow *Speed* | animate the program (1–10 instructions per second) |
| **Run** at *Fast* | finish quickly; a run is stopped after 1,000,000 instructions (Settings) so an endless loop cannot hang the program |

## Lecture ideas (all from the *Examples* menu)

| Topic | Example | Suggested demo |
|---|---|---|
| Fetch–decode–execute | 01 Arithmetic | Step slowly; before each step ask "what will r4 be?". Show the stage panel and the *Machine code* tab (the word fetched in stage 1 is the one in the table). |
| Instruction encoding | 02 Constants | Why can't `mov r4, 0xFFFF` be assembled? Open the *Machine code* tab: 16-bit immediate field, the `mod` bits for `u` / `h`. Build `0x12345678` with `movh` + `movu` + `or`. |
| Loops and flags | 03 Loop, 04 Conditionals | Watch `E` / `GT` after each `cmp`; set a breakpoint on `.loop` and press F5 repeatedly. Show that "less than" is `cmp` with swapped operands + `bgt`. |
| Memory | 05 Array sum | Memory tab: elements 4 bytes apart, little-endian byte column. Change `st r1, 4[r0]` to `st r1, 5[r0]` – the alignment error explains why. |
| Functions | 06 Function call | *Step over* a `call`, then repeat with *Step* and *Step out*. Watch `ra`. |
| Recursion and the stack | 07 Factorial | Run to the base case; *Call stack* tab shows 5 active calls, *Memory* tab the stack frames and `sp` marker. Press *Back* to unwind. |
| Shifts and logic | 10 Bit tricks | `lsr` vs `asr` on a negative number; `not`; popcount loop. |
| Algorithms | 08, 09, 11, 12 | Fibonacci, GCD, bubble sort, primality; use the *Statistics* tab to compare instruction counts for different inputs (step past the `mov r0, …` that sets the input, double-click `r0` to try another value, then continue). |
| Reading a bug | 13 Clobbered return address | The program never ends. Students single-step, watch `ra` and the call stack, and find the missing save/restore of `ra`. |
| Projector | any | **View → Theme: High contrast (projector)** and Ctrl+= for bigger text. |

## Lab ideas

* **Predict then check.** Give a 10-line program; students write the final register values, then confirm with *Run*.
* **Fix the bug.** Hand out programs with an assembler error, a divide by zero, an unaligned `ld`, an endless loop,
  a clobbered `ra`. The error messages are written to teach: they say what is wrong and what to try.
* **Write and test.** Students write `max`, `abs`, `strlen`-style loops, `gcd`, array reverse… and use
  *Statistics* to count instructions.
* **Auto-checking with the command line.** The CLI prints every `.print` as `R1 = 42` and uses exit codes, so a
  TA script can compare outputs:

  ```sh
  for f in submissions/*.asm; do
      java -jar emuSimpleRisc.jar --cli --max-steps 100000 "$f" > out.txt 2> err.txt
      echo "$f exit=$? $(diff -q out.txt expected.txt > /dev/null && echo PASS || echo FAIL)"
  done
  ```

  `--trace` gives a line per instruction (useful for plagiarism-resistant "show your work" checks), `--listing`
  prints the machine code.

## Error messages you will meet

| Message (shortened) | Meaning |
|---|---|
| *Unknown instruction 'movv'. Did you mean 'mov'?* | typo in the mnemonic |
| *'add' needs 3 operands (add rd, rs1, rs2\|imm) but 2 were given* | wrong operand count |
| *Operands must be separated by commas* | `mov r1 5` |
| *Immediate 70000 is out of range … use the 'u' form* | does not fit the 16-bit field |
| *Label '.lop' is not defined. Did you mean '.loop'?* | typo in a branch target |
| *Misaligned access: 0x… is not a multiple of 4* | `ld`/`st` address (base + offset) not word aligned |
| *Division by zero* | `div`/`mod` with a zero divisor |
| *ret jumped to 0x… which is not the address of an instruction* | `ra` was overwritten – save it on the stack before a nested `call` |
| *Stopped after 1000000 instructions – may be an infinite loop* | the run limit; press Run to continue or fix the loop |
| warning *Read from 0x… which was never written* | `ld` from memory the program never stored to (value is 0) |

## Settings

* **Require word-aligned ld/st addresses** (default on).
* **Stop a run after N instructions** (100,000 / 1,000,000 / 10,000,000).
* **View → Theme** (Light, Dark, High contrast), **Numbers** (signed / unsigned / hex / binary), font size.
  Preferences are remembered between sessions.
