package simplerisc.core;

/**
 * Everything that happened while executing one instruction. The raw numbers are stored while the
 * instruction executes; the human-readable explanation of the five stages of the SimpleRISC
 * datapath (Instruction Fetch, Operand Fetch, Execute, Memory access, Register Write-back) is built
 * lazily by the text methods, so fast runs do not pay for it.
 */
public final class StepTrace {
    public enum MemKind { NONE, READ, WRITE }

    /** 1-based number of this instruction in the run. */
    public long index;
    public int pc;
    public int word;
    public Instruction instruction;
    public int nextPc;
    private final Program program;

    // raw values captured during execution
    /** First ALU operand / compare operand / base register value. */
    public int a;
    /** Second ALU operand (after modifier), shift source, ... */
    public int b;
    public int result;
    public boolean isBranch;
    public boolean branchTaken;
    public int regWritten = -1;
    public int regOld, regNew;
    public MemKind memKind = MemKind.NONE;
    public int memAddress, memValue;
    /** Flags before and after this instruction. */
    public boolean flagE0, flagGT0, flagE, flagGT;
    public boolean flagsChanged;
    /** Text written by .print (null if the instruction did not print). */
    public String printed;
    public String warning;
    /** Non-null when the instruction could not be executed (the CPU state is unchanged). */
    public String error;

    StepTrace(Program program) {
        this.program = program;
    }

    public boolean usesMemory() {
        return memKind != MemKind.NONE;
    }

    // ------------------------------------------------------------------ explanation text

    private static String nm(int r) {
        return Instruction.regName(r);
    }

    private static String hex(int v) {
        return Cpu.hex(v);
    }

    private static String addr(int v) {
        return Cpu.addr(v);
    }

    private static String bin5(int v) {
        String s = Integer.toBinaryString(v);
        return "00000".substring(s.length()) + s;
    }

    private String target() {
        return program.describeAddress(instruction.target) + " (" + addr(instruction.target) + ")";
    }

    private String src2Text() {
        Instruction in = instruction;
        if (!in.immediate) {
            return nm(in.rs2) + " = " + b;
        }
        int v = in.effectiveImmediate();
        switch (in.mod) {
            case U:
                return "immediate " + in.imm + " (zero-extended) = " + v;
            case H:
                return "immediate " + in.imm + " << 16 = " + v + " (" + hex(v) + ")";
            default:
                return "immediate " + v + (v < 0 ? " (sign-extended)" : "");
        }
    }

    private String decode() {
        return "Decode " + instruction.mnemonic() + " (opcode " + bin5(instruction.op.code) + ", I="
                + (instruction.immediate ? 1 : 0) + "). ";
    }

    /** Stage 1: Instruction Fetch. */
    public String fetch() {
        return "PC = " + addr(pc) + ": read instruction word " + String.format("0x%08X", word)
                + " from instruction memory; sequential next PC = " + addr(pc + 4);
    }

    /** Stage 2: decode and Operand Fetch (register read). */
    public String operands() {
        Instruction in = instruction;
        switch (in.op) {
            case ADD: case SUB: case MUL: case DIV: case MOD: case AND: case OR: case LSL: case LSR: case ASR:
                return decode() + "Read " + nm(in.rs1) + " = " + a + "; second operand: " + src2Text();
            case MOV: case NOT:
                return decode() + "Source operand: " + src2Text();
            case CMP:
                return "Decode cmp. Read " + nm(in.rs1) + " = " + a + "; second operand: " + src2Text();
            case LD:
                return decode() + "Base " + nm(in.rs1) + " = " + a + ", offset " + in.effectiveImmediate();
            case ST:
                return decode() + "Base " + nm(in.rs1) + " = " + a + ", offset " + in.effectiveImmediate()
                        + ", data " + nm(in.rd) + " = " + memValue;
            case B:
                return "Decode b. No condition to check.";
            case BEQ: case BGT:
                return "Decode " + in.mnemonic() + ". Read flags: E = " + (flagE0 ? 1 : 0) + ", GT = " + (flagGT0 ? 1 : 0);
            case CALL:
                return "Decode call. Target = " + addr(in.target) + " (" + program.describeAddress(in.target) + ")";
            case RET:
                return "Decode ret. Read ra = " + (a == Cpu.HALT_ADDRESS ? "-1 (exit address)" : addr(a));
            case PRINT:
                return "Emulator extension .print. Read " + nm(in.rs1) + " = " + a;
            default:
                return "Decode nop.";
        }
    }

    /** Stage 3: Execute (ALU / branch unit). */
    public String execute() {
        Instruction in = instruction;
        switch (in.op) {
            case ADD: case SUB: case MUL: case DIV: case MOD: case AND: case OR: case LSL: case LSR: case ASR: {
                if (error != null) {
                    return "ALU: " + a + (in.op == Opcode.DIV ? " / " : " % ") + b + " is undefined – the divisor is 0";
                }
                String sym;
                switch (in.op) {
                    case ADD: sym = "+"; break;
                    case SUB: sym = "-"; break;
                    case MUL: sym = "*"; break;
                    case DIV: sym = "/"; break;
                    case MOD: sym = "%"; break;
                    case AND: sym = "&"; break;
                    case OR: sym = "|"; break;
                    case LSL: sym = "<<"; break;
                    case LSR: sym = ">>> (logical)"; break;
                    default: sym = ">> (arithmetic)"; break;
                }
                boolean shift = in.op == Opcode.LSL || in.op == Opcode.LSR || in.op == Opcode.ASR;
                return "ALU: " + a + " " + sym + " " + (shift ? (b & 31) : b) + " = " + result
                        + (result < 0 || result > 9 ? " (" + hex(result) + ")" : "");
            }
            case MOV:
                return "ALU passes the operand through: " + result;
            case NOT:
                return "ALU: bitwise NOT of " + b + " (" + hex(b) + ") = " + result + " (" + hex(result) + ")";
            case CMP:
                return "ALU subtracts and sets flags (signed): " + a + " vs " + b + " → E = " + (flagE ? 1 : 0)
                        + ", GT = " + (flagGT ? 1 : 0);
            case LD: case ST:
                return "Address = base + offset = " + a + " + " + in.effectiveImmediate() + " = " + memAddress
                        + " (" + hex(memAddress) + ")";
            case B: case BEQ: case BGT: {
                String cond = in.op == Opcode.B ? "unconditional" : in.op == Opcode.BEQ ? "E == 1?" : "GT == 1?";
                return "Branch target = PC + offset×4 = " + addr(in.target) + "; condition " + cond + " → "
                        + (branchTaken ? "taken" : "not taken");
            }
            case CALL:
                return "Return address = PC + 4 = " + addr(pc + 4);
            case RET:
                return "No computation: the target comes straight from ra";
            case PRINT:
                return "Send the value to the console";
            default:
                return "Nothing to compute";
        }
    }

    /** Stage 4: Memory access. */
    public String memoryStage() {
        switch (memKind) {
            case READ:
                return "Read word at " + hex(memAddress) + " → " + memValue;
            case WRITE:
                return "Write " + memValue + " to word at " + hex(memAddress);
            default:
                return "— (no memory access)";
        }
    }

    /** Stage 5: Register / PC write-back. */
    public String writeback() {
        Instruction in = instruction;
        switch (in.op) {
            case CMP:
                return "Flags ← E=" + (flagE ? 1 : 0) + " GT=" + (flagGT ? 1 : 0) + " (no register written)";
            case ST:
                return "— (a store does not write a register)";
            case B: case BEQ: case BGT:
                return "PC ← " + addr(nextPc) + (branchTaken ? "" : " (fall through)");
            case CALL:
                return "ra ← " + addr(pc + 4) + ", PC ← " + addr(in.target);
            case RET:
                return "PC ← ra = " + (nextPc == Cpu.HALT_ADDRESS ? "exit" : addr(nextPc));
            case PRINT:
                return "— (console ← " + printed + ")";
            case NOP:
                return "— (nothing written)";
            default:
                return nm(regWritten) + " ← " + regNew;
        }
    }

    /** One sentence in plain English, e.g. "Add r1 and the second operand; put the sum in r3". */
    public String english() {
        Instruction in = instruction;
        switch (in.op) {
            case ADD: return "Add " + nm(in.rs1) + " and the second operand; put the sum in " + nm(in.rd);
            case SUB: return "Subtract the second operand from " + nm(in.rs1) + "; put the difference in " + nm(in.rd);
            case MUL: return "Multiply " + nm(in.rs1) + " by the second operand; put the product in " + nm(in.rd);
            case DIV: return "Divide " + nm(in.rs1) + " by the second operand (integer division); put the quotient in " + nm(in.rd);
            case MOD: return "Compute the remainder of " + nm(in.rs1) + " divided by the second operand; put it in " + nm(in.rd);
            case AND: return "Bitwise AND of " + nm(in.rs1) + " and the second operand; put it in " + nm(in.rd);
            case OR: return "Bitwise OR of " + nm(in.rs1) + " and the second operand; put it in " + nm(in.rd);
            case LSL: return "Shift " + nm(in.rs1) + " left by " + (b & 31) + " bits (zeros come in on the right); put it in " + nm(in.rd);
            case LSR: return "Logical shift of " + nm(in.rs1) + " right by " + (b & 31) + " bits (zeros come in on the left); put it in " + nm(in.rd);
            case ASR: return "Arithmetic shift of " + nm(in.rs1) + " right by " + (b & 31) + " bits (the sign bit is copied in); put it in " + nm(in.rd);
            case MOV: return "Copy the operand into " + nm(in.rd);
            case NOT: return "Flip every bit of the operand and put the result in " + nm(in.rd);
            case CMP: return "Compare " + nm(in.rs1) + " with the second operand; set flag E if equal, GT if greater (signed)";
            case LD: return "Load the word at memory address base+offset into " + nm(in.rd);
            case ST: return "Store the value of " + nm(in.rd) + " into the memory word at address base+offset";
            case B: return "Jump to " + target();
            case BEQ: return "If the last cmp found the operands equal (E = 1), jump to " + target() + "; otherwise continue";
            case BGT: return "If the last cmp found the first operand greater (GT = 1), jump to " + target() + "; otherwise continue";
            case CALL: return "Call " + target() + ": remember where to come back in ra, then jump";
            case RET: return nextPc == Cpu.HALT_ADDRESS ? "Return from main: the program ends"
                    : "Return to the caller: jump to the address stored in ra";
            case PRINT: return "Print the value of " + nm(in.rs1) + " on the console (not a real SimpleRISC instruction)";
            default: return "Do nothing for one instruction";
        }
    }

    /** Short effect for tables, e.g. {@code r3 ← 8}. */
    public String effect() {
        Instruction in = instruction;
        switch (in.op) {
            case CMP: return "E=" + (flagE ? 1 : 0) + " GT=" + (flagGT ? 1 : 0);
            case LD: return nm(in.rd) + " ← mem[" + hex(memAddress) + "] = " + memValue;
            case ST: return "mem[" + hex(memAddress) + "] ← " + memValue;
            case B: case BEQ: case BGT: return branchTaken ? "PC ← " + addr(in.target) + " (taken)" : "not taken";
            case CALL: return "ra ← " + addr(pc + 4) + ", PC ← " + addr(in.target);
            case RET: return "PC ← " + (nextPc == Cpu.HALT_ADDRESS ? "exit" : addr(nextPc));
            case PRINT: return "print " + printed;
            case NOP: return "nothing";
            default: return nm(regWritten) + " ← " + regNew;
        }
    }
}
