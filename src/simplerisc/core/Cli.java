package simplerisc.core;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

/**
 * Headless runner, handy for labs and for auto-checking student programs.
 * <pre>
 *   java -cp out simplerisc.core.Cli [options] program.asm
 * </pre>
 * Exit status: 0 = finished, 1 = assembler errors, 2 = runtime error, 3 = step limit reached, 4 = usage / I-O error.
 */
public final class Cli {
    private Cli() {
    }

    private static final String USAGE =
            "Usage: Cli [options] program.asm\n"
            + "  --listing        print the machine-code listing and exit\n"
            + "  --trace          print one line per executed instruction\n"
            + "  --stages         print the IF/OF/EX/MA/RW explanation for every instruction\n"
            + "  --regs           print the registers when the program ends\n"
            + "  --stats          print execution statistics when the program ends\n"
            + "  --max-steps N    stop after N instructions (default 1000000)\n"
            + "  --no-align       allow unaligned ld/st\n";

    public static void main(String[] args) {
        PrintStream out = System.out, err = System.err;
        try {
            out = new PrintStream(System.out, true, "UTF-8");
            err = new PrintStream(System.err, true, "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            // keep the default streams
        }
        System.exit(run(args, out, err));
    }

    public static int run(String[] args, PrintStream out, PrintStream err) {
        boolean listing = false, trace = false, stages = false, regs = false, stats = false;
        long maxSteps = 1000000;
        Cpu.Config cfg = new Cpu.Config();
        String file = null;
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if (a.equals("--listing")) {
                listing = true;
            } else if (a.equals("--trace")) {
                trace = true;
            } else if (a.equals("--stages")) {
                stages = true;
            } else if (a.equals("--regs")) {
                regs = true;
            } else if (a.equals("--stats")) {
                stats = true;
            } else if (a.equals("--no-align")) {
                cfg.enforceAlignment = false;
            } else if (a.equals("--max-steps") && i + 1 < args.length) {
                try {
                    maxSteps = Long.parseLong(args[++i]);
                } catch (NumberFormatException e) {
                    err.println("Bad --max-steps value");
                    return 4;
                }
            } else if (a.startsWith("--")) {
                err.print(USAGE);
                return 4;
            } else {
                file = a;
            }
        }
        if (file == null) {
            err.print(USAGE);
            return 4;
        }
        String source;
        try {
            source = new String(Files.readAllBytes(Paths.get(file)), StandardCharsets.UTF_8);
        } catch (IOException e) {
            err.println("Cannot read " + file + ": " + e.getMessage());
            return 4;
        }
        Program p = Assembler.assemble(source);
        for (Diagnostic d : p.diagnostics) {
            err.println(file + ":" + d.line + ":" + (d.startCol + 1) + ": " + d);
        }
        if (p.hasErrors()) {
            return 1;
        }
        if (listing) {
            printListing(p, out);
            return 0;
        }
        Cpu cpu = new Cpu(p, cfg);
        int shownPrints = 0;
        long steps = 0;
        while (cpu.isRunnable() && steps < maxSteps) {
            StepTrace t = cpu.step();
            steps++;
            if (t == null) {
                break;
            }
            if (trace) {
                out.println(String.format("%6d  %s  %-26s ; %s", t.index, Cpu.addr(t.pc), t.instruction,
                        t.error != null ? "ERROR " + t.error : t.effect()));
            }
            if (stages) {
                out.println("#" + t.index + " " + Cpu.addr(t.pc) + "  " + t.instruction + "   (" + t.english() + ")");
                out.println("   IF: " + t.fetch());
                out.println("   OF: " + t.operands());
                out.println("   EX: " + t.execute());
                out.println("   MA: " + t.memoryStage());
                out.println("   RW: " + t.writeback());
            }
            if (t.warning != null) {
                err.println("warning (line " + t.instruction.line + "): " + t.warning);
            }
            List<Cpu.Print> pr = cpu.prints();
            while (shownPrints < pr.size()) {
                out.println(pr.get(shownPrints++).text);
            }
        }
        int code = 0;
        if (cpu.status() == Cpu.Status.ERROR) {
            err.println("Runtime error: " + cpu.statusMessage());
            code = 2;
        } else if (cpu.status() == Cpu.Status.READY) {
            err.println("Stopped after " + maxSteps + " instructions (infinite loop?). Use --max-steps to raise the limit.");
            code = 3;
        } else {
            err.println(cpu.statusMessage());
        }
        if (regs) {
            for (int r = 0; r < Cpu.NUM_REGS; r++) {
                out.println(String.format("%-3s = %11d  0x%08X", Instruction.regName(r), cpu.reg(r), cpu.reg(r)));
            }
            out.println("PC  = " + Cpu.addr(cpu.pc()) + "   E=" + (cpu.flagE() ? 1 : 0) + " GT=" + (cpu.flagGT() ? 1 : 0));
        }
        if (stats) {
            Cpu.Stats s = cpu.stats;
            out.println("instructions=" + s.instructions + " loads=" + s.loads + " stores=" + s.stores
                    + " branches(taken/not)=" + s.branchesTaken + "/" + s.branchesNotTaken
                    + " calls=" + s.calls + " maxCallDepth=" + s.maxCallDepth);
        }
        return code;
    }

    private static void printListing(Program p, PrintStream out) {
        out.println("addr    word       binary fields                               source");
        for (Instruction in : p.instructions) {
            String label = p.labelAt(in.address);
            if (label != null) {
                out.println("." + label + ":");
            }
            out.println(String.format("0x%04X  0x%08X  %-42s  %s", in.address, Encoding.encode(in),
                    Encoding.groupedBinary(in), in));
        }
        out.println("entry point: " + Cpu.addr(p.entry));
    }
}
