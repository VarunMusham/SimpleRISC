package simplerisc.core;

/**
 * The SimpleRISC instruction set. The numeric codes are the 5-bit opcodes used in the
 * binary encoding (see {@link Encoding}). {@code PRINT} is not a real SimpleRISC
 * instruction: it is an emulator extension ({@code .print rX}) that writes a register to the console.
 */
public enum Opcode {
    ADD(0, Format.ALU), SUB(1, Format.ALU), MUL(2, Format.ALU), DIV(3, Format.ALU), MOD(4, Format.ALU),
    CMP(5, Format.CMP),
    AND(6, Format.ALU), OR(7, Format.ALU),
    NOT(8, Format.UNARY), MOV(9, Format.UNARY),
    LSL(10, Format.ALU), LSR(11, Format.ALU), ASR(12, Format.ALU),
    NOP(13, Format.NONE),
    LD(14, Format.MEM), ST(15, Format.MEM),
    BEQ(16, Format.BRANCH), BGT(17, Format.BRANCH), B(18, Format.BRANCH),
    CALL(19, Format.BRANCH), RET(20, Format.NONE),
    PRINT(31, Format.PRINT);

    /** Operand shapes. */
    public enum Format {
        /** op rd, rs1, rs2|imm */ ALU,
        /** op rs1, rs2|imm */ CMP,
        /** op rd, rs2|imm */ UNARY,
        /** op rd, imm[rs1] */ MEM,
        /** op label */ BRANCH,
        /** no operands */ NONE,
        /** .print reg */ PRINT
    }

    public final int code;
    public final Format format;

    Opcode(int code, Format format) {
        this.code = code;
        this.format = format;
    }

    /** True for the instructions that accept the {@code u}/{@code h} suffix (addu, movh, ...). */
    public boolean allowsModifier() {
        switch (this) {
            case ADD: case SUB: case MUL: case DIV: case MOD: case CMP:
            case AND: case OR: case NOT: case MOV:
                return true;
            default:
                return false;
        }
    }

    public boolean isBranch() {
        return format == Format.BRANCH;
    }

    public String mnemonic() {
        return this == PRINT ? ".print" : name().toLowerCase();
    }

    public static Opcode fromCode(int code) {
        for (Opcode o : values()) {
            if (o.code == code) {
                return o;
            }
        }
        return null;
    }

    /** Immediate modifiers: default = sign-extended 16 bits, U = zero-extended, H = shifted into the high half. */
    public enum Modifier {
        NONE(0, ""), U(1, "u"), H(2, "h");

        public final int bits;
        public final String suffix;

        Modifier(int bits, String suffix) {
            this.bits = bits;
            this.suffix = suffix;
        }

        public static Modifier fromBits(int bits) {
            for (Modifier m : values()) {
                if (m.bits == bits) {
                    return m;
                }
            }
            return NONE;
        }
    }

    /** Result of looking up a mnemonic such as {@code addu}. */
    public static final class Lookup {
        public final Opcode opcode;
        public final Modifier modifier;

        Lookup(Opcode opcode, Modifier modifier) {
            this.opcode = opcode;
            this.modifier = modifier;
        }
    }

    /** Resolves a mnemonic (case-insensitive, optional u/h suffix). Returns null if unknown. */
    public static Lookup lookup(String mnemonic) {
        String m = mnemonic.toUpperCase();
        if (m.equals(".PRINT") || m.equals("PRINT")) {
            return new Lookup(PRINT, Modifier.NONE);
        }
        for (Opcode o : values()) {
            if (o != PRINT && o.name().equals(m)) {
                return new Lookup(o, Modifier.NONE);
            }
        }
        if (m.length() > 1) {
            String base = m.substring(0, m.length() - 1);
            char suffix = m.charAt(m.length() - 1);
            for (Opcode o : values()) {
                if (o != PRINT && o.allowsModifier() && o.name().equals(base)) {
                    if (suffix == 'U') {
                        return new Lookup(o, Modifier.U);
                    }
                    if (suffix == 'H') {
                        return new Lookup(o, Modifier.H);
                    }
                }
            }
        }
        return null;
    }

    /** All spellings accepted by {@link #lookup}, for "did you mean" suggestions and syntax colouring. */
    public static java.util.List<String> allMnemonics() {
        java.util.List<String> list = new java.util.ArrayList<String>();
        for (Opcode o : values()) {
            if (o == PRINT) {
                continue;
            }
            list.add(o.name().toLowerCase());
            if (o.allowsModifier()) {
                list.add(o.name().toLowerCase() + "u");
                list.add(o.name().toLowerCase() + "h");
            }
        }
        list.add(".print");
        return list;
    }
}
