package simplerisc.core;

import java.util.ArrayList;
import java.util.List;
import simplerisc.core.Opcode.Format;
import simplerisc.core.Opcode.Modifier;

/**
 * 32-bit machine encoding of SimpleRISC instructions.
 * <pre>
 *  3-address (add, sub, ...)  opcode[31:27] I[26] rd[25:22] rs1[21:18]  rs2[17:14]            (I = 0)
 *                                                                       mod[17:16] imm[15:0]  (I = 1)
 *  cmp                        rd field = 0, rs1 = first operand
 *  mov, not                   rs1 field = 0
 *  ld, st                     opcode I=1 rd[25:22] rs1[21:18] imm[17:0]   (18-bit signed offset)
 *  beq, bgt, b, call          opcode[31:27] offset[26:0]   (signed, in words, relative to the branch itself)
 *  nop, ret                   opcode only
 * </pre>
 */
public final class Encoding {
    private Encoding() {
    }

    /** One named group of bits of an encoded instruction (most significant first). */
    public static final class Field {
        public final String name;
        public final int width;
        public final int value;
        public final String meaning;

        Field(String name, int width, int value, String meaning) {
            this.name = name;
            this.width = width;
            this.value = value;
            this.meaning = meaning;
        }

        public String bits() {
            String s = Integer.toBinaryString(value & ((1 << width) - 1));
            StringBuilder sb = new StringBuilder();
            for (int i = s.length(); i < width; i++) {
                sb.append('0');
            }
            return sb.append(s).toString();
        }
    }

    public static int encode(Instruction in) {
        int w = in.op.code << 27;
        switch (in.op.format) {
            case ALU:
                w |= (in.immediate ? 1 << 26 : 0) | in.rd << 22 | in.rs1 << 18;
                w |= operandBits(in);
                break;
            case CMP:
                w |= (in.immediate ? 1 << 26 : 0) | in.rs1 << 18;
                w |= operandBits(in);
                break;
            case UNARY:
                w |= (in.immediate ? 1 << 26 : 0) | in.rd << 22;
                w |= operandBits(in);
                break;
            case MEM:
                w |= 1 << 26 | in.rd << 22 | in.rs1 << 18 | (in.imm & 0x3FFFF);
                break;
            case BRANCH:
                w |= ((in.target - in.address) >> 2) & 0x7FFFFFF;
                break;
            case PRINT:
                w |= in.rs1 << 18;
                break;
            default:
                break;
        }
        return w;
    }

    private static int operandBits(Instruction in) {
        if (in.immediate) {
            return in.mod.bits << 16 | (in.imm & 0xFFFF);
        }
        return in.rs2 << 14;
    }

    /** Decodes a word fetched from {@code address}. Returns null for an unknown opcode. */
    public static Instruction decode(int word, int address) {
        Opcode op = Opcode.fromCode(word >>> 27);
        if (op == null) {
            return null;
        }
        boolean i = (word >>> 26 & 1) == 1;
        int rd = word >>> 22 & 15;
        int rs1 = word >>> 18 & 15;
        Modifier mod = i ? Modifier.fromBits(word >>> 16 & 3) : Modifier.NONE;
        int imm16 = word & 0xFFFF;
        int imm = mod == Modifier.NONE ? (short) imm16 : imm16;
        int rs2 = word >>> 14 & 15;
        switch (op.format) {
            case ALU:
                return i ? new Instruction(op, mod, rd, rs1, -1, true, imm, null, 0, address, 0)
                         : new Instruction(op, Modifier.NONE, rd, rs1, rs2, false, 0, null, 0, address, 0);
            case CMP:
                return i ? new Instruction(op, mod, -1, rs1, -1, true, imm, null, 0, address, 0)
                         : new Instruction(op, Modifier.NONE, -1, rs1, rs2, false, 0, null, 0, address, 0);
            case UNARY:
                return i ? new Instruction(op, mod, rd, -1, -1, true, imm, null, 0, address, 0)
                         : new Instruction(op, Modifier.NONE, rd, -1, rs2, false, 0, null, 0, address, 0);
            case MEM:
                return new Instruction(op, Modifier.NONE, rd, rs1, -1, true, (word << 14) >> 14, null, 0, address, 0);
            case BRANCH:
                int off = (word << 5) >> 5;
                return new Instruction(op, Modifier.NONE, -1, -1, -1, false, 0, null, address + off * 4, address, 0);
            case PRINT:
                return new Instruction(op, Modifier.NONE, -1, rs1, -1, false, 0, null, 0, address, 0);
            default:
                return new Instruction(op, Modifier.NONE, -1, -1, -1, false, 0, null, 0, address, 0);
        }
    }

    /** Groups of bits for the machine-code view, most significant first. */
    public static List<Field> fields(Instruction in) {
        int w = encode(in);
        List<Field> f = new ArrayList<Field>();
        f.add(new Field("opcode", 5, in.op.code, in.op.name().toLowerCase()));
        switch (in.op.format) {
            case ALU:
            case CMP:
            case UNARY:
                f.add(new Field("I", 1, in.immediate ? 1 : 0, in.immediate ? "immediate" : "register"));
                f.add(new Field("rd", 4, w >>> 22 & 15, in.op.format == Format.CMP ? "unused" : Instruction.regName(in.rd)));
                f.add(new Field("rs1", 4, w >>> 18 & 15, in.op.format == Format.UNARY ? "unused" : Instruction.regName(in.rs1)));
                if (in.immediate) {
                    f.add(new Field("mod", 2, in.mod.bits, in.mod == Modifier.NONE ? "sign-ext"
                            : in.mod == Modifier.U ? "unsigned" : "high half"));
                    f.add(new Field("imm", 16, in.imm & 0xFFFF, Integer.toString(in.effectiveImmediate())));
                } else {
                    f.add(new Field("rs2", 4, w >>> 14 & 15, Instruction.regName(in.rs2)));
                    f.add(new Field("unused", 14, 0, ""));
                }
                break;
            case MEM:
                f.add(new Field("I", 1, 1, "offset"));
                f.add(new Field("rd", 4, in.rd, Instruction.regName(in.rd)));
                f.add(new Field("rs1", 4, in.rs1, Instruction.regName(in.rs1)));
                f.add(new Field("imm", 18, in.imm & 0x3FFFF, Integer.toString(in.imm)));
                break;
            case BRANCH:
                f.add(new Field("offset", 27, w & 0x7FFFFFF, ((in.target - in.address) >> 2) + " words"));
                break;
            case PRINT:
                f.add(new Field("unused", 4, 0, ""));
                f.add(new Field("rs1", 4, in.rs1, Instruction.regName(in.rs1)));
                f.add(new Field("unused", 19, 0, ""));
                break;
            default:
                f.add(new Field("unused", 27, 0, ""));
                break;
        }
        return f;
    }

    /** Binary text with a space between the fields: {@code 01001 1 0001 0000 00 0000000000000101}. */
    public static String groupedBinary(Instruction in) {
        StringBuilder sb = new StringBuilder();
        for (Field f : fields(in)) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(f.bits());
        }
        return sb.toString();
    }
}
