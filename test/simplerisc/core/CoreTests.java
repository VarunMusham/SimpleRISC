package simplerisc.core;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Self-contained test runner (no JUnit needed): {@code java -cp out simplerisc.core.CoreTests}. */
public final class CoreTests {
    private static int passed, failed;

    static void check(String name, boolean ok) {
        if (ok) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL: " + name);
        }
    }

    static void eq(String name, Object expected, Object actual) {
        boolean ok = expected == null ? actual == null : expected.equals(actual);
        if (!ok) {
            System.out.println("  expected: " + expected + "\n  actual:   " + actual);
        }
        check(name, ok);
    }

    // ------------------------------------------------------------------ helpers

    static Cpu run(String src) {
        return run(src, new Cpu.Config());
    }

    static Cpu run(String src, Cpu.Config cfg) {
        Program p = Assembler.assemble(src);
        if (p.hasErrors()) {
            throw new AssertionError("assembly failed: " + p.diagnostics);
        }
        Cpu cpu = new Cpu(p, cfg);
        Debugger.run(cpu, null, null, 100000, true);
        return cpu;
    }

    static Cpu load(String src) {
        Program p = Assembler.assemble(src);
        if (p.hasErrors()) {
            throw new AssertionError("assembly failed: " + p.diagnostics);
        }
        return new Cpu(p);
    }

    static String firstError(String src) {
        for (Diagnostic d : Assembler.assemble(src).diagnostics) {
            if (d.isError()) {
                return d.message;
            }
        }
        return null;
    }

    static boolean errorContains(String src, String fragment) {
        String e = firstError(src);
        if (e == null || !e.contains(fragment)) {
            System.out.println("  source: " + src.replace("\n", "\\n") + "\n  error:  " + e + "\n  wanted: " + fragment);
            return false;
        }
        return true;
    }

    static List<String> printed(Cpu cpu) {
        List<String> l = new ArrayList<String>();
        for (Cpu.Print p : cpu.prints()) {
            l.add(p.text);
        }
        return l;
    }

    static String read(File f) throws IOException {
        return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
    }

    static int enc(String line) {
        return Encoding.encode(Assembler.assemble(line).instructions.get(0));
    }

    // ------------------------------------------------------------------ tests

    static void legacyTestcases() throws IOException {
        File dir = new File("Testcases");
        File[] files = dir.listFiles();
        Arrays.sort(files);
        int n = 0;
        for (File f : files) {
            // immediate.inp relies on the old tokenizer gluing "0x1E 1" into one number: now a syntax error
            if (!f.getName().endsWith(".inp") || f.getName().equals("immediate.inp")) {
                continue;
            }
            String expected = read(new File(dir, f.getName().replace(".inp", ".out"))).trim();
            Cpu cpu = run(read(f));
            check("legacy " + f.getName() + " halts", cpu.status() == Cpu.Status.HALTED);
            if (cpu.prints().isEmpty()) {
                check("legacy " + f.getName() + " prints something", false);
            } else {
                int last = cpu.prints().get(cpu.prints().size() - 1).value;
                eq("legacy " + f.getName(), expected, Integer.toString(last));
            }
            n++;
        }
        check("found legacy tests", n >= 8);
        check("legacy immediate.inp is reported as a syntax error",
                errorContains(read(new File(dir, "immediate.inp")), "separated by commas"));
    }

    static void examples() throws IOException {
        File dir = new File("src/simplerisc/examples");
        List<String> names = Files.readAllLines(new File(dir, "index.txt").toPath(), StandardCharsets.UTF_8);
        int n = 0;
        for (String name : names) {
            if (name.trim().isEmpty()) {
                continue;
            }
            String src = read(new File(dir, name.trim()));
            List<String> expect = new ArrayList<String>();
            boolean expectLimit = false;
            for (String line : src.split("\n")) {
                if (line.startsWith("// expect:")) {
                    expect.add(line.substring("// expect:".length()).trim());
                } else if (line.startsWith("// expect-stop: limit")) {
                    expectLimit = true;
                }
            }
            Program p = Assembler.assemble(src);
            check("example " + name + " assembles without diagnostics", p.diagnostics.isEmpty());
            check("example " + name + " has a Title", src.contains("// Title:"));
            Cpu cpu = new Cpu(p);
            Debugger.Result r = Debugger.run(cpu, null, null, 50000, true);
            if (expectLimit) {
                check("example " + name + " hits the step limit", r.stop == Debugger.Stop.LIMIT);
            } else {
                check("example " + name + " halts", r.stop == Debugger.Stop.HALTED);
                eq("example " + name + " output", expect, printed(cpu));
            }
            for (Instruction in : p.instructions) {
                int w = Encoding.encode(in);
                Instruction d = Encoding.decode(w, in.address);
                check("round trip " + name + " @" + in.address + " " + in,
                        d != null && d.op == in.op && Encoding.encode(d) == w);
            }
            n++;
        }
        check("found examples", n >= 12);
    }

    static void semantics() {
        Cpu c = run(".main:\n mov r0, -16\n lsr r1, r0, 28\n asr r2, r0, 2\n lsl r3, r0, 1\n not r4, r0\n"
                + " mov r5, 7\n div r6, r0, r5\n mod r7, r0, r5\n");
        eq("lsr is logical", 15, c.reg(1));
        eq("asr is arithmetic", -4, c.reg(2));
        eq("lsl", -32, c.reg(3));
        eq("not is bitwise complement", 15, c.reg(4));
        eq("div truncates toward zero", -2, c.reg(6));
        eq("mod keeps dividend sign", -2, c.reg(7));

        c = run(".main:\n movh r0, 0x8000\n movu r1, 0xFFFF\n mov r2, -1\n add r3, r0, r0\n");
        eq("movh", Integer.MIN_VALUE, c.reg(0));
        eq("movu", 65535, c.reg(1));
        eq("sign extension", -1, c.reg(2));
        eq("32-bit wrap-around", 0, c.reg(3));

        c = run(".main:\n mov r0, -1\n mov r1, 1\n cmp r0, r1\n");
        check("cmp is signed (-1 < 1)", !c.flagGT() && !c.flagE());
        c = run(".main:\n mov r0, 5\n cmp r0, 5\n");
        check("cmp equal", c.flagE() && !c.flagGT());
        c = run(".main:\n mov r0, 6\n cmp r0, 5\n");
        check("cmp greater", !c.flagE() && c.flagGT());

        c = run(".main:\n addu r0, r0, 0xFFFF\n");
        eq("addu zero-extends", 65535, c.reg(0));
        c = run(".main:\n addh r0, r0, 1\n");
        eq("addh shifts", 65536, c.reg(0));

        c = run(".main:\n mov r0, 0\n mov r1, 5\n div r2, r1, r0\n .print r2\n");
        eq("div by zero errors", Cpu.Status.ERROR, c.status());
        check("div by zero message", c.statusMessage().contains("Division by zero"));
        eq("div by zero leaves pc at the faulting instruction", 8, c.pc());
        eq("nothing printed after the fault", 0, c.prints().size());
        c = run(".main:\n mov r0, 0\n mod r2, r0, r0\n");
        eq("mod by zero errors", Cpu.Status.ERROR, c.status());

        c = run(".main:\n mov r0, 5\n ld r1, [r0]\n");
        eq("unaligned load errors", Cpu.Status.ERROR, c.status());
        check("alignment message", c.statusMessage().contains("multiple of 4"));
        Cpu.Config lax = new Cpu.Config();
        lax.enforceAlignment = false;
        c = run(".main:\n mov r0, 5\n mov r1, 77\n st r1, [r0]\n ld r2, [r0]\n", lax);
        eq("unaligned allowed when disabled", 77, c.reg(2));

        c = run(".main:\n mov r0, -4\n ld r1, [r0]\n");
        eq("negative address errors", Cpu.Status.ERROR, c.status());

        c = run(".main:\n mov r0, 0x1234\n movh r1, 0x1234\n st r1, [r0]\n");
        eq("memory is little endian (low byte)", 0, c.memory.readByte(0x1234));
        eq("memory is little endian (high byte)", 0x12, c.memory.readByte(0x1237));

        c = run(".main:\n mov r1, 100\n ld r2, [r1]\n");
        check("uninitialised read warns", c.lastTrace().warning != null);
        eq("uninitialised read gives 0", 0, c.reg(2));

        c = run(".main:\n mov r0, 4\n mov r1, 77\n st r1, 0[r0]\n ld r2, 0[r0]\n");
        eq("st then ld", 77, c.reg(2));
        c = run(".main:\n mov sp, 100\n mov r1, 5\n st r1, 4[sp]\n ld r2, 4[sp]\n");
        eq("sp aliases r14", 100, c.reg(14));
        eq("sp-relative addressing", 5, c.reg(2));
        c = load(".main:\n nop\n");
        eq("initial sp", Cpu.INITIAL_SP, c.reg(Cpu.SP));
        eq("initial ra is the exit address", Cpu.HALT_ADDRESS, c.reg(Cpu.RA));
    }

    static void controlFlow() {
        Cpu c = run(".main:\n mov r0, 1\n b .skip\n mov r0, 99\n.skip:\n .print r0\n");
        eq("b skips", Arrays.asList("R0 = 1"), printed(c));
        c = run(".main:\n mov r0, 3\n cmp r0, 3\n beq .y\n .print r0\n.y:\n mov r1, 8\n .print r1\n");
        eq("beq taken", Arrays.asList("R1 = 8"), printed(c));
        c = run(".main:\n mov r0, 1\n cmp r0, 3\n bgt .y\n .print r0\n.y:\n");
        eq("bgt not taken", Arrays.asList("R0 = 1"), printed(c));
        c = run("start: mov r0, 4\n.print r0\n");
        eq("label and instruction on one line", Arrays.asList("R0 = 4"), printed(c));
        c = run("loop: mov r0, 1\n b end\nend: .print r0\n");
        eq("labels without dot work in branches", Arrays.asList("R0 = 1"), printed(c));
        c = run(".MAIN:\n MOV R0, 3\n .PRINT R0\n");
        eq("case-insensitive", Arrays.asList("R0 = 3"), printed(c));

        c = run(".f:\n mov r1, 5\n ret\n.main:\n call .f\n .print r1\n");
        eq("call/ret", Arrays.asList("R1 = 5"), printed(c));
        eq("ra holds a real return address after call", 0xC, c.reg(Cpu.RA));
        c = run(".f:\n mov r1, 5\n ret\n.main:\n mov r1, 9\n ret\n");
        eq("ret from main exits", Cpu.Status.HALTED, c.status());
        check("exit message", c.statusMessage().contains("main returned"));
        c = run(".main:\n mov r0, 1\n");
        check("falling off the end halts", c.status() == Cpu.Status.HALTED && c.statusMessage().contains("end of the code"));

        c = run(".main:\n mov ra, 3\n ret\n");
        eq("ret to a bad address errors", Cpu.Status.ERROR, c.status());
        check("bad ret message mentions ra", c.statusMessage().contains("ra"));

        c = run(".main:\n mov r1, 1\n .print r1\n .print sp, ra\n");
        eq("multi-register print", Arrays.asList("R1 = 1", "SP = 5000", "RA = -1"), printed(c));
    }

    static void encoding() {
        eq("mov r1, 5", 0x4C400005, enc("mov r1, 5"));
        eq("add r3, r1, r2", 0x00C48000, enc("add r3, r1, r2"));
        eq("sub r3, r1, 4", 0x0CC40004, enc("sub r3, r1, 4"));
        eq("cmp r1, r2", 0x28048000, enc("cmp r1, r2"));
        eq("movh r1, 3", 0x4C420003, enc("movh r1, 3"));
        eq("ld r2, 8[r1]", 0x74840008, enc("ld r2, 8[r1]"));
        eq("st negative offset", 0x7C84_0000 | 0x3FFFC, enc("st r2, -4[r1]"));
        eq("nop", 13 << 27, enc("nop"));
        eq("ret", 20 << 27, enc("ret"));
        Program p = Assembler.assemble(".a:\n nop\n b .a\n");
        eq("backward branch offset", 0x97FFFFFF, Encoding.encode(p.instructions.get(1)));
        Instruction d = Encoding.decode(0x97FFFFFF, 4);
        eq("decoded branch target", 0, d.target);
        eq("decoded opcode", Opcode.B, d.op);
        Instruction mov = Encoding.decode(0x4C420003, 0);
        eq("decode movh", "movh r1, 3", mov.toString());
        eq("decode ld", "ld r2, 8[r1]", Encoding.decode(0x74840008, 0).toString());
        eq("decode negative imm", -5, Encoding.decode(enc("mov r1, -5"), 0).imm);
        check("unknown opcode decodes to null", Encoding.decode(30 << 27, 0) == null);
        eq("grouped binary", "01001 1 0001 0000 00 0000000000000101",
                Encoding.groupedBinary(Assembler.assemble("mov r1, 5").instructions.get(0)));
    }

    static void undo() {
        String src = ".f:\n add r2, r0, r4\n ret\n.main:\n mov r0, 11\n mov r4, 24\n mov sp, 100\n st r4, 0[sp]\n"
                + " call .f\n cmp r2, 35\n beq .eq\n nop\n.eq:\n ld r5, 0[sp]\n .print r5\n";
        Program p = Assembler.assemble(src);
        Cpu cpu = new Cpu(p);
        List<String> snaps = new ArrayList<String>();
        snaps.add(snapshot(cpu));
        int steps = 0;
        while (cpu.isRunnable() && steps < 100) {
            cpu.step();
            steps++;
            snaps.add(snapshot(cpu));
        }
        check("program ran to completion", cpu.status() == Cpu.Status.HALTED);
        for (int i = steps - 1; i >= 0; i--) {
            StepTrace t = cpu.stepBack();
            eq("step back to state " + i, snaps.get(i), snapshot(cpu));
            if (i > 0) {
                check("trace after step back describes the previous instruction", t != null && t.index == i);
            } else {
                check("no trace at the initial state", t == null);
            }
        }
        check("cannot step back past the start", !cpu.canStepBack() && cpu.stepBack() == null);
        // and forward again gives the same final state
        while (cpu.isRunnable()) {
            cpu.step();
        }
        eq("replay reaches the same end state", snaps.get(snaps.size() - 1), snapshot(cpu));
    }

    static String snapshot(Cpu c) {
        StringBuilder sb = new StringBuilder();
        sb.append(Arrays.toString(c.registers())).append(" pc=").append(c.pc()).append(" E=").append(c.flagE())
                .append(" GT=").append(c.flagGT()).append(" status=").append(c.status());
        for (int a : c.memory.definedWordAddresses()) {
            sb.append(" [").append(a).append("]=").append(c.memory.readWord(a)).append("/").append(c.memory.isWordDefined(a));
        }
        sb.append(" prints=").append(c.prints().size()).append(" depth=").append(c.callDepth());
        Cpu.Stats s = c.stats;
        sb.append(" stats=").append(s.instructions).append(",").append(s.loads).append(",").append(s.stores).append(",")
                .append(s.branchesTaken).append(",").append(s.branchesNotTaken).append(",").append(s.calls).append(",")
                .append(s.returns).append(",").append(s.maxCallDepth).append(",").append(s.minSp).append(Arrays.toString(s.perOpcode));
        return sb.toString();
    }

    static void undoAfterError() {
        Cpu c = load(".main:\n mov r0, 1\n mov r1, 0\n div r2, r0, r1\n");
        while (c.isRunnable()) {
            c.step();
        }
        eq("stops with error", Cpu.Status.ERROR, c.status());
        check("trace carries the error", c.lastTrace().error != null);
        c.stepBack();
        eq("step back from an error re-arms the cpu", Cpu.Status.READY, c.status());
        eq("step back from an error undoes the previous instruction", 4, c.pc());
    }

    static void debugger() {
        String src = ".f:\n add r1, r1, 1\n mov r9, ra\n call .g\n mov ra, r9\n ret\n.g:\n add r1, r1, 10\n ret\n"
                + ".main:\n call .f\n mov r2, 1\n mov r3, 2\n";
        Cpu c = load(src);
        int main = c.program.labelAddress("main");
        int mov2 = main + 4, mov3 = main + 8;
        eq("starts at main", main, c.pc());
        Debugger.Condition over = Debugger.stepOverCondition(c);
        check("step over on a call has a condition", over != null);
        Debugger.Result r = Debugger.run(c, null, over, 1000, true);
        eq("step over stops after the callee returned", Debugger.Stop.CONDITION, r.stop);
        eq("pc after step over", mov2, c.pc());
        eq("callee ran", 11, c.reg(1));
        eq("call depth back to 0", 0, c.callDepth());

        c = load(src);
        c.step(); // call .f
        eq("inside f", 1, c.callDepth());
        eq("frame knows its callee", 0, c.callStack().get(0).callee);
        c.step(); // add
        c.step(); // mov r9, ra
        c.step(); // call .g
        eq("nested depth", 2, c.callDepth());
        r = Debugger.run(c, null, Debugger.stepOutCondition(c), 1000, true);
        eq("step out stops", Debugger.Stop.CONDITION, r.stop);
        eq("step out leaves g only", 1, c.callDepth());
        eq("step out pc is the instruction after the call in f", 12, c.pc());
        check("step over a non-call has no condition", Debugger.stepOverCondition(c) == null);

        c = load(src);
        Set<Integer> bps = new HashSet<Integer>(Arrays.asList(mov3));
        r = Debugger.run(c, bps, null, 1000, true);
        eq("breakpoint stops", Debugger.Stop.BREAKPOINT, r.stop);
        eq("pc at breakpoint", mov3, c.pc());
        r = Debugger.run(c, bps, null, 1000, true);
        eq("continuing from a breakpoint makes progress", Debugger.Stop.HALTED, r.stop);
        c = load(src);
        c.step();
        r = Debugger.run(c, new HashSet<Integer>(Arrays.asList(c.pc())), null, 1000, false);
        eq("breakpoint on the current instruction stops immediately when not skipped", 0L, r.steps);

        c = load(src);
        r = Debugger.run(c, null, Debugger.pcEquals(mov3), 1000, true);
        eq("run to address", mov3, c.pc());

        c = load(".main:\n b .main\n");
        r = Debugger.run(c, null, null, 500, true);
        eq("infinite loop hits the budget", Debugger.Stop.LIMIT, r.stop);
        eq("budget respected", 500L, r.steps);
        eq("stats counted", 500L, c.stats.instructions);
    }

    static void statsAndTrace() {
        Cpu c = run(".main:\n mov r0, 0x100\n mov r1, 5\n st r1, 0[r0]\n ld r2, 0[r0]\n cmp r2, 5\n beq .x\n nop\n.x:\n call .f\n b .end\n.f:\n ret\n.end:\n");
        eq("instruction count", 9L, c.stats.instructions);
        eq("loads", 1L, c.stats.loads);
        eq("stores", 1L, c.stats.stores);
        eq("branches taken (beq, b)", 2L, c.stats.branchesTaken);
        eq("calls", 1L, c.stats.calls);
        eq("returns", 1L, c.stats.returns);
        eq("ideal pipeline cycles", 13L, c.stats.pipelinedCycles());

        Cpu t = load(".main:\n mov r1, 7\n mov r2, 5\n add r3, r1, r2\n");
        t.step();
        t.step();
        StepTrace tr = t.step();
        eq("ALU stage text", "ALU: 7 + 5 = 12 (0xC)", tr.execute());
        eq("writeback", "r3 ← 12", tr.writeback());
        eq("regWritten", 3, tr.regWritten);
        check("fetch mentions the machine word", tr.fetch().contains(String.format("0x%08X", tr.word)));
        check("operands mention register values", tr.operands().contains("r1 = 7") && tr.operands().contains("r2 = 5"));
        check("english mentions the destination", tr.english().contains("r3"));
        Cpu m = load(".main:\n mov r0, 8\n mov r1, 9\n st r1, 4[r0]\n");
        m.step();
        m.step();
        tr = m.step();
        eq("store memory stage", "Write 9 to word at 0xC", tr.memoryStage());
        eq("store address", 12, tr.memAddress);
    }

    static void assemblerDiagnostics() {
        check("unknown instruction suggests a fix", errorContains(".main:\n movv r1, 5\n", "Did you mean 'mov'"));
        check("missing operand", errorContains("mov r1\n", "needs 2 operands"));
        check("too many operands", errorContains("add r1, r2, r3, r4\n", "needs 3 operands"));
        check("bad register", errorContains("mov r16, 1\n", "does not exist"));
        check("not a register", errorContains("mov x1, 1\n", "not a register"));
        check("number where register expected", errorContains("add r1, 5, r2\n", "Expected a register"));
        check("immediate too big", errorContains("mov r1, 70000\n", "out of range"));
        check("immediate hint mentions u", errorContains("mov r1, 0xFFFF\n", "'u' form"));
        check("undefined label", errorContains("b .nowhere\n", "'.nowhere' is not defined"));
        check("label typo suggestion", errorContains(".loop:\n nop\n b .lop\n", "Did you mean '.loop'"));
        check("duplicate label", errorContains(".a:\n nop\n.a:\n nop\n", "already defined on line 1"));
        check("memory operand syntax", errorContains("ld r1, r2\n", "offset[reg]"));
        check("bad offset", errorContains("ld r1, x[r2]\n", "not a valid offset"));
        check("offset range", errorContains("ld r1, 200000[r2]\n", "18-bit"));
        check("missing comma", errorContains("mov r1 5\n", "separated by commas"));
        check("extra comma", errorContains("add r1, r2,\n", "Empty operand"));
        check("ret with operand", errorContains("ret r1\n", "takes no operands"));
        check("label without colon", errorContains(".loop\n nop\n", "needs a ':'"));
        check("print needs a register", errorContains(".print\n", "needs a register"));

        Program ok = Assembler.assemble(".main: // c1\n mov r1, 5 // c2\n /* block\n comment */ mov r2, 6 @ c3\n ; full line\n mov r3, 'a'\n mov r4, 0b101\n mov r5, -0x10\n");
        check("comment styles and literals assemble", !ok.hasErrors());
        eq("char literal", 97, ok.instructions.get(2).imm);
        eq("binary literal", 5, ok.instructions.get(3).imm);
        eq("negative hex", -16, ok.instructions.get(4).imm);
        eq("line numbers are preserved around block comments", 4, ok.instructions.get(1).line);

        Program w = Assembler.assemble("movu r1, r2\n");
        check("modifier on register operand is only a warning", !w.hasErrors() && w.diagnostics.size() == 1);

        Program e = Assembler.assemble("mov r1, 5\n  add r1, r2, bogus\n");
        Diagnostic d = e.diagnostics.get(0);
        eq("diagnostic line", 2, d.line);
        eq("diagnostic column start", 14, d.startCol);
        eq("diagnostic column end", 19, d.endCol);

        check("empty program is a warning, not an error", !Assembler.assemble("// nothing\n").hasErrors());
        Program lab = Assembler.assemble(".a:\n nop\n.b: .c:\n nop\n nop\n");
        eq("label addresses", 4, lab.labelAddress("c").intValue());
        eq("dot optional in lookup", 0, lab.labelAddress(".A").intValue());
        eq("describeAddress at a label", ".b", lab.describeAddress(4));
        eq("describeAddress past a label", ".b+4", lab.describeAddress(8));
        eq("describeAddress of exit", "(exit)", lab.describeAddress(Cpu.HALT_ADDRESS));
        eq("addressOfLine", 4, lab.addressOfLine(3));
        eq("lineOfAddress", 4, lab.lineOfAddress(4));
    }

    static void memoryApi() {
        Memory m = new Memory();
        m.writeWord(8, 0x01020304);
        m.writeWord(16, 7);
        eq("readByte 0", 4, m.readByte(8));
        eq("readByte 3", 1, m.readByte(11));
        eq("readWord", 0x01020304, m.readWord(8));
        check("word defined", m.isWordDefined(8) && !m.isWordDefined(9));
        eq("sorted word addresses", Arrays.asList(8, 16), m.definedWordAddresses());
        m.writeByte(33, 5);
        eq("a stray byte defines its whole word row", Arrays.asList(8, 16, 32), m.definedWordAddresses());
        check("but the word is not fully defined", !m.isWordDefined(32));
    }

    public static void main(String[] args) throws Exception {
        legacyTestcases();
        examples();
        semantics();
        controlFlow();
        encoding();
        undo();
        undoAfterError();
        debugger();
        statsAndTrace();
        assemblerDiagnostics();
        memoryApi();
        System.out.println(passed + " checks passed, " + failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }
}
