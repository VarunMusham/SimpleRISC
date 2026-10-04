# SimpleRISC as implemented by this emulator

## Machine model

| | |
|---|---|
| Registers | `r0` … `r15`, 32 bits each. `r14` is also called `sp` (stack pointer, starts at **5000**), `r15` is `ra` (return address, starts at **-1**, the "exit" address). All others start at 0. |
| Flags | `E` (equal) and `GT` (greater than), written only by `cmp` (signed comparison). |
| PC | Byte address of the next instruction. Instruction *i* of the program is at address `4·i`. |
| Code vs data | Instruction memory and data memory are separate address spaces (a Harvard-style simplification): `st` cannot overwrite code. |
| Data memory | Byte-addressed, **little-endian**, sparse. `ld`/`st` move whole 32-bit words and, by default, the address must be a multiple of 4 (Settings → *Require word-aligned ld/st*). Reading a word that was never written returns 0 and raises a warning. Negative addresses are an error. |
| Start | Execution begins at the label `.main` if it exists, otherwise at the first instruction. Code before `.main` (functions) is skipped. |
| End | The program ends when it **falls off the last instruction**, or when `ret` jumps to `-1` (i.e. `main` returns). |

## Assembly syntax

```
.loop:   add r1, r1, 1     // label and instruction may share a line
         cmp r1, 10        ; ; and @ also start comments
         bgt .done         /* block comments too */
         ld  r2, 8[sp]     // offset[register]; the offset may be omitted:  ld r2, [sp]
         b   .loop
.done:   .print r1         // emulator extension: write a register to the console
```

* Labels: `name:` or `.name:` (case-insensitive). In branch operands the leading dot is optional.
* Registers: `r0`–`r15`, `sp`, `ra` (case-insensitive).
* Operands are separated by commas.
* Numbers: decimal, `0x` hex, `0b` binary, `'c'` character, optional sign.
* `operand2` means "a register **or** an immediate".

### Immediates and the `u` / `h` suffixes

An instruction has room for a 16-bit immediate only. Three interpretations exist, chosen by a suffix on
`add sub mul div mod cmp and or not mov`:

| Form | Accepts | Value used |
|---|---|---|
| `mov r1, imm` | −32768 … 32767 | sign-extended to 32 bits |
| `movu r1, imm` | 0 … 65535 | zero-extended |
| `movh r1, imm` | 0 … 65535 (or −32768 … −1) | `imm << 16` (upper half) |

A 32-bit constant is built with two instructions: `movh r1, 0x1234` then `addu r1, r1, 0x5678`
(or `or`). A suffix on a register operand has no effect (the assembler warns).
`ld`/`st` offsets are 18 bits: −131072 … 131071.

## Instructions

| Instruction | Operation |
|---|---|
| `add rd, rs1, operand2` | `rd = rs1 + operand2` |
| `sub rd, rs1, operand2` | `rd = rs1 - operand2` |
| `mul rd, rs1, operand2` | `rd = rs1 * operand2` (low 32 bits) |
| `div rd, rs1, operand2` | `rd = rs1 / operand2` (truncates toward zero). Divisor 0 → runtime error |
| `mod rd, rs1, operand2` | `rd = rs1 % operand2` (sign follows `rs1`). Divisor 0 → runtime error |
| `cmp rs1, operand2` | `E = (rs1 == operand2)`, `GT = (rs1 > operand2)` (signed) |
| `and` / `or rd, rs1, operand2` | bitwise AND / OR |
| `not rd, operand2` | `rd = ~operand2` (every bit flipped) |
| `mov rd, operand2` | `rd = operand2` |
| `lsl rd, rs1, operand2` | logical shift left by `operand2 & 31` |
| `lsr rd, rs1, operand2` | **logical** shift right (zeros enter at the top) |
| `asr rd, rs1, operand2` | **arithmetic** shift right (sign bit copied) |
| `ld rd, imm[rs1]` | `rd = memory[rs1 + imm]` |
| `st rd, imm[rs1]` | `memory[rs1 + imm] = rd` |
| `b label` | `PC = label` |
| `beq label` | if `E`: `PC = label` |
| `bgt label` | if `GT`: `PC = label` |
| `call label` | `ra = PC + 4; PC = label` |
| `ret` | `PC = ra` |
| `nop` | nothing |
| `.print reg` | *(emulator extension)* print `REG = value` on the console |

## Binary encoding

32-bit words, opcode in the top 5 bits.

```
3-address   opcode[31:27] I[26] rd[25:22] rs1[21:18]  rs2[17:14] (unused 13:0)     I = 0
                                                      mod[17:16] imm[15:0]         I = 1
cmp         as above with rd = 0          mov, not    as above with rs1 = 0
ld, st      opcode I=1 rd[25:22] rs1[21:18] imm[17:0]                 (st: rd is the data register)
b beq bgt call   opcode[31:27] offset[26:0]    signed word offset relative to the branch itself
nop, ret    opcode only
.print      opcode(31) rs1[21:18]
```

`mod` bits: `00` default (sign-extended), `01` `u`, `10` `h`.

| add | sub | mul | div | mod | cmp | and | or | not | mov | lsl | lsr | asr | nop | ld | st | beq | bgt | b | call | ret | .print |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 0 | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 9 | 10 | 11 | 12 | 13 | 14 | 15 | 16 | 17 | 18 | 19 | 20 | 31 |

Example: `mov r1, 5` = `01001 1 0001 0000 00 0000000000000101` = `0x4C400005`.
`--listing` (CLI) and the *Machine code* tab show every instruction this way.

## Differences from the original emulator

These are bug fixes or stricter checks; each produces an explanatory message rather than silently
doing something odd.

| Before | Now |
|---|---|
| `not` computed `~x + 1` (negation) | `not` is the bitwise complement |
| `lsr` behaved like `asr` | `lsr` is logical, `asr` arithmetic |
| divide / modulo by zero crashed or gave garbage | runtime error pointing at the instruction |
| `ld`/`st` at any address; each address an independent cell | byte-addressed little-endian memory; word alignment enforced by default (can be switched off) |
| immediates of any size accepted | range checked; the message says which suffix to use |
| `0x 4 d 4` (spaces inside a number) glued into one number | syntax error (`Testcases/immediate.inp` and a few "stress" programs in `Testcases/newtestcases` used this) |
| operands separated by spaces | commas required (the error says so) |
| `PC` and `ra` were byte offsets into the source text | real instruction addresses (`4·index`) |
| step over / step out via hand-written state machines | tracked through the call stack; step back supported |
