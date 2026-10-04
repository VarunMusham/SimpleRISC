package simplerisc.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import javax.swing.Timer;
import simplerisc.core.Assembler;
import simplerisc.core.Cpu;
import simplerisc.core.Debugger;
import simplerisc.core.Program;
import simplerisc.core.StepTrace;

/**
 * Glue between the core and the views: owns the assembled program, the CPU, the breakpoints and the
 * run timer. Everything happens on the Swing event thread, so no locking is needed.
 */
public final class Machine {
    public interface Listener {
        /** A new program was assembled (source changed). */
        void programChanged();

        /** CPU state, breakpoints or display options changed. */
        void stateChanged();
    }

    public enum Kind { INFO, OK, WARN, ERROR }

    /** One line of the execution trace table. */
    public static final class TraceRow {
        public final long index;
        public final int pc, line;
        public final String instruction, effect;
        public final boolean gap, error;

        TraceRow(long index, int pc, int line, String instruction, String effect, boolean gap, boolean error) {
            this.index = index;
            this.pc = pc;
            this.line = line;
            this.instruction = instruction;
            this.effect = effect;
            this.gap = gap;
            this.error = error;
        }
    }

    public static final String[] SPEED_NAMES = {"1 per second", "2 per second", "5 per second", "10 per second", "Fast"};
    private static final int[] SPEED_DELAY = {1000, 500, 200, 100, 1};
    public static final int FAST = 4;
    private static final int TRACE_LIMIT = 10000;
    private static final int FAST_CHUNK = 20000;

    public final Cpu.Config config = new Cpu.Config();
    private final List<Listener> listeners = new ArrayList<Listener>();
    private final TreeSet<Integer> breakpointLines = new TreeSet<Integer>();
    private final List<TraceRow> trace = new ArrayList<TraceRow>();
    private Set<Integer> breakpointAddresses;

    private Program program = Assembler.assemble("");
    private Cpu cpu = new Cpu(program, config);
    private Fmt.Mode mode = Fmt.Mode.DECIMAL;
    private int[] regsBefore = cpu.registers();
    private long maxSteps = 1000000;
    private int speed = FAST;

    private Timer timer;
    private boolean running;
    private boolean firstChunk;
    private long runStart;
    private Debugger.Condition runCondition;
    private String stopMessage;
    private Kind stopKind = Kind.INFO;
    private String banner = "";

    /** Text shown in the output tab before the program has run (e.g. the description of an example). */
    public String banner() {
        return banner;
    }

    public void setBanner(String text) {
        banner = text == null ? "" : text;
    }

    public void addListener(Listener l) {
        listeners.add(l);
    }

    private void fireState() {
        for (Listener l : new ArrayList<Listener>(listeners)) {
            l.stateChanged();
        }
    }

    private void fireProgram() {
        for (Listener l : new ArrayList<Listener>(listeners)) {
            l.programChanged();
        }
        fireState();
    }

    // ------------------------------------------------------------------ accessors

    public Program program() {
        return program;
    }

    public Cpu cpu() {
        return cpu;
    }

    public boolean isRunning() {
        return running;
    }

    public Fmt.Mode mode() {
        return mode;
    }

    public void setMode(Fmt.Mode m) {
        mode = m;
        fireState();
    }

    public int speed() {
        return speed;
    }

    public void setSpeed(int s) {
        speed = Math.max(0, Math.min(SPEED_DELAY.length - 1, s));
        if (running) {
            timer.setDelay(SPEED_DELAY[speed]);
        }
    }

    public long maxSteps() {
        return maxSteps;
    }

    public void setMaxSteps(long n) {
        maxSteps = n;
    }

    public List<TraceRow> trace() {
        return Collections.unmodifiableList(trace);
    }

    public void clearTrace() {
        trace.clear();
        fireState();
    }

    public Set<Integer> breakpointLines() {
        return Collections.unmodifiableSet(breakpointLines);
    }

    /** Registers whose value differs from before the last user action (highlighted in the UI). */
    public boolean[] changedRegisters() {
        boolean[] changed = new boolean[Cpu.NUM_REGS];
        for (int i = 0; i < Cpu.NUM_REGS; i++) {
            changed[i] = cpu.reg(i) != regsBefore[i];
        }
        return changed;
    }

    /** Source line of the instruction that executes next (or that just failed); 0 if none. */
    public int currentLine() {
        if (cpu.status() == Cpu.Status.HALTED || program.hasErrors()) {
            return 0;
        }
        return program.lineOfAddress(cpu.pc());
    }

    public boolean hasRuntimeError() {
        return cpu.status() == Cpu.Status.ERROR;
    }

    /** Status line text and its severity. */
    public String statusText() {
        if (running) {
            return "Running…";
        }
        if (program.hasErrors()) {
            int n = 0;
            for (simplerisc.core.Diagnostic d : program.diagnostics) {
                if (d.isError()) {
                    n++;
                }
            }
            return n + (n == 1 ? " error" : " errors") + " in the program – see the Problems tab";
        }
        if (cpu.status() == Cpu.Status.ERROR) {
            return "Runtime error – " + cpu.statusMessage();
        }
        if (cpu.status() == Cpu.Status.HALTED) {
            return cpu.statusMessage();
        }
        if (stopMessage != null) {
            return stopMessage;
        }
        if (cpu.stats.instructions == 0) {
            return "Ready – press Step (F7) or Run (F5)";
        }
        int line = currentLine();
        return line > 0 ? "Next instruction: line " + line : "Ready";
    }

    /** True when the status is a result worth showing in the output tab (finished, error, breakpoint, limit). */
    public boolean hasOutcome() {
        return program.hasErrors() || cpu.status() != Cpu.Status.READY || (stopMessage != null && !running);
    }

    public Kind statusKind() {
        if (program.hasErrors() || cpu.status() == Cpu.Status.ERROR) {
            return Kind.ERROR;
        }
        if (cpu.status() == Cpu.Status.HALTED) {
            return Kind.OK;
        }
        if (stopMessage != null && stopKind == Kind.WARN && !running) {
            return Kind.WARN;
        }
        return Kind.INFO;
    }

    // ------------------------------------------------------------------ program

    public void setSource(String source) {
        stopRun();
        program = Assembler.assemble(source);
        breakpointAddresses = null;
        cpu = new Cpu(program, config);
        regsBefore = cpu.registers();
        trace.clear();
        stopMessage = null;
        fireProgram();
    }

    /** Applies a changed setting (e.g. alignment) by resetting the CPU. */
    public void reset() {
        stopRun();
        cpu.reset();
        regsBefore = cpu.registers();
        trace.clear();
        stopMessage = null;
        fireState();
    }

    public void toggleBreakpoint(int line) {
        if (!breakpointLines.remove(line)) {
            breakpointLines.add(line);
        }
        breakpointAddresses = null;
        fireState();
    }

    public void clearBreakpoints() {
        breakpointLines.clear();
        breakpointAddresses = null;
        fireState();
    }

    private Set<Integer> bpAddresses() {
        if (breakpointAddresses == null) {
            breakpointAddresses = new HashSet<Integer>();
            for (int line : breakpointLines) {
                int a = program.addressOfLine(line);
                if (a >= 0) {
                    breakpointAddresses.add(a);
                }
            }
        }
        return breakpointAddresses;
    }

    public void setRegister(int index, int value) {
        stopRun();
        regsBefore = cpu.registers();
        cpu.setRegister(index, value);
        fireState();
    }

    // ------------------------------------------------------------------ stepping

    private boolean ready() {
        if (program.hasErrors()) {
            stopMessage = null;
            fireState();
            return false;
        }
        return cpu.isRunnable();
    }

    public void step() {
        stopRun();
        if (!ready()) {
            return;
        }
        regsBefore = cpu.registers();
        stopMessage = null;
        StepTrace t = cpu.step();
        log(t, 1);
        fireState();
    }

    public void stepBack() {
        stopRun();
        if (!cpu.canStepBack()) {
            return;
        }
        regsBefore = cpu.registers();
        stopMessage = null;
        cpu.stepBack();
        while (!trace.isEmpty() && trace.get(trace.size() - 1).index > cpu.stats.instructions) {
            trace.remove(trace.size() - 1);
        }
        fireState();
    }

    public void stepOver() {
        runSync(Debugger.stepOverCondition(cpu));
    }

    public void stepOut() {
        runSync(Debugger.stepOutCondition(cpu));
    }

    public void runToLine(int line) {
        int address = program.addressOfLine(line);
        if (address < 0) {
            return;
        }
        runSync(Debugger.pcEquals(address));
    }

    /** Runs without animation until the condition, a breakpoint, the end or the step limit. */
    private void runSync(Debugger.Condition cond) {
        stopRun();
        if (!ready()) {
            return;
        }
        regsBefore = cpu.registers();
        stopMessage = null;
        long before = cpu.stats.instructions;
        Debugger.Result r = Debugger.run(cpu, bpAddresses(), cond, maxSteps, true);
        log(cpu.lastTrace(), cpu.stats.instructions - before);
        applyStop(r.stop);
        fireState();
    }

    // ------------------------------------------------------------------ run / pause

    public void run() {
        if (running) {
            return;
        }
        if (!ready()) {
            return;
        }
        regsBefore = cpu.registers();
        stopMessage = null;
        running = true;
        firstChunk = true;
        runStart = cpu.stats.instructions;
        runCondition = null;
        timer = new Timer(SPEED_DELAY[speed], new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                tick();
            }
        });
        timer.setInitialDelay(0);
        timer.setCoalesce(true);
        timer.start();
        fireState();
    }

    private void tick() {
        if (!running) {
            return;
        }
        long remaining = maxSteps - (cpu.stats.instructions - runStart);
        if (remaining <= 0) {
            finishRun(Debugger.Stop.LIMIT);
            return;
        }
        long chunk = Math.min(remaining, speed == FAST ? FAST_CHUNK : 1);
        long before = cpu.stats.instructions;
        Debugger.Result r = Debugger.run(cpu, bpAddresses(), runCondition, chunk, firstChunk);
        firstChunk = false;
        log(cpu.lastTrace(), cpu.stats.instructions - before);
        if (r.stop == Debugger.Stop.LIMIT) {
            fireState();
            return;
        }
        finishRun(r.stop);
    }

    private void finishRun(Debugger.Stop stop) {
        stopTimer();
        applyStop(stop);
        fireState();
    }

    public void pause() {
        if (running) {
            stopTimer();
            stopMessage = "Paused after " + (cpu.stats.instructions - runStart) + " instructions";
            stopKind = Kind.INFO;
            fireState();
        }
    }

    private void stopTimer() {
        running = false;
        if (timer != null) {
            timer.stop();
            timer = null;
        }
    }

    private void stopRun() {
        if (running) {
            stopTimer();
        }
    }

    private void applyStop(Debugger.Stop stop) {
        switch (stop) {
            case BREAKPOINT:
                stopMessage = "Stopped at a breakpoint on line " + program.lineOfAddress(cpu.pc());
                stopKind = Kind.INFO;
                break;
            case LIMIT:
                stopMessage = "Stopped after " + maxSteps + " instructions – the program may be in an infinite loop. "
                        + "Press Run to continue, or Reset.";
                stopKind = Kind.WARN;
                break;
            case CONDITION:
                stopMessage = "Stopped at line " + program.lineOfAddress(cpu.pc());
                stopKind = Kind.INFO;
                break;
            default:
                stopMessage = null;
                break;
        }
    }

    // ------------------------------------------------------------------ trace log

    private void log(StepTrace t, long executed) {
        if (t == null) {
            return;
        }
        if (executed > 1) {
            trace.add(new TraceRow(cpu.stats.instructions - 1, 0, 0, "…", (executed - 1) + " instructions not listed", true, false));
        }
        trace.add(new TraceRow(t.index, t.pc, t.instruction.line, t.instruction.toString(),
                t.error != null ? t.error : t.effect(), false, t.error != null));
        while (trace.size() > TRACE_LIMIT) {
            trace.remove(0);
        }
    }
}
