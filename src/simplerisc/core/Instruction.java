package simplerisc.core;

import simplerisc.core.Opcode.Format;
import simplerisc.core.Opcode.Modifier;

/** One assembled instruction. Instances are immutable. */
public final class Instruction {
    public final Opcode op;
    public final Modifier mod;
    /** Register fields, -1 when the instruction does not use them. */
    public final int rd, rs1, rs2;
    /** True when the last operand is an immediate (the "I" bit). */
    public final boolean immediate;
    /** Raw immediate as it appears in the instruction field (before applying the modifier). */
    public final int imm;
    /** Branch/call target label (as written) and the resolved byte address. */
    public final String label;
    public final int target;
    /** Byte address of this instruction (4 * index). */
    public final int address;
    /** 1-based source line, 0 if unknown (e.g. decoded from a binary word). */
    public final int line;

    public Instruction(Opcode op, Modifier mod, int rd, int rs1, int rs2, boolean immediate, int imm,
                       String label, int target, int address, int line) {
        this.op = op;
        this.mod = mod;
        this.rd = rd;
        this.rs1 = rs1;
        this.rs2 = rs2;
        this.immediate = immediate;
        this.imm = imm;
        this.label = label;
        this.target = target;
        this.address = address;
        this.line = line;
    }

    public Instruction withTarget(int newTarget) {
        return new Instruction(op, mod, rd, rs1, rs2, immediate, imm, label, newTarget, address, line);
    }

    /**
     * The value the immediate takes in the ALU after the modifier is applied.
     * For loads/stores the 18-bit offset is sign-extended.
     */
    public int effectiveImmediate() {
        if (op.format == Format.MEM) {
            return (imm << 14) >> 14;
        }
        int field = imm & 0xFFFF;
        switch (mod) {
            case U: return field;
            case H: return field << 16;
            default: return (short) field;
        }
    }

    public static String regName(int r) {
        if (r == Cpu.SP) {
            return "sp";
        }
        if (r == Cpu.RA) {
            return "ra";
        }
        return "r" + r;
    }

    public String mnemonic() {
        return op.mnemonic() + mod.suffix;
    }

    private String operand2() {
        return immediate ? Integer.toString(imm) : regName(rs2);
    }

    /** Canonical assembly text, e.g. {@code add r1, r2, 5}. */
    @Override
    public String toString() {
        String m = mnemonic();
        switch (op.format) {
            case ALU:
                return m + " " + regName(rd) + ", " + regName(rs1) + ", " + operand2();
            case CMP:
                return m + " " + regName(rs1) + ", " + operand2();
            case UNARY:
                return m + " " + regName(rd) + ", " + operand2();
            case MEM:
                return m + " " + regName(rd) + ", " + (imm == 0 ? "" : Integer.toString(imm)) + "[" + regName(rs1) + "]";
            case BRANCH:
                return m + " " + (label != null ? "." + label : "0x" + Integer.toHexString(target));
            case PRINT:
                return m + " " + regName(rs1);
            default:
                return m;
        }
    }
}
