package simplerisc.ui;

import java.util.List;
import javax.swing.SwingUtilities;
import simplerisc.core.Cpu;

/** Headless tests of the UI controller ({@link Machine}) and helpers: {@code java -Djava.awt.headless=true ...UiTests}. */
public final class UiTests {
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

    static void edt(Runnable r) throws Exception {
        SwingUtilities.invokeAndWait(r);
    }

    static boolean waitFor(Machine m, long timeoutMs) throws Exception {
        long end = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < end) {
            final boolean[] running = new boolean[1];
            edt(new Runnable() {
                @Override
                public void run() {
                    running[0] = m.isRunning();
                }
            });
            if (!running[0]) {
                return true;
            }
            Thread.sleep(20);
        }
        return false;
    }

    static Machine machine(final String src) throws Exception {
        final Machine m = new Machine();
        edt(new Runnable() {
            @Override
            public void run() {
                m.setSource(src);
            }
        });
        return m;
    }

    static void stepping() throws Exception {
        final Machine m = machine(".main:\n mov r1, 5\n mov r2, 6\n add r3, r1, r2\n .print r3\n");
        edt(new Runnable() {
            @Override
            public void run() {
                m.step();
                m.step();
                m.step();
            }
        });
        eq("three steps executed", 3L, m.cpu().stats.instructions);
        check("only the destination register is highlighted", m.changedRegisters()[3] && !m.changedRegisters()[1]);
        eq("trace has a row per step", 3, m.trace().size());
        eq("current line is the next instruction", 5, m.currentLine());
        edt(new Runnable() {
            @Override
            public void run() {
                m.stepBack();
            }
        });
        eq("step back restores r3", 0, m.cpu().reg(3));
        check("restored register is highlighted", m.changedRegisters()[3]);
        eq("step back removes the trace row", 2, m.trace().size());
        edt(new Runnable() {
            @Override
            public void run() {
                m.step();
                m.step();
            }
        });
        eq("output after finishing", "R3 = 11", m.cpu().prints().get(0).text);
        check("finished status is OK", m.statusKind() == Machine.Kind.OK);
        edt(new Runnable() {
            @Override
            public void run() {
                m.reset();
            }
        });
        eq("reset clears the trace", 0, m.trace().size());
        eq("reset clears registers", 0, m.cpu().reg(3));
        eq("reset goes back to the start", 0L, m.cpu().stats.instructions);
    }

    static void breakpointsAndRun() throws Exception {
        final Machine m = machine(".main:\n mov r0, 0\n.loop:\n add r0, r0, 1\n cmp r0, 5\n bgt .done\n b .loop\n.done:\n .print r0\n");
        edt(new Runnable() {
            @Override
            public void run() {
                m.toggleBreakpoint(8);
                m.run();
            }
        });
        check("run finishes", waitFor(m, 5000));
        eq("a breakpoint on a label line stops at the next instruction", 9, m.currentLine());
        check("status mentions the breakpoint", m.statusText().contains("breakpoint"));
        eq("breakpoint hit before printing", 0, m.cpu().prints().size());
        edt(new Runnable() {
            @Override
            public void run() {
                m.run();
            }
        });
        check("second run finishes", waitFor(m, 5000));
        eq("program completed", Cpu.Status.HALTED, m.cpu().status());
        eq("printed value", "R0 = 6", m.cpu().prints().get(0).text);
        edt(new Runnable() {
            @Override
            public void run() {
                m.toggleBreakpoint(8);
            }
        });
        check("breakpoint removed", m.breakpointLines().isEmpty());
    }

    static void stepLimit() throws Exception {
        final Machine m = machine(".main:\n b .main\n");
        edt(new Runnable() {
            @Override
            public void run() {
                m.setMaxSteps(5000);
                m.run();
            }
        });
        check("infinite loop is stopped", waitFor(m, 5000));
        check("limit message", m.statusText().contains("infinite loop"));
        check("limit is a warning", m.statusKind() == Machine.Kind.WARN);
        eq("exactly the budget was executed", 5000L, m.cpu().stats.instructions);
        edt(new Runnable() {
            @Override
            public void run() {
                m.run();
            }
        });
        check("run can continue", waitFor(m, 5000));
        eq("another budget executed", 10000L, m.cpu().stats.instructions);
    }

    static void pause() throws Exception {
        final Machine m = machine(".main:\n b .main\n");
        edt(new Runnable() {
            @Override
            public void run() {
                m.setSpeed(3); // 10 instructions per second
                m.run();
            }
        });
        Thread.sleep(550);
        edt(new Runnable() {
            @Override
            public void run() {
                check("running while animating", m.isRunning());
                m.pause();
            }
        });
        check("paused", !m.isRunning());
        long n = m.cpu().stats.instructions;
        check("a few instructions ran slowly (" + n + ")", n >= 2 && n <= 12);
        check("pause message", m.statusText().contains("Paused"));
    }

    static void overOutAndRunTo() throws Exception {
        final String src = ".f:\n add r1, r1, 1\n mov r9, ra\n call .g\n mov ra, r9\n ret\n.g:\n add r1, r1, 10\n ret\n"
                + ".main:\n call .f\n mov r2, 1\n mov r3, 2\n";
        Machine m = machine(src);
        final Machine m1 = m;
        edt(new Runnable() {
            @Override
            public void run() {
                m1.stepOver();
            }
        });
        eq("step over a call", 11, m.cpu().reg(1));
        eq("lands on the next line", 12, m.currentLine());
        eq("trace shows a gap row and the last step", 2, m.trace().size());
        check("gap row flagged", m.trace().get(0).gap);

        m = machine(src);
        final Machine m2 = m;
        edt(new Runnable() {
            @Override
            public void run() {
                m2.step();
                m2.step();
                m2.step();
                m2.step();
                m2.stepOut();
            }
        });
        eq("step out of g returns into f", 1, m.cpu().callDepth());
        edt(new Runnable() {
            @Override
            public void run() {
                m2.stepOut();
            }
        });
        eq("step out of f returns to main", 0, m.cpu().callDepth());
        eq("main continues after the call", 12, m.currentLine());

        m = machine(src);
        final Machine m3 = m;
        edt(new Runnable() {
            @Override
            public void run() {
                m3.runToLine(13);
            }
        });
        eq("run to line", 13, m.currentLine());
        eq("run to line message", "Stopped at line 13", m.statusText());

        m = machine(".main:\n call .spin\n.spin:\n b .spin\n");
        final Machine m4 = m;
        edt(new Runnable() {
            @Override
            public void run() {
                m4.setMaxSteps(2000);
                m4.stepOver();
            }
        });
        check("step over an endless callee gives up", m.statusText().contains("infinite loop"));
    }

    static void editingAndErrors() throws Exception {
        final Machine m = machine(".main:\n mov r1, 5\n add r3, r1, r2\n .print r3\n");
        edt(new Runnable() {
            @Override
            public void run() {
                m.step();
                m.setRegister(2, 100);
                m.step();
            }
        });
        eq("edited register is used", 105, m.cpu().reg(3));
        check("editing discards undo history", m.cpu().canStepBack());

        final Machine bad = machine(".main:\n mov r1\n");
        edt(new Runnable() {
            @Override
            public void run() {
                bad.step();
                bad.run();
            }
        });
        eq("nothing executes with assembly errors", 0L, bad.cpu().stats.instructions);
        check("status reports the errors", bad.statusText().contains("1 error"));
        eq("no current line while there are errors", 0, bad.currentLine());
        check("not running", !bad.isRunning());

        final Machine rt = machine(".main:\n mov r1, 1\n mov r2, 0\n mod r3, r1, r2\n");
        edt(new Runnable() {
            @Override
            public void run() {
                rt.run();
            }
        });
        check("runtime error ends the run", waitFor(rt, 3000));
        check("runtime error status", rt.statusText().startsWith("Runtime error"));
        eq("error line is highlighted", 4, rt.currentLine());
        check("error flagged in the trace", rt.trace().get(rt.trace().size() - 1).error);
    }

    static void helpers() {
        eq("parse decimal", Integer.valueOf(42), Fmt.parse("42"));
        eq("parse negative", Integer.valueOf(-7), Fmt.parse(" -7 "));
        eq("parse hex", Integer.valueOf(255), Fmt.parse("0xFF"));
        eq("parse unsigned 32-bit hex", Integer.valueOf(-1), Fmt.parse("0xFFFFFFFF"));
        eq("parse binary", Integer.valueOf(5), Fmt.parse("0b101"));
        check("parse rejects text", Fmt.parse("abc") == null);
        check("parse rejects too large", Fmt.parse("0x1FFFFFFFF") == null);
        eq("hex format", "0x0000002A", Fmt.hex(42));
        eq("unsigned format", "4294967295", Fmt.value(-1, Fmt.Mode.UNSIGNED));
        eq("binary format", "00000000 00000000 00000000 00000101", Fmt.binary(5));
        eq("little-endian bytes", "78 56 34 12", Fmt.bytesLE(0x12345678));
        eq("exit address", "exit", Fmt.addr(-1));

        List<Examples.Example> ex = Examples.all();
        check("examples are bundled", ex.size() >= 12);
        for (Examples.Example e : ex) {
            check("example has a title: " + e.file, !e.title.equals(e.file));
            check("example has a description: " + e.file, !e.about.isEmpty());
            check("example header is stripped: " + e.file, !e.source.contains("// expect") && !e.source.startsWith("// Title"));
            check("example still starts with code or a comment: " + e.file, !e.source.trim().isEmpty());
        }
        check("reference knows addu", IsaReference.tooltip("addu").contains("unsigned"));
        check("reference knows .print", IsaReference.find(".print") != null);
        check("reference ignores junk", IsaReference.find("frobnicate") == null);
    }

    public static void main(String[] args) throws Exception {
        helpers();
        stepping();
        breakpointsAndRun();
        stepLimit();
        pause();
        overOutAndRunTo();
        editingAndErrors();
        System.out.println(passed + " checks passed, " + failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }
}
