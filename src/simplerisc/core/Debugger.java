package simplerisc.core;

import java.util.Set;

/** Run-control helpers on top of {@link Cpu}: continue, step over, step out, run to address. */
public final class Debugger {
    private Debugger() {
    }

    public enum Stop {
        /** The requested condition (step over finished, address reached, ...) was met. */
        CONDITION,
        BREAKPOINT,
        /** The program ended normally. */
        HALTED,
        ERROR,
        /** The step budget for this call ran out; the caller may call again to continue. */
        LIMIT
    }

    public interface Condition {
        boolean reached(Cpu cpu);
    }

    public static final class Result {
        public final Stop stop;
        public final long steps;

        Result(Stop stop, long steps) {
            this.stop = stop;
            this.steps = steps;
        }
    }

    /**
     * Executes instructions until a condition, a breakpoint, the end of the program, an error, or
     * the step budget.
     *
     * @param breakpoints byte addresses to stop at (checked before executing the instruction there)
     * @param condition   checked after every step; may be null
     * @param skipBreakpointAtStart true when the first instruction may run even if a breakpoint sits on it
     *                              (the normal "continue from a breakpoint" behaviour)
     */
    public static Result run(Cpu cpu, Set<Integer> breakpoints, Condition condition, long maxSteps,
                             boolean skipBreakpointAtStart) {
        long n = 0;
        boolean first = true;
        while (n < maxSteps) {
            if (!cpu.isRunnable()) {
                return new Result(cpu.status() == Cpu.Status.ERROR ? Stop.ERROR : Stop.HALTED, n);
            }
            if (breakpoints != null && !(first && skipBreakpointAtStart) && breakpoints.contains(cpu.pc())) {
                return new Result(Stop.BREAKPOINT, n);
            }
            cpu.step();
            n++;
            first = false;
            if (!cpu.isRunnable()) {
                return new Result(cpu.status() == Cpu.Status.ERROR ? Stop.ERROR : Stop.HALTED, n);
            }
            if (condition != null && condition.reached(cpu)) {
                return new Result(Stop.CONDITION, n);
            }
        }
        return new Result(Stop.LIMIT, n);
    }

    /** Stops once the call depth is back at (or below) {@code depth}. */
    public static Condition depthAtMost(final int depth) {
        return new Condition() {
            @Override
            public boolean reached(Cpu cpu) {
                return cpu.callDepth() <= depth;
            }
        };
    }

    public static Condition pcEquals(final int address) {
        return new Condition() {
            @Override
            public boolean reached(Cpu cpu) {
                return cpu.pc() == address;
            }
        };
    }

    /**
     * Condition for "step over": null (just one step) unless the next instruction is a call, in which
     * case run until that call returns.
     */
    public static Condition stepOverCondition(Cpu cpu) {
        Instruction in = cpu.nextInstruction();
        if (in != null && in.op == Opcode.CALL) {
            return depthAtMost(cpu.callDepth());
        }
        return null;
    }

    /** Condition for "step out": run until the current function returns (null when not inside a call). */
    public static Condition stepOutCondition(Cpu cpu) {
        return cpu.callDepth() > 0 ? depthAtMost(cpu.callDepth() - 1) : null;
    }
}
