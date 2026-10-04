package simplerisc.ui;

/** Number formatting shared by all views. */
public final class Fmt {
    private Fmt() {
    }

    public enum Mode {
        DECIMAL("Signed decimal"), UNSIGNED("Unsigned decimal"), HEX("Hexadecimal"), BINARY("Binary");

        public final String label;

        Mode(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public static String value(int v, Mode m) {
        switch (m) {
            case UNSIGNED: return Integer.toUnsignedString(v);
            case HEX: return hex(v);
            case BINARY: return binary(v);
            default: return Integer.toString(v);
        }
    }

    public static String hex(int v) {
        return String.format("0x%08X", v);
    }

    public static String addr(int a) {
        return a < 0 ? "exit" : String.format("0x%04X", a);
    }

    /** 32 bits grouped in bytes: {@code 00000000 00000000 00000000 00000101}. */
    public static String binary(int v) {
        StringBuilder sb = new StringBuilder();
        for (int i = 31; i >= 0; i--) {
            sb.append(v >>> i & 1);
            if (i % 8 == 0 && i > 0) {
                sb.append(' ');
            }
        }
        return sb.toString();
    }

    /** Little-endian bytes of a word: {@code 78 56 34 12}. */
    public static String bytesLE(int v) {
        return String.format("%02X %02X %02X %02X", v & 0xFF, v >>> 8 & 0xFF, v >>> 16 & 0xFF, v >>> 24 & 0xFF);
    }

    /** Parses decimal, 0x hex or 0b binary (optional sign, spaces ignored). Returns null if invalid. */
    public static Integer parse(String text) {
        String s = text.trim().replace("_", "").replace(" ", "");
        if (s.isEmpty()) {
            return null;
        }
        boolean neg = false;
        if (s.startsWith("-") || s.startsWith("+")) {
            neg = s.startsWith("-");
            s = s.substring(1);
        }
        try {
            long v;
            if (s.startsWith("0x") || s.startsWith("0X")) {
                v = Long.parseLong(s.substring(2), 16);
            } else if (s.startsWith("0b") || s.startsWith("0B")) {
                v = Long.parseLong(s.substring(2), 2);
            } else {
                v = Long.parseLong(s);
            }
            if (neg) {
                v = -v;
            }
            if (v < Integer.MIN_VALUE || v > 0xFFFFFFFFL) {
                return null;
            }
            return (int) v;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
