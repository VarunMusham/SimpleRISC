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
        StepTrace t = new StepTrace(program);
        t.index = stats.instructions + 1;
        t.pc = pc;
        t.instruction = in;
        t.word = Encoding.encode(in);
        t.nextPc = pc + 4;
        t.flagE0 = flagE;
        t.flagGT0 = flagGT;
        t.flagE = flagE;
        t.flagGT = flagGT;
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
        switch (in.op) {
            case ADD: case SUB: case MUL: case DIV: case MOD: case AND: case OR:
            case LSL: case LSR: case ASR: {
                a = regs[in.rs1];
                b = src2(in);
                t.a = a;
                t.b = b;
                switch (in.op) {
                    case ADD: res = a + b; break;
                    case SUB: res = a - b; break;
                    case MUL: res = a * b; break;
                    case DIV:
                        if (b == 0) {
                            throw new ExecError("Division by zero: the divisor is 0. Check the value of the second operand before dividing.");
                        }
                        res = a / b;
                        break;
                    case MOD:
                        if (b == 0) {
                            throw new ExecError("Modulo by zero: the divisor is 0. Check the value of the second operand.");
                        }
                        res = a % b;
                        break;
                    case AND: res = a & b; break;
                    case OR: res = a | b; break;
                    case LSL: res = a << (b & 31); break;
                    case LSR: res = a >>> (b & 31); break;
                    default: res = a >> (b & 31); break;
                }
                t.result = res;
                writeReg(in.rd, res, t, u);
                break;
            }
            case MOV: case NOT:
                b = src2(in);
                res = in.op == Opcode.MOV ? b : ~b;
                t.b = b;
                t.result = res;
                writeReg(in.rd, res, t, u);
                break;
            case CMP: {
                a = regs[in.rs1];
                b = src2(in);
                boolean e = a == b, gt = a > b;
                t.a = a;
                t.b = b;
                t.flagsChanged = e != flagE || gt != flagGT;
                flagE = e;
                flagGT = gt;
                t.flagE = e;
                t.flagGT = gt;
                break;
            }
            case LD: case ST: {
                int base = regs[in.rs1];
                int address = base + in.effectiveImmediate();
                t.a = base;
                t.memAddress = address;
                if (address < 0) {
                    throw new ExecError("Memory address " + address + " is negative; memory addresses start at 0. Check the base register and offset.");
                }
                if (config.enforceAlignment && (address & 3) != 0) {
                    throw new ExecError("Misaligned access: " + hex(address) + " is not a multiple of 4. ld/st move whole 4-byte words, so the address must be word-aligned (this check can be switched off in Settings).");
                }
                u.memAddr = address;
                if (in.op == Opcode.LD) {
                    int v = memory.readWord(address);
                    if (!memory.isWordDefined(address)) {
                        t.warning = "Read from " + hex(address) + ", which was never written; it holds 0";
                    }
                    t.memKind = MemKind.READ;
                    t.memValue = v;
                    writeReg(in.rd, v, t, u);
                    u.wasLoad = true;
                } else {
                    int v = regs[in.rd];
                    u.memOld = memory.snapshotWord(address);
                    memory.writeWord(address, v);
                    t.memKind = MemKind.WRITE;
                    t.memValue = v;
                    u.wasStore = true;
                }
                break;
            }
            case BEQ: case BGT: case B: {
                t.isBranch = true;
                boolean taken = in.op == Opcode.B || (in.op == Opcode.BEQ ? flagE : flagGT);
                t.branchTaken = taken;
                t.nextPc = taken ? in.target : pc + 4;
                u.taken = taken;
                if (taken) {
                    stats.branchesTaken++;
                } else {
                    stats.branchesNotTaken++;
                }
                break;
            }
            case CALL:
                t.isBranch = true;
                t.branchTaken = true;
                writeReg(RA, pc + 4, t, u);
                t.nextPc = in.target;
                callStack.add(new Frame(pc, in.target, pc + 4, regs[SP]));
                u.callOp = 1;
                stats.calls++;
                break;
            case RET: {
                t.isBranch = true;
                t.branchTaken = true;
                int target = regs[RA];
                t.a = target;
                if (target != HALT_ADDRESS && target != program.endAddress() && program.at(target) == null) {
                    throw new ExecError("ret jumped to " + hex(target) + ", which is not the address of an instruction. "
                            + "ra was probably overwritten: a function that calls another function must save ra on the stack first and restore it before ret.");
                }
                t.nextPc = target;
                if (!callStack.isEmpty()) {
                    u.popped = callStack.remove(callStack.size() - 1);
                    u.callOp = -1;
                }
                stats.returns++;
                break;
            }
            case NOP:
                break;
            case PRINT: {
                int v = regs[in.rs1];
                Print p = new Print(pc, in.rs1, v);
                prints.add(p);
                u.printed = true;
                t.a = v;
                t.printed = p.text;
                break;
            }
            default:
                throw new ExecError("Unsupported instruction");
        }
        if (in.op == Opcode.LD) {
            stats.loads++;
        } else if (in.op == Opcode.ST) {
            stats.stores++;
        }
        return true;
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
}
