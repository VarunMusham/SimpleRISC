package simplerisc.core;

/**
 * Everything that happened while executing one instruction, broken into the five stages of the
 * SimpleRISC datapath: Instruction Fetch, Operand Fetch (decode + register read), Execute,
 * Memory access and Register Write-back.
 */
public final class StepTrace {
    public enum MemKind { NONE, READ, WRITE }

    /** 1-based number of this instruction in the run. */
    public long index;
    public int pc;
    public int word;
    public Instruction instruction;
    public int nextPc;

    public String fetch = "";
    public String operands = "";
    public String execute = "";
    public String memoryStage = "";
    public String writeback = "";
    /** One sentence in plain English, e.g. "Add r1 and r2 and store the sum in r3". */
    public String english = "";
    /** Short effect for tables, e.g. "r3 = 8". */
    public String effect = "";

    public boolean isBranch;
    public boolean branchTaken;

    public int regWritten = -1;
    public int regOld, regNew;

    public MemKind memKind = MemKind.NONE;
    public int memAddress, memValue;

    public boolean flagsChanged;
    public boolean flagE, flagGT;

    /** Text written by .print (null if the instruction did not print). */
    public String printed;
    public String warning;
    /** Non-null when the instruction could not be executed (the CPU state is unchanged). */
    public String error;

    public boolean usesMemory() {
        return memKind != MemKind.NONE;
    }
}
