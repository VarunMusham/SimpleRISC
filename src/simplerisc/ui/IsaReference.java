package simplerisc.ui;

import java.util.ArrayList;
import java.util.List;
import simplerisc.core.Opcode;

/** Short descriptions of every instruction, used by the reference window and editor tooltips. */
public final class IsaReference {
    private IsaReference() {
    }

    public static final class Entry {
        public final String mnemonic, syntax, meaning, example, group;

        Entry(String group, String mnemonic, String syntax, String meaning, String example) {
            this.group = group;
            this.mnemonic = mnemonic;
            this.syntax = syntax;
            this.meaning = meaning;
            this.example = example;
        }
    }

    public static final List<Entry> ENTRIES = new ArrayList<Entry>();

    private static void add(String group, String m, String syntax, String meaning, String example) {
        ENTRIES.add(new Entry(group, m, syntax, meaning, example));
    }

    static {
        String g = "Arithmetic";
        add(g, "add", "add rd, rs1, rs2|imm", "rd = rs1 + operand2", "add r1, r2, 5");
        add(g, "sub", "sub rd, rs1, rs2|imm", "rd = rs1 - operand2", "sub sp, sp, 8");
        add(g, "mul", "mul rd, rs1, rs2|imm", "rd = rs1 * operand2 (low 32 bits)", "mul r3, r1, r2");
        add(g, "div", "div rd, rs1, rs2|imm", "rd = rs1 / operand2 (integer division, rounds toward zero; divide by 0 is an error)", "div r1, r1, 10");
        add(g, "mod", "mod rd, rs1, rs2|imm", "rd = rs1 % operand2 (remainder; modulo 0 is an error)", "mod r2, r1, 3");
        add(g, "cmp", "cmp rs1, rs2|imm", "Compare (signed). Sets flag E if equal and flag GT if rs1 > operand2. Writes no register.", "cmp r1, 10");
        g = "Logic and shifts";
        add(g, "and", "and rd, rs1, rs2|imm", "rd = rs1 AND operand2 (bitwise)", "and r1, r1, 1");
        add(g, "or", "or rd, rs1, rs2|imm", "rd = rs1 OR operand2 (bitwise)", "or r3, r1, r2");
        add(g, "not", "not rd, rs2|imm", "rd = bitwise complement of operand2 (every bit flipped)", "not r1, r2");
        add(g, "lsl", "lsl rd, rs1, rs2|imm", "Logical shift left: rd = rs1 << operand2 (zeros enter on the right)", "lsl r1, r1, 2");
        add(g, "lsr", "lsr rd, rs1, rs2|imm", "Logical shift right: zeros enter on the left (treats the value as unsigned)", "lsr r1, r1, 1");
        add(g, "asr", "asr rd, rs1, rs2|imm", "Arithmetic shift right: the sign bit is copied in (keeps the sign of negative numbers)", "asr r1, r1, 1");
        g = "Data movement";
        add(g, "mov", "mov rd, rs2|imm", "rd = operand2", "mov r1, 42");
        add(g, "ld", "ld rd, imm[rs1]", "Load the 32-bit word at address rs1 + imm into rd (address must be a multiple of 4). imm may be omitted: [rs1]", "ld r1, 4[sp]");
        add(g, "st", "st rd, imm[rs1]", "Store the word in rd at address rs1 + imm (address must be a multiple of 4)", "st r1, 0[r2]");
        g = "Control flow";
        add(g, "b", "b label", "Unconditional jump", "b .loop");
        add(g, "beq", "beq label", "Jump if flag E is set (the last cmp found equal operands)", "beq .done");
        add(g, "bgt", "bgt label", "Jump if flag GT is set (the last cmp found rs1 > operand2, signed)", "bgt .loop");
        add(g, "call", "call label", "ra = address of the next instruction; jump to label (function call)", "call .factorial");
        add(g, "ret", "ret", "Jump to the address in ra (return from a function). A ret from main ends the program.", "ret");
        add(g, "nop", "nop", "Do nothing", "nop");
        g = "Emulator";
        add(g, ".print", ".print reg", "Show a register on the console (not a real SimpleRISC instruction)", ".print r1");
    }

    /** Looks up the entry for a mnemonic including u/h forms (addu, movh, ...). */
    public static Entry find(String word) {
        Opcode.Lookup lk = Opcode.lookup(word);
        if (lk == null) {
            return null;
        }
        String base = lk.opcode.mnemonic();
        for (Entry e : ENTRIES) {
            if (e.mnemonic.equals(base)) {
                return e;
            }
        }
        return null;
    }

    /** Tooltip HTML for a mnemonic as typed. */
    public static String tooltip(String word) {
        Entry e = find(word);
        if (e == null) {
            return null;
        }
        Opcode.Lookup lk = Opcode.lookup(word);
        String extra = "";
        if (lk.modifier == Opcode.Modifier.U) {
            extra = "<br><i>'u' form: the 16-bit immediate is treated as unsigned (0..65535)</i>";
        } else if (lk.modifier == Opcode.Modifier.H) {
            extra = "<br><i>'h' form: the 16-bit immediate is shifted into the upper half (imm &lt;&lt; 16)</i>";
        }
        return "<html><b>" + esc(e.syntax) + "</b><br>" + esc(e.meaning) + extra + "<br>e.g. <tt>" + esc(e.example) + "</tt></html>";
    }

    public static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** The full reference as an HTML page. */
    public static String html(Theme t) {
        String bg = hex(t.bg), fg = hex(t.fg), accent = hex(t.accent), grid = hex(t.grid), muted = hex(t.muted);
        StringBuilder sb = new StringBuilder();
        sb.append("<html><body style='font-family:sans-serif;background:").append(bg).append(";color:").append(fg).append(";'>");
        sb.append("<h2>SimpleRISC quick reference</h2>");
        sb.append("<p><b>Registers:</b> r0 &hellip; r15. <tt>sp</tt> = r14 (stack pointer, starts at 5000), <tt>ra</tt> = r15 (return address). ")
          .append("<b>Flags:</b> E (equal) and GT (greater than), set by <tt>cmp</tt>.<br>")
          .append("<b>operand2</b> is a register or an immediate. Immediates: decimal, <tt>0x</tt>hex, <tt>0b</tt>binary, <tt>'c'</tt>; ")
          .append("16 bits (-32768..32767). Add <tt>u</tt> (unsigned 0..65535) or <tt>h</tt> (shift into the upper half) to ")
          .append("<tt>add sub mul div mod cmp and or not mov</tt>, e.g. <tt>movh</tt>, <tt>addu</tt>.<br>")
          .append("<b>Labels:</b> <tt>.loop:</tt> (the dot is optional). Execution starts at <tt>.main:</tt> if it exists, otherwise at the first instruction.<br>")
          .append("<b>Comments:</b> <tt>// ...</tt>, <tt>@ ...</tt>, <tt>; ...</tt> and <tt>/* ... */</tt>. ")
          .append("<b>Memory:</b> byte addressed, little-endian, ld/st use 4-byte words at multiples of 4.</p>");
        String group = "";
        for (Entry e : ENTRIES) {
            if (!e.group.equals(group)) {
                if (!group.isEmpty()) {
                    sb.append("</table>");
                }
                group = e.group;
                sb.append("<h3 style='color:").append(accent).append(";'>").append(group).append("</h3>");
                sb.append("<table width='100%' cellpadding='4' cellspacing='0' border='1' style='border-color:").append(grid).append(";border-collapse:collapse;'>");
            }
            sb.append("<tr><td><tt><b>").append(esc(e.syntax)).append("</b></tt></td><td>").append(esc(e.meaning))
              .append("</td><td style='color:").append(muted).append(";'><tt>").append(esc(e.example)).append("</tt></td></tr>");
        }
        sb.append("</table>");
        sb.append("<h3 style='color:").append(accent).append(";'>Machine encoding (32 bits)</h3><pre>");
        sb.append("add, sub, ... (3 address)  opcode[31:27] I[26] rd[25:22] rs1[21:18] rs2[17:14]          (I = 0)\n");
        sb.append("                                                  mod[17:16] imm[15:0]   (I = 1)\n");
        sb.append("cmp / mov / not            unused register field is 0\n");
        sb.append("ld, st                     opcode I=1 rd[25:22] rs1[21:18] imm[17:0] (18-bit signed offset)\n");
        sb.append("b, beq, bgt, call          opcode[31:27] offset[26:0]  (signed, in words, relative to the branch)\n");
        sb.append("nop, ret                   opcode only\n\n");
        sb.append("add 0  sub 1  mul 2  div 3  mod 4  cmp 5  and 6  or 7  not 8  mov 9  lsl 10  lsr 11  asr 12\n");
        sb.append("nop 13  ld 14  st 15  beq 16  bgt 17  b 18  call 19  ret 20  (.print = 31, emulator extension)");
        sb.append("</pre></body></html>");
        return sb.toString();
    }

    private static String hex(java.awt.Color c) {
        return String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue());
    }
}
