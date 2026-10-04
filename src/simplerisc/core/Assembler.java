package simplerisc.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import simplerisc.core.Diagnostic.Severity;
import simplerisc.core.Opcode.Format;
import simplerisc.core.Opcode.Modifier;

/**
 * Two-pass assembler: turns source text into a {@link Program}.
 * It never throws on bad input; problems are reported as {@link Diagnostic}s with line and column.
 *
 * <p>Syntax (a superset of the original emulator's):
 * <ul>
 *   <li>labels: {@code .loop:} or {@code loop:} (the leading dot is optional everywhere), optionally followed by an instruction</li>
 *   <li>comments: {@code // ...}, {@code @ ...}, {@code ; ...} and {@code /* ... *&#47;}</li>
 *   <li>registers {@code r0..r15}, {@code sp} (= r14), {@code ra} (= r15)</li>
 *   <li>immediates: decimal, {@code 0x..}, {@code 0b..}, {@code 'c'}, optional sign</li>
 *   <li>memory operands: {@code imm[reg]} or {@code [reg]}</li>
 * </ul>
 */
public final class Assembler {
    private static final Pattern LABEL_DEF = Pattern.compile("^\\s*(\\.?[A-Za-z_][A-Za-z0-9_$.]*)\\s*:");
    private static final Pattern LABEL_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_$.]*");
    private static final Pattern REG = Pattern.compile("(?i)r(\\d+)|sp|ra");
    private static final Pattern MEM = Pattern.compile("^(.*?)\\[(.*)\\]\\s*$");

    private static final class Operand {
        final String text;
        final int start, end;

        Operand(String text, int start, int end) {
            this.text = text;
            this.start = start;
            this.end = end;
        }
    }

    private static final class Pending {
        final int index;
        final Operand operand;
        final String name;
        final int line;

        Pending(int index, Operand operand, String name, int line) {
            this.index = index;
            this.operand = operand;
            this.name = name;
            this.line = line;
        }
    }

    private final List<Instruction> out = new ArrayList<Instruction>();
    private final List<Diagnostic> diags = new ArrayList<Diagnostic>();
    private final Map<String, Integer> labels = new LinkedHashMap<String, Integer>();
    private final Map<String, String> labelNames = new HashMap<String, String>();
    private final Map<String, Integer> labelLines = new HashMap<String, Integer>();
    private final List<Pending> pending = new ArrayList<Pending>();
    private boolean inBlockComment;

    private Assembler() {
    }

    public static Program assemble(String source) {
        return new Assembler().run(source);
    }

    /**
     * Returns the source lines with every comment replaced by spaces (same length), using exactly the
     * comment rules of the assembler. Used by the editor for syntax colouring.
     */
    public static String[] maskComments(String source) {
        Assembler a = new Assembler();
        String[] lines = source.split("\r?\n", -1);
        String[] masked = new String[lines.length];
        for (int i = 0; i < lines.length; i++) {
            masked[i] = a.stripComments(lines[i]);
        }
        return masked;
    }

    public static String normalizeLabel(String name) {
        String n = name.trim();
        if (n.startsWith(".")) {
            n = n.substring(1);
        }
        return n.toUpperCase();
    }

    private Program run(String source) {
        String[] lines = source.split("\r?\n", -1);
        for (int i = 0; i < lines.length; i++) {
            assembleLine(lines[i], i + 1);
        }
        for (Pending p : pending) {
            Integer target = labels.get(p.name);
            Instruction in = out.get(p.index);
            if (target == null) {
                error(p.line, p.operand, "Label '" + p.operand.text + "' is not defined"
                        + suggest(p.name, labels.keySet(), true));
            } else {
                out.set(p.index, in.withTarget(target));
            }
        }
        if (out.isEmpty() && !hasError()) {
            diags.add(new Diagnostic(Severity.WARNING, 1, 0, 1, "The program contains no instructions"));
        }
        return new Program(source, out, labels, labelNames, diags);
    }

    private boolean hasError() {
        for (Diagnostic d : diags) {
            if (d.isError()) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ line level

    private String stripComments(String raw) {
        char[] c = raw.toCharArray();
        int i = 0;
        while (i < c.length) {
            if (inBlockComment) {
                if (c[i] == '*' && i + 1 < c.length && c[i + 1] == '/') {
                    c[i] = ' ';
                    c[i + 1] = ' ';
                    i += 2;
                    inBlockComment = false;
                } else {
                    c[i++] = ' ';
                }
            } else if (c[i] == '\'') {
                int close = raw.indexOf('\'', i + (i + 1 < c.length && c[i + 1] == '\\' ? 3 : 2));
                i = close < 0 ? i + 1 : close + 1;
            } else if (c[i] == '/' && i + 1 < c.length && c[i + 1] == '*') {
                inBlockComment = true;
                c[i] = ' ';
                c[i + 1] = ' ';
                i += 2;
            } else if ((c[i] == '/' && i + 1 < c.length && c[i + 1] == '/') || c[i] == '@' || c[i] == ';') {
                for (; i < c.length; i++) {
                    c[i] = ' ';
                }
            } else {
                i++;
            }
        }
        return new String(c);
    }

    private void assembleLine(String raw, int line) {
        String code = stripComments(raw);
        int pos = 0;
        while (true) {
            Matcher m = LABEL_DEF.matcher(code.substring(pos));
            if (!m.find()) {
                break;
            }
            defineLabel(m.group(1), line, pos + m.start(1), pos + m.end(1));
            pos += m.end();
        }
        while (pos < code.length() && Character.isWhitespace(code.charAt(pos))) {
            pos++;
        }
        if (pos >= code.length() || code.substring(pos).trim().isEmpty()) {
            return;
        }
        int mEnd = pos;
        while (mEnd < code.length() && !Character.isWhitespace(code.charAt(mEnd))) {
            mEnd++;
        }
        String mnemonic = code.substring(pos, mEnd);
        Operand mnemonicOp = new Operand(mnemonic, pos, mEnd);
        Opcode.Lookup lk = Opcode.lookup(mnemonic);
        if (lk == null) {
            if (mnemonic.startsWith(".") || mnemonic.indexOf(',') >= 0) {
                error(line, mnemonicOp, "Unknown directive or label '" + mnemonic
                        + "'. A label definition needs a ':' at the end, e.g. " + mnemonic.replaceAll("[,:]", "") + ":");
            } else {
                error(line, mnemonicOp, "Unknown instruction '" + mnemonic + "'"
                        + suggest(mnemonic.toLowerCase(), Opcode.allMnemonics(), false));
            }
            return;
        }
        List<Operand> ops = splitOperands(code, mEnd);
        buildInstruction(lk, mnemonicOp, ops, line);
    }

    private void defineLabel(String text, int line, int start, int end) {
        String key = normalizeLabel(text);
        Operand where = new Operand(text, start, end);
        if (!LABEL_NAME.matcher(key).matches()) {
            error(line, where, "'" + text + "' is not a valid label name");
            return;
        }
        if (labels.containsKey(key)) {
            error(line, where, "Label '" + text + "' is already defined on line " + labelLines.get(key));
            return;
        }
        labels.put(key, out.size() * 4);
        labelNames.put(key, text.startsWith(".") ? text.substring(1) : text);
        labelLines.put(key, line);
    }

    private List<Operand> splitOperands(String code, int from) {
        List<Operand> ops = new ArrayList<Operand>();
        if (code.substring(from).trim().isEmpty()) {
            return ops;
        }
        int start = from;
        int depth = 0;
        for (int i = from; i <= code.length(); i++) {
            boolean end = i == code.length();
            char ch = end ? ',' : code.charAt(i);
            if (!end) {
                if (ch == '[') {
                    depth++;
                } else if (ch == ']') {
                    depth--;
                }
            }
            if (end || (ch == ',' && depth <= 0)) {
                int s = start;
                while (s < i && Character.isWhitespace(code.charAt(s))) {
                    s++;
                }
                int e = i;
                while (e > s && Character.isWhitespace(code.charAt(e - 1))) {
                    e--;
                }
                ops.add(new Operand(code.substring(s, e), s, e));
                start = i + 1;
            }
        }
        return ops;
    }

    // ------------------------------------------------------------------ instruction level

    private void buildInstruction(Opcode.Lookup lk, Operand mnemonicOp, List<Operand> ops, int line) {
        Opcode op = lk.opcode;
        Modifier mod = lk.modifier;
        int address = out.size() * 4;
        String name = mnemonicOp.text.toLowerCase();
        for (Operand o : ops) {
            if (o.text.isEmpty()) {
                error(line, o, "Empty operand (is there an extra comma?)");
                return;
            }
        }
        for (Operand o : ops) {
            if (o.text.indexOf('[') < 0 && o.text.matches(".*\\s.*")) {
                error(line, o, "'" + o.text + "' is not valid here. Operands must be separated by commas");
                return;
            }
        }
        switch (op.format) {
            case NONE:
                if (!ops.isEmpty()) {
                    error(line, ops.get(0), "'" + name + "' takes no operands");
                    return;
                }
                out.add(new Instruction(op, Modifier.NONE, -1, -1, -1, false, 0, null, 0, address, line));
                return;
            case BRANCH: {
                if (ops.size() != 1) {
                    error(line, mnemonicOp, "'" + name + "' needs exactly one operand: a label, e.g. " + name + " .loop");
                    return;
                }
                Operand t = ops.get(0);
                String key = normalizeLabel(t.text);
                if (!LABEL_NAME.matcher(key).matches()) {
                    error(line, t, "'" + t.text + "' is not a valid label name");
                    return;
                }
                pending.add(new Pending(out.size(), t, key, line));
                String shown = t.text.startsWith(".") ? t.text.substring(1) : t.text;
                out.add(new Instruction(op, Modifier.NONE, -1, -1, -1, false, 0, shown, 0, address, line));
                return;
            }
            case PRINT: {
                if (ops.isEmpty()) {
                    error(line, mnemonicOp, "'.print' needs a register, e.g. .print r1");
                    return;
                }
                List<Integer> regs = new ArrayList<Integer>();
                for (Operand o : ops) {
                    int r = register(o, line);
                    if (r < 0) {
                        return;
                    }
                    regs.add(r);
                }
                for (int r : regs) {
                    out.add(new Instruction(op, Modifier.NONE, -1, r, -1, false, 0, null, 0, out.size() * 4, line));
                }
                return;
            }
            case ALU: {
                if (!arity(ops, 3, name, "rd, rs1, rs2|imm", mnemonicOp, line)) {
                    return;
                }
                int rd = register(ops.get(0), line);
                int rs1 = register(ops.get(1), line);
                if (rd < 0 || rs1 < 0) {
                    return;
                }
                finishWithSource(op, mod, rd, rs1, ops.get(2), mnemonicOp, line, address);
                return;
            }
            case CMP: {
                if (!arity(ops, 2, name, "rs1, rs2|imm", mnemonicOp, line)) {
                    return;
                }
                int rs1 = register(ops.get(0), line);
                if (rs1 < 0) {
                    return;
                }
                finishWithSource(op, mod, -1, rs1, ops.get(1), mnemonicOp, line, address);
                return;
            }
            case UNARY: {
                if (!arity(ops, 2, name, "rd, rs2|imm", mnemonicOp, line)) {
                    return;
                }
                int rd = register(ops.get(0), line);
                if (rd < 0) {
                    return;
                }
                finishWithSource(op, mod, rd, -1, ops.get(1), mnemonicOp, line, address);
                return;
            }
            case MEM: {
                if (!arity(ops, 2, name, "reg, offset[base]", mnemonicOp, line)) {
                    return;
                }
                int rd = register(ops.get(0), line);
                Operand memOp = ops.get(1);
                Matcher m = MEM.matcher(memOp.text);
                if (rd < 0) {
                    return;
                }
                if (!m.matches()) {
                    error(line, memOp, "Memory operand must look like offset[reg] or [reg], e.g. 8[sp] or [r1]");
                    return;
                }
                int innerStart = memOp.start + memOp.text.indexOf('[') + 1;
                String inner = m.group(2).trim();
                int base = register(new Operand(inner, innerStart, innerStart + inner.length()), line);
                if (base < 0) {
                    return;
                }
                long off = 0;
                String offText = m.group(1).trim();
                if (!offText.isEmpty()) {
                    Long v = parseNumber(offText);
                    if (v == null) {
                        error(line, new Operand(offText, memOp.start, memOp.start + offText.length()),
                                "'" + offText + "' is not a valid offset (use a decimal or 0x.. number)");
                        return;
                    }
                    off = v;
                    if (off > 0x7FFFFFFFL) {
                        off = (int) off;
                    }
                }
                if (off < -131072 || off > 131071) {
                    error(line, memOp, "Offset " + off + " does not fit in the 18-bit signed offset field (-131072..131071)");
                    return;
                }
                out.add(new Instruction(op, Modifier.NONE, rd, base, -1, true, (int) off, null, 0, address, line));
                return;
            }
            default:
                error(line, mnemonicOp, "Unsupported instruction");
        }
    }

    private boolean arity(List<Operand> ops, int expected, String name, String shape, Operand at, int line) {
        if (ops.size() == expected) {
            return true;
        }
        Operand where = ops.size() > expected ? ops.get(expected) : at;
        error(line, where, "'" + name + "' needs " + expected + " operands (" + name + " " + shape + ") but "
                + (ops.isEmpty() ? "none were" : ops.size() == 1 ? "1 was" : ops.size() + " were") + " given");
        return false;
    }

    /** Handles the final "register or immediate" operand, range checking and the modifier suffix. */
    private void finishWithSource(Opcode op, Modifier mod, int rd, int rs1, Operand src, Operand mnemonicOp,
                                  int line, int address) {
        if (isRegisterLike(src.text)) {
            int rs2 = register(src, line);
            if (rs2 < 0) {
                return;
            }
            if (mod != Modifier.NONE) {
                warn(line, mnemonicOp, "The '" + mod.suffix + "' suffix only affects immediates; it is ignored for a register operand");
            }
            out.add(new Instruction(op, Modifier.NONE, rd, rs1, rs2, false, 0, null, 0, address, line));
            return;
        }
        Long v = parseNumber(src.text);
        if (v == null) {
            String t = src.text;
            if (t.matches(".*\\s+.*")) {
                error(line, src, "'" + t + "' is not valid here. Operands must be separated by commas");
            } else if (Character.isDigit(t.charAt(0)) || t.charAt(0) == '-' || t.charAt(0) == '+') {
                error(line, src, "'" + t + "' is not a valid number (decimal, 0x.. hex or 0b.. binary)");
            } else {
                error(line, src, "Expected a register or a number but found '" + t + "'");
            }
            return;
        }
        long val = v;
        long lo, hi;
        String hint;
        switch (mod) {
            case U:
                lo = 0;
                hi = 65535;
                hint = "the 'u' form takes 0..65535";
                break;
            case H:
                lo = -32768;
                hi = 65535;
                hint = "the 'h' form takes a 16-bit value (0..65535) that is shifted into the upper half";
                break;
            default:
                lo = -32768;
                hi = 32767;
                hint = "use the 'u' form (e.g. " + op.name().toLowerCase() + "u) for 0..65535, or load the upper half with the 'h' form";
                break;
        }
        if (val < lo || val > hi) {
            error(line, src, "Immediate " + src.text + " is out of range for a 16-bit field (" + lo + ".." + hi + "); " + hint);
            return;
        }
        int stored = mod == Modifier.NONE ? (int) val : (int) (val & 0xFFFF);
        out.add(new Instruction(op, mod, rd, rs1, -1, true, stored, null, 0, address, line));
    }

    // ------------------------------------------------------------------ operands

    private static boolean isRegisterLike(String t) {
        return REG.matcher(t).matches();
    }

    /** Parses a register operand; reports an error and returns -1 if it is not one. */
    private int register(Operand o, int line) {
        String t = o.text;
        Matcher m = REG.matcher(t);
        if (!m.matches()) {
            if (t.matches(".*\\s+.*")) {
                error(line, o, "'" + t + "' is not valid here. Operands must be separated by commas");
            } else if (parseNumber(t) != null) {
                error(line, o, "Expected a register (r0..r15, sp, ra) but found the number '" + t + "'");
            } else {
                error(line, o, "'" + t + "' is not a register (use r0..r15, sp or ra)");
            }
            return -1;
        }
        String low = t.toLowerCase();
        if (low.equals("sp")) {
            return Cpu.SP;
        }
        if (low.equals("ra")) {
            return Cpu.RA;
        }
        int n;
        try {
            n = Integer.parseInt(m.group(1));
        } catch (NumberFormatException e) {
            n = 99;
        }
        if (n > 15) {
            error(line, o, "Register '" + t + "' does not exist; the registers are r0..r15 (sp = r14, ra = r15)");
            return -1;
        }
        return n;
    }

    /** Parses decimal, hex (0x), binary (0b) or character literals, with optional sign. Null if not a number. */
    static Long parseNumber(String text) {
        String t = text.trim();
        if (t.isEmpty()) {
            return null;
        }
        boolean neg = false;
        String s = t;
        if (s.charAt(0) == '-' || s.charAt(0) == '+') {
            neg = s.charAt(0) == '-';
            s = s.substring(1);
        }
        long v;
        try {
            if (s.length() >= 3 && s.charAt(0) == '\'' && s.charAt(s.length() - 1) == '\'') {
                String body = s.substring(1, s.length() - 1);
                if (body.length() == 1) {
                    v = body.charAt(0);
                } else if (body.length() == 2 && body.charAt(0) == '\\') {
                    switch (body.charAt(1)) {
                        case 'n': v = '\n'; break;
                        case 't': v = '\t'; break;
                        case '0': v = 0; break;
                        case '\\': v = '\\'; break;
                        case '\'': v = '\''; break;
                        default: return null;
                    }
                } else {
                    return null;
                }
            } else if (s.startsWith("0x") || s.startsWith("0X")) {
                if (!s.substring(2).matches("[0-9a-fA-F]+")) {
                    return null;
                }
                v = Long.parseLong(s.substring(2), 16);
            } else if (s.startsWith("0b") || s.startsWith("0B")) {
                if (!s.substring(2).matches("[01]+")) {
                    return null;
                }
                v = Long.parseLong(s.substring(2), 2);
            } else if (s.matches("[0-9]+")) {
                v = Long.parseLong(s);
            } else {
                return null;
            }
        } catch (NumberFormatException e) {
            return null;
        }
        if (v > 0xFFFFFFFFL) {
            return null;
        }
        return neg ? -v : v;
    }

    // ------------------------------------------------------------------ diagnostics

    private void error(int line, Operand at, String msg) {
        diags.add(new Diagnostic(Severity.ERROR, line, at.start, at.end, msg));
    }

    private void warn(int line, Operand at, String msg) {
        diags.add(new Diagnostic(Severity.WARNING, line, at.start, at.end, msg));
    }

    private static String suggest(String word, Iterable<String> candidates, boolean labels) {
        String best = null;
        int bestDist = 3;
        for (String c : candidates) {
            int d = distance(word.toLowerCase(), c.toLowerCase());
            if (d < bestDist) {
                bestDist = d;
                best = c;
            }
        }
        if (best == null) {
            return "";
        }
        return ". Did you mean '" + (labels ? "." : "") + best.toLowerCase() + "'?";
    }

    private static int distance(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return prev[b.length()];
    }
}
