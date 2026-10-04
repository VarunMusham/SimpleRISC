package simplerisc.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The result of assembling a source text: instructions, labels and diagnostics. */
public final class Program {
    public final String source;
    public final List<Instruction> instructions;
    public final List<Diagnostic> diagnostics;
    /** Label (upper-case, without the leading '.') to byte address. */
    private final Map<String, Integer> labels;
    /** Label as written by the user, by upper-case name. */
    private final Map<String, String> labelNames;
    /** First label defined at an address (the "function name" shown in call stacks). */
    private final Map<Integer, String> addressLabels = new LinkedHashMap<Integer, String>();
    public final int entry;

    Program(String source, List<Instruction> instructions, Map<String, Integer> labels,
            Map<String, String> labelNames, List<Diagnostic> diagnostics) {
        this.source = source;
        this.instructions = Collections.unmodifiableList(new ArrayList<Instruction>(instructions));
        this.labels = labels;
        this.labelNames = labelNames;
        this.diagnostics = Collections.unmodifiableList(new ArrayList<Diagnostic>(diagnostics));
        for (Map.Entry<String, Integer> e : labels.entrySet()) {
            if (!addressLabels.containsKey(e.getValue())) {
                addressLabels.put(e.getValue(), labelNames.get(e.getKey()));
            }
        }
        Integer main = labels.get("MAIN");
        this.entry = main != null ? main : 0;
    }

    public boolean hasErrors() {
        for (Diagnostic d : diagnostics) {
            if (d.isError()) {
                return true;
            }
        }
        return false;
    }

    public int size() {
        return instructions.size();
    }

    /** Address just past the last instruction. */
    public int endAddress() {
        return instructions.size() * 4;
    }

    /** The instruction at a byte address, or null when the address is not the start of an instruction. */
    public Instruction at(int address) {
        if (address < 0 || (address & 3) != 0 || address >= endAddress()) {
            return null;
        }
        return instructions.get(address >> 2);
    }

    public Integer labelAddress(String name) {
        return labels.get(Assembler.normalizeLabel(name));
    }

    /** Label (without dot) that names this address, or null. */
    public String labelAt(int address) {
        return addressLabels.get(address);
    }

    public Map<String, Integer> labels() {
        Map<String, Integer> out = new LinkedHashMap<String, Integer>();
        for (Map.Entry<String, Integer> e : labels.entrySet()) {
            out.put(labelNames.get(e.getKey()), e.getValue());
        }
        return out;
    }

    /** Address of the first instruction on or after the given 1-based source line, or -1. */
    public int addressOfLine(int line) {
        for (Instruction in : instructions) {
            if (in.line >= line) {
                return in.address;
            }
        }
        return -1;
    }

    /** Source line of the instruction at the address (0 if none). */
    public int lineOfAddress(int address) {
        Instruction in = at(address);
        return in == null ? 0 : in.line;
    }

    /** "label+offset" style description of a code address, e.g. {@code .loop} or {@code .foo+8}. */
    public String describeAddress(int address) {
        if (address == Cpu.HALT_ADDRESS) {
            return "(exit)";
        }
        String best = null;
        int bestAddr = -1;
        for (Map.Entry<Integer, String> e : addressLabels.entrySet()) {
            if (e.getKey() <= address && e.getKey() > bestAddr) {
                best = e.getValue();
                bestAddr = e.getKey();
            }
        }
        if (best == null) {
            return String.format("0x%04X", address);
        }
        return "." + best + (address == bestAddr ? "" : "+" + (address - bestAddr));
    }
}
