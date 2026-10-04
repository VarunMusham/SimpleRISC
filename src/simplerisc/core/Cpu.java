package simplerisc.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import simplerisc.core.StepTrace.MemKind;

/**
 * The SimpleRISC processor: 16 registers, PC, the E / GT flags and a data memory, executing one
 * instruction per {@link #step()}. Every step is recorded so that {@link #stepBack()} can undo it.
 *
 * <p>This class has no dependency on Swing, so it can be driven from the GUI, the command line or tests.
 */
public final class Cpu {
    public static final int NUM_REGS = 16;
    public static final int SP = 14;
    public static final int RA = 15;
    /** Value of ra at start-up: a {@code ret} from main jumps here, which ends the program. */
    public static final int HALT_ADDRESS = -1;
    public static final int INITIAL_SP = 5000;
    /** Maximum number of steps that can be undone. */
    public static final int HISTORY_LIMIT = 200000;

    public enum Status { READY, HALTED, ERROR }

    public static final class Config {
        /** Word loads/stores must use addresses that are a multiple of 4. */
        public boolean enforceAlignment = true;
        public int initialSp = INITIAL_SP;
    }

    /** One activation on the call stack. */
    public static final class Frame {
        public final int callSite, callee, returnAddress, spAtCall;

        Frame(int callSite, int callee, int returnAddress, int spAtCall) {
            this.callSite = callSite;
            this.callee = callee;
            this.returnAddress = returnAddress;
            this.spAtCall = spAtCall;
        }
    }

    public static final class Print {
        public final int pc, reg, value;
        public final String text;

        Print(int pc, int reg, int value) {
            this.pc = pc;
            this.reg = reg;
            this.value = value;
            this.text = Instruction.regName(reg).toUpperCase() + " = " + value;
        }
    }

    /** Execution statistics. */
    public static final class Stats {
        public long instructions;
        public final long[] perOpcode = new long[Opcode.values().length];
        public long loads, stores, branchesTaken, branchesNotTaken, calls, returns;
        public int maxCallDepth;
        public int minSp;

        /** Cycles for an ideal 5-stage pipeline with no hazards. */
        public long pipelinedCycles() {
            return instructions == 0 ? 0 : instructions + 4;
        }
    }

    private static final class Undo {
        int pc;
        boolean e, gt;
        Opcode op;
        int regIdx = -1, regOld;
        int memAddr;
        int[] memOld;
        boolean printed;
        int callOp;
        Frame popped;
        boolean taken;
        int oldMaxDepth, oldMinSp;
        boolean wasLoad, wasStore;
    }

    public final Program program;
    public final Config config;
    public final Memory memory = new Memory();
    public final Stats stats = new Stats();

    private final int[] regs = new int[NUM_REGS];
    private int pc;
    private boolean flagE, flagGT;
    private Status status = Status.READY;
    private String statusMessage = "";
    private StepTrace lastTrace;
    private final List<Print> prints = new ArrayList<Print>();
    private final List<Frame> callStack = new ArrayList<Frame>();
    private final Deque<Undo> history = new ArrayDeque<Undo>();
    private boolean historyTruncated;

    public Cpu(Program program) {
        this(program, new Config());
    }

    public Cpu(Program program, Config config) {
        this.program = program;
        this.config = config;
        reset();
    }

    // ------------------------------------------------------------------ state access

    public int reg(int i) {
        return regs[i];
    }

    public int[] registers() {
        return regs.clone();
    }

    public int pc() {
        return pc;
    }

    public boolean flagE() {
        return flagE;
    }

    public boolean flagGT() {
        return flagGT;
    }

    public Status status() {
        return status;
    }

    public boolean isRunnable() {
        return status == Status.READY;
    }

    /** Why the CPU stopped (halted or errored); empty while it is ready. */
    public String statusMessage() {
        return statusMessage;
    }

    public StepTrace lastTrace() {
        return lastTrace;
    }

    public List<Print> prints() {
        return Collections.unmodifiableList(prints);
    }

    public List<Frame> callStack() {
        return Collections.unmodifiableList(callStack);
    }

    public int callDepth() {
        return callStack.size();
    }

    public boolean canStepBack() {
        return !history.isEmpty();
    }

    /** True if old history had to be discarded because it grew beyond {@link #HISTORY_LIMIT}. */
    public boolean isHistoryTruncated() {
        return historyTruncated;
    }

    /** The instruction that will execute next, or null if the CPU is not runnable. */
    public Instruction nextInstruction() {
        return status == Status.READY ? program.at(pc) : null;
    }

    // ------------------------------------------------------------------ control

    public void reset() {
        for (int i = 0; i < NUM_REGS; i++) {
            regs[i] = 0;
        }
        regs[SP] = config.initialSp;
        regs[RA] = HALT_ADDRESS;
        pc = program.entry;
        flagE = false;
        flagGT = false;
        memory.clear();
        prints.clear();
        callStack.clear();
        history.clear();
        historyTruncated = false;
        lastTrace = null;
        status = Status.READY;
        statusMessage = "";
        java.util.Arrays.fill(stats.perOpcode, 0);
        stats.instructions = 0;
        stats.loads = stats.stores = stats.branchesTaken = stats.branchesNotTaken = stats.calls = stats.returns = 0;
        stats.maxCallDepth = 0;
        stats.minSp = regs[SP];
        if (program.size() == 0) {
            halt("Nothing to execute: the program has no instructions");
        } else if (pc >= program.endAddress()) {
            halt("Nothing to execute: the program starts at the end of the code");
        }
    }

    private void halt(String why) {
        status = Status.HALTED;
        statusMessage = why;
    }

    /** Lets the user change a register by hand (for demos). This discards the undo history. */
    public void setRegister(int i, int value) {
        regs[i] = value;
        history.clear();
        stats.minSp = Math.min(stats.minSp, regs[SP]);
    }

    /** Writes a memory word by hand (for demos). This discards the undo history. */
    public void pokeMemory(int address, int value) {
        memory.writeWord(address, value);
        history.clear();
    }

    // ------------------------------------------------------------------ execution

    /**
     * Executes one instruction. Returns null if the CPU is not runnable. If the instruction cannot
     * execute (e.g. division by zero) the returned trace has {@link StepTrace#error} set, the CPU
     * state is left untouched and the status becomes {@link Status#ERROR}.
     */
    public StepTrace step() {
        if (status != Status.READY) {
            return null;
        }
        Instruction in = program.at(pc);
        if (in == null) {
            status = Status.ERROR;
            statusMessage = "PC = " + hex(pc) + " does not point at an instruction";
            return null;
        }
        StepTrace t = new StepTrace();
        t.index = stats.instructions + 1;
        t.pc = pc;
        t.instruction = in;
        t.word = Encoding.encode(in);
        t.nextPc = pc + 4;
        t.flagE = flagE;
        t.flagGT = flagGT;
        t.fetch = "PC = " + addr(pc) + ": read instruction word " + String.format("0x%08X", t.word)
                + " from instruction memory; sequential next PC = " + addr(pc + 4);
        Undo u = new Undo();
        u.pc = pc;
        u.e = flagE;
        u.gt = flagGT;
        u.op = in.op;
        u.oldMaxDepth = stats.maxCallDepth;
        u.oldMinSp = stats.minSp;

        boolean ok;
        try {
            ok = execute(in, t, u);
        } catch (ExecError ex) {
            t.error = ex.getMessage();
            ok = false;
        }
        lastTrace = t;
        if (!ok) {
            status = Status.ERROR;
            statusMessage = "Line " + in.line + " (" + in + "): " + t.error;
            t.nextPc = pc;
            return t;
        }
        pc = t.nextPc;
        stats.instructions++;
        stats.perOpcode[in.op.ordinal()]++;
        stats.minSp = Math.min(stats.minSp, regs[SP]);
        stats.maxCallDepth = Math.max(stats.maxCallDepth, callStack.size());
        history.addLast(u);
        if (history.size() > HISTORY_LIMIT) {
            history.removeFirst();
            historyTruncated = true;
        }
        if (in.op == Opcode.RET && pc == HALT_ADDRESS) {
            halt("Program finished: main returned to the exit address (ra = -1)");
        } else if (pc == program.endAddress()) {
            halt("Program finished: execution reached the end of the code");
        }
        return t;
    }

    /** Thrown inside {@link #execute} for runtime faults; never escapes {@link #step()}. */
    private static final class ExecError extends RuntimeException {
        private static final long serialVersionUID = 1L;

        ExecError(String msg) {
            super(msg, null, false, false);
        }
    }

    private int src2(Instruction in) {
        return in.immediate ? in.effectiveImmediate() : regs[in.rs2];
    }

    private String src2Text(Instruction in) {
        if (!in.immediate) {
            return Instruction.regName(in.rs2) + " = " + regs[in.rs2];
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

    private static String nm(int r) {
        return Instruction.regName(r);
    }

    private void writeReg(int r, int value, StepTrace t, Undo u) {
        u.regIdx = r;
        u.regOld = regs[r];
        t.regWritten = r;
        t.regOld = regs[r];
        t.regNew = value;
        regs[r] = value;
    }

    private boolean execute(Instruction in, StepTrace t, Undo u) {
        int a, b, res;
        String opsym;
        switch (in.op) {
            case ADD: case SUB: case MUL: case DIV: case MOD: case AND: case OR:
            case LSL: case LSR: case ASR: {
                a = regs[in.rs1];
                b = src2(in);
                t.operands = "Decode " + in.mnemonic() + " (opcode " + bin5(in.op.code) + ", I=" + (in.immediate ? 1 : 0)
                        + "). Read " + nm(in.rs1) + " = " + a + "; second operand: " + src2Text(in);
                switch (in.op) {
                    case ADD: res = a + b; opsym = "+"; t.english = "Add " + nm(in.rs1) + " and the second operand; put the sum in " + nm(in.rd); break;
                    case SUB: res = a - b; opsym = "-"; t.english = "Subtract the second operand from " + nm(in.rs1) + "; put the difference in " + nm(in.rd); break;
                    case MUL: res = a * b; opsym = "*"; t.english = "Multiply " + nm(in.rs1) + " by the second operand; put the product in " + nm(in.rd); break;
                    case DIV:
                        if (b == 0) {
                            throw new ExecError("Division by zero: the divisor is 0. Check the value of the second operand before dividing.");
                        }
                        res = a / b; opsym = "/"; t.english = "Divide " + nm(in.rs1) + " by the second operand (integer division); put the quotient in " + nm(in.rd);
                        break;
                    case MOD:
                        if (b == 0) {
                            throw new ExecError("Modulo by zero: the divisor is 0. Check the value of the second operand.");
                        }
                        res = a % b; opsym = "%"; t.english = "Compute the remainder of " + nm(in.rs1) + " divided by the second operand; put it in " + nm(in.rd);
                        break;
                    case AND: res = a & b; opsym = "&"; t.english = "Bitwise AND of " + nm(in.rs1) + " and the second operand; put it in " + nm(in.rd); break;
                    case OR: res = a | b; opsym = "|"; t.english = "Bitwise OR of " + nm(in.rs1) + " and the second operand; put it in " + nm(in.rd); break;
                    case LSL: res = a << (b & 31); opsym = "<<"; t.english = "Shift " + nm(in.rs1) + " left by " + (b & 31) + " bits (zeros come in on the right); put it in " + nm(in.rd); break;
                    case LSR: res = a >>> (b & 31); opsym = ">>>"; t.english = "Logical shift of " + nm(in.rs1) + " right by " + (b & 31) + " bits (zeros come in on the left); put it in " + nm(in.rd); break;
                    default: res = a >> (b & 31); opsym = ">>"; t.english = "Arithmetic shift of " + nm(in.rs1) + " right by " + (b & 31) + " bits (the sign bit is copied in); put it in " + nm(in.rd); break;
                }
                boolean shift = in.op == Opcode.LSL || in.op == Opcode.LSR || in.op == Opcode.ASR;
                t.execute = "ALU: " + a + " " + opsym + " " + (shift ? (b & 31) : b) + " = " + res + (res < 0 || res > 9 ? " (" + hex(res) + ")" : "");
                writeReg(in.rd, res, t, u);
                t.writeback = nm(in.rd) + " ← " + res;
                t.effect = nm(in.rd) + " ← " + res;
                break;
            }
            case MOV: case NOT: {
                b = src2(in);
                t.operands = "Decode " + in.mnemonic() + " (opcode " + bin5(in.op.code) + ", I=" + (in.immediate ? 1 : 0)
                        + "). Source operand: " + src2Text(in);
                if (in.op == Opcode.MOV) {
                    res = b;
                    t.execute = "ALU passes the operand through: " + res;
                    t.english = "Copy the operand into " + nm(in.rd);
                } else {
                    res = ~b;
                    t.execute = "ALU: bitwise NOT of " + b + " (" + hex(b) + ") = " + res + " (" + hex(res) + ")";
                    t.english = "Flip every bit of the operand and put the result in " + nm(in.rd);
                }
                writeReg(in.rd, res, t, u);
                t.writeback = nm(in.rd) + " ← " + res;
                t.effect = nm(in.rd) + " ← " + res;
                break;
            }
            case CMP: {
                a = regs[in.rs1];
                b = src2(in);
                t.operands = "Decode cmp. Read " + nm(in.rs1) + " = " + a + "; second operand: " + src2Text(in);
                boolean e = a == b, gt = a > b;
                t.execute = "ALU subtracts and sets flags (signed): " + a + " vs " + b + " → E = " + (e ? 1 : 0) + ", GT = " + (gt ? 1 : 0);
                t.english = "Compare " + nm(in.rs1) + " with the second operand; set flag E if equal, GT if greater (signed)";
                t.flagsChanged = e != flagE || gt != flagGT;
                flagE = e;
                flagGT = gt;
                t.flagE = e;
                t.flagGT = gt;
                t.writeback = "Flags ← E=" + (e ? 1 : 0) + " GT=" + (gt ? 1 : 0) + " (no register written)";
                t.effect = "E=" + (e ? 1 : 0) + " GT=" + (gt ? 1 : 0);
                break;
            }
            case LD: case ST: {
                int base = regs[in.rs1];
                int off = in.effectiveImmediate();
                int address = base + off;
                boolean load = in.op == Opcode.LD;
                t.operands = "Decode " + in.op.mnemonic() + " (opcode " + bin5(in.op.code) + "). Base " + nm(in.rs1) + " = " + base
                        + ", offset " + off + (load ? "" : ", data " + nm(in.rd) + " = " + regs[in.rd]);
                t.execute = "Address = base + offset = " + base + " + " + off + " = " + address + " (" + hex(address) + ")";
                if (address < 0) {
                    throw new ExecError("Memory address " + address + " is negative; memory addresses start at 0. Check the base register and offset.");
                }
                if (config.enforceAlignment && (address & 3) != 0) {
                    throw new ExecError("Misaligned access: " + hex(address) + " is not a multiple of 4. ld/st move whole 4-byte words, so the address must be word-aligned (this check can be switched off in Settings).");
                }
                t.memAddress = address;
                u.memAddr = address;
                if (load) {
                    int v = memory.readWord(address);
                    if (!memory.isWordDefined(address)) {
                        t.warning = "Read from " + hex(address) + ", which was never written; it holds 0";
                    }
                    t.memKind = MemKind.READ;
                    t.memValue = v;
                    t.memoryStage = "Read word at " + hex(address) + " → " + v;
                    writeReg(in.rd, v, t, u);
                    t.writeback = nm(in.rd) + " ← " + v;
                    t.effect = nm(in.rd) + " ← mem[" + hex(address) + "] = " + v;
                    t.english = "Load the word at memory address base+offset into " + nm(in.rd);
                    u.wasLoad = true;
                } else {
                    int v = regs[in.rd];
                    u.memOld = memory.snapshotWord(address);
                    memory.writeWord(address, v);
                    t.memKind = MemKind.WRITE;
                    t.memValue = v;
                    t.memoryStage = "Write " + v + " to word at " + hex(address);
                    t.writeback = "— (a store does not write a register)";
                    t.effect = "mem[" + hex(address) + "] ← " + v;
                    t.english = "Store the value of " + nm(in.rd) + " into the memory word at address base+offset";
                    u.wasStore = true;
                }
                break;
            }
            case BEQ: case BGT: case B: {
                t.isBranch = true;
                boolean taken;
                String cond;
                if (in.op == Opcode.B) {
                    taken = true;
                    cond = "unconditional";
                    t.operands = "Decode b. No condition to check.";
                    t.english = "Jump to " + describeTarget(in);
                } else if (in.op == Opcode.BEQ) {
                    taken = flagE;
                    cond = "E == 1?";
                    t.operands = "Decode beq. Read flags: E = " + (flagE ? 1 : 0) + ", GT = " + (flagGT ? 1 : 0);
                    t.english = "If the last cmp found the operands equal (E = 1), jump to " + describeTarget(in) + "; otherwise continue";
                } else {
                    taken = flagGT;
                    cond = "GT == 1?";
                    t.operands = "Decode bgt. Read flags: E = " + (flagE ? 1 : 0) + ", GT = " + (flagGT ? 1 : 0);
                    t.english = "If the last cmp found the first operand greater (GT = 1), jump to " + describeTarget(in) + "; otherwise continue";
                }
                t.branchTaken = taken;
                t.execute = "Branch target = PC + offset×4 = " + addr(in.target) + "; condition " + cond + " → " + (taken ? "taken" : "not taken");
                t.nextPc = taken ? in.target : pc + 4;
                u.taken = taken;
                t.writeback = "PC ← " + addr(t.nextPc) + (taken ? "" : " (fall through)");
                t.effect = taken ? "PC ← " + addr(in.target) + " (taken)" : "not taken";
                if (taken) {
                    stats.branchesTaken++;
                } else {
                    stats.branchesNotTaken++;
                }
                break;
            }
            case CALL: {
                t.isBranch = true;
                t.branchTaken = true;
                t.operands = "Decode call. Target = " + addr(in.target) + " (" + program.describeAddress(in.target) + ")";
                t.execute = "Return address = PC + 4 = " + addr(pc + 4);
                writeReg(RA, pc + 4, t, u);
                t.writeback = "ra ← " + addr(pc + 4) + ", PC ← " + addr(in.target);
                t.nextPc = in.target;
                t.english = "Call " + describeTarget(in) + ": remember where to come back in ra, then jump";
                t.effect = "ra ← " + addr(pc + 4) + ", PC ← " + addr(in.target);
                callStack.add(new Frame(pc, in.target, pc + 4, regs[SP]));
                u.callOp = 1;
                stats.calls++;
                break;
            }
            case RET: {
                t.isBranch = true;
                t.branchTaken = true;
                int target = regs[RA];
                t.operands = "Decode ret. Read ra = " + (target == HALT_ADDRESS ? "-1 (exit address)" : addr(target));
                if (target != HALT_ADDRESS && target != program.endAddress() && program.at(target) == null) {
                    throw new ExecError("ret jumped to " + hex(target) + ", which is not the address of an instruction. "
                            + "ra was probably overwritten: a function that calls another function must save ra on the stack first and restore it before ret.");
                }
                t.execute = "No computation: the target comes straight from ra";
                t.nextPc = target;
                t.writeback = "PC ← ra = " + (target == HALT_ADDRESS ? "exit" : addr(target));
                t.english = target == HALT_ADDRESS ? "Return from main: the program ends" : "Return to the caller: jump to the address stored in ra";
                t.effect = "PC ← " + (target == HALT_ADDRESS ? "exit" : addr(target));
                if (!callStack.isEmpty()) {
                    u.popped = callStack.remove(callStack.size() - 1);
                    u.callOp = -1;
                }
                stats.returns++;
                break;
            }
            case NOP:
                t.operands = "Decode nop.";
                t.execute = "Nothing to compute";
                t.writeback = "— (nothing written)";
                t.english = "Do nothing for one instruction";
                t.effect = "nothing";
                break;
            case PRINT: {
                int v = regs[in.rs1];
                Print p = new Print(pc, in.rs1, v);
                prints.add(p);
                u.printed = true;
                t.printed = p.text;
                t.operands = "Emulator extension .print. Read " + nm(in.rs1) + " = " + v;
                t.execute = "Send the value to the console";
                t.writeback = "— (console ← " + p.text + ")";
                t.english = "Print the value of " + nm(in.rs1) + " on the console (not a real SimpleRISC instruction)";
                t.effect = "print " + p.text;
                break;
            }
            default:
                throw new ExecError("Unsupported instruction");
        }
        if (in.op != Opcode.LD && in.op != Opcode.ST) {
            t.memoryStage = "— (no memory access)";
        }
        if (in.op == Opcode.LD) {
            stats.loads++;
        } else if (in.op == Opcode.ST) {
            stats.stores++;
        }
        return true;
    }

    private String describeTarget(Instruction in) {
        return program.describeAddress(in.target) + " (" + addr(in.target) + ")";
    }

    /** Undoes the last executed instruction. Returns the trace of the instruction before it (or null). */
    public StepTrace stepBack() {
        if (history.isEmpty()) {
            return null;
        }
        undoOne();
        status = Status.READY;
        statusMessage = "";
        lastTrace = null;
        if (!history.isEmpty()) {
            // Re-run the previous instruction so that lastTrace describes it; the state ends up identical.
            undoOne();
            status = Status.READY;
            step();
        }
        return lastTrace;
    }

    private void undoOne() {
        Undo u = history.removeLast();
        pc = u.pc;
        flagE = u.e;
        flagGT = u.gt;
        if (u.regIdx >= 0) {
            regs[u.regIdx] = u.regOld;
        }
        if (u.memOld != null) {
            memory.restoreWord(u.memAddr, u.memOld);
        }
        if (u.printed) {
            prints.remove(prints.size() - 1);
        }
        if (u.callOp == 1) {
            callStack.remove(callStack.size() - 1);
            stats.calls--;
        } else if (u.callOp == -1) {
            callStack.add(u.popped);
            stats.returns--;
        } else if (u.op == Opcode.RET) {
            stats.returns--;
        }
        if (u.op.isBranch() && u.op != Opcode.CALL && u.op != Opcode.RET) {
            if (u.taken) {
                stats.branchesTaken--;
            } else {
                stats.branchesNotTaken--;
            }
        }
        if (u.wasLoad) {
            stats.loads--;
        }
        if (u.wasStore) {
            stats.stores--;
        }
        stats.instructions--;
        stats.perOpcode[u.op.ordinal()]--;
        stats.maxCallDepth = u.oldMaxDepth;
        stats.minSp = u.oldMinSp;
    }

    // ------------------------------------------------------------------ formatting helpers

    static String hex(int v) {
        return "0x" + Integer.toHexString(v).toUpperCase();
    }

    static String addr(int v) {
        return v < 0 ? "-1" : String.format("0x%04X", v);
    }

    private static String bin5(int v) {
        String s = Integer.toBinaryString(v);
        return "00000".substring(s.length()) + s;
    }
}
