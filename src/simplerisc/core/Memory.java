package simplerisc.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Sparse, byte-addressable, little-endian data memory. A byte that has never been written is
 * "undefined" (reads as 0, but the CPU can warn about it).
 */
public final class Memory {
    private final Map<Integer, Integer> bytes = new HashMap<Integer, Integer>();

    public void clear() {
        bytes.clear();
    }

    public boolean isDefined(int address) {
        return bytes.containsKey(address);
    }

    /** True when all four bytes of the word at {@code address} have been written. */
    public boolean isWordDefined(int address) {
        for (int i = 0; i < 4; i++) {
            if (!bytes.containsKey(address + i)) {
                return false;
            }
        }
        return true;
    }

    public int readByte(int address) {
        Integer b = bytes.get(address);
        return b == null ? 0 : b;
    }

    public int readWord(int address) {
        return readByte(address) | readByte(address + 1) << 8 | readByte(address + 2) << 16 | readByte(address + 3) << 24;
    }

    public void writeByte(int address, int value) {
        bytes.put(address, value & 0xFF);
    }

    public void writeWord(int address, int value) {
        for (int i = 0; i < 4; i++) {
            bytes.put(address + i, value >>> (8 * i) & 0xFF);
        }
    }

    /** Snapshot of the four bytes at an address for undo: -1 means "was undefined". */
    int[] snapshotWord(int address) {
        int[] old = new int[4];
        for (int i = 0; i < 4; i++) {
            Integer b = bytes.get(address + i);
            old[i] = b == null ? -1 : b;
        }
        return old;
    }

    void restoreWord(int address, int[] old) {
        for (int i = 0; i < 4; i++) {
            if (old[i] < 0) {
                bytes.remove(address + i);
            } else {
                bytes.put(address + i, old[i]);
            }
        }
    }

    public int definedByteCount() {
        return bytes.size();
    }

    /** Word-aligned addresses that contain at least one defined byte, ascending. */
    public List<Integer> definedWordAddresses() {
        TreeSet<Integer> words = new TreeSet<Integer>();
        for (Integer a : bytes.keySet()) {
            words.add(a & ~3);
        }
        return Collections.unmodifiableList(new ArrayList<Integer>(words));
    }
}
