package simplerisc.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import simplerisc.core.Cpu;
import simplerisc.core.Instruction;
import simplerisc.core.StepTrace;

/**
 * Explains the last executed instruction stage by stage (IF, OF, EX, MA, RW) with the real values,
 * and previews the instruction that will execute next.
 */
public final class StagePanel extends JPanel implements Machine.Listener, Themed {
    private static final long serialVersionUID = 1L;

    private static final String[] TITLES = {"1  Fetch (IF)", "2  Decode / read operands (OF)", "3  Execute (EX)",
        "4  Memory access (MA)", "5  Write-back (RW)"};
    private static final String[] HINTS = {
        "The instruction at address PC is read from instruction memory. PC+4 is computed.",
        "The control unit decodes the opcode; the register file reads the source operands.",
        "The ALU computes the result, the address, or the branch condition.",
        "Only ld and st touch data memory.",
        "The result is written to the destination register, the flags, or the PC."};

    private final Machine machine;
    private final JLabel headline = new JLabel(" ");
    private final JLabel english = new JLabel(" ");
    private final JLabel next = new JLabel(" ");
    private final JPanel[] cards = new JPanel[5];
    private final JLabel[] titles = new JLabel[5];
    private final JTextArea[] bodies = new JTextArea[5];
    private Theme theme = Theme.LIGHT;
    private int fontSize = 14;

    public StagePanel(Machine machine) {
        super(new BorderLayout(0, 4));
        this.machine = machine;
        machine.addListener(this);
        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        JPanel left = new JPanel(new GridLayout(2, 1));
        left.setOpaque(false);
        left.add(headline);
        left.add(english);
        head.add(left, BorderLayout.CENTER);
        head.add(next, BorderLayout.EAST);
        head.setBorder(BorderFactory.createEmptyBorder(4, 8, 0, 8));
        JPanel row = new JPanel(new GridLayout(1, 5, 6, 0));
        row.setOpaque(false);
        row.setBorder(BorderFactory.createEmptyBorder(0, 6, 6, 6));
        for (int i = 0; i < 5; i++) {
            cards[i] = new JPanel(new BorderLayout());
            titles[i] = new JLabel(TITLES[i]);
            bodies[i] = new JTextArea();
            bodies[i].setEditable(false);
            bodies[i].setLineWrap(true);
            bodies[i].setWrapStyleWord(true);
            bodies[i].setFocusable(false);
            cards[i].add(titles[i], BorderLayout.NORTH);
            cards[i].add(bodies[i], BorderLayout.CENTER);
            row.add(cards[i]);
        }
        add(head, BorderLayout.NORTH);
        add(row, BorderLayout.CENTER);
        applyTheme(Theme.LIGHT, 14);
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(800, fontSize * 7 + 40);
    }

    @Override
    public void applyTheme(Theme t, int size) {
        theme = t;
        fontSize = size;
        setBackground(t.panelBg);
        headline.setFont(new Font(Font.MONOSPACED, Font.BOLD, size + 1));
        english.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, Math.max(12, size - 1)));
        next.setFont(new Font(Font.MONOSPACED, Font.PLAIN, Math.max(12, size - 1)));
        for (int i = 0; i < 5; i++) {
            titles[i].setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.max(12, size - 1)));
            bodies[i].setFont(new Font(Font.SANS_SERIF, Font.PLAIN, Math.max(11, size - 2)));
        }
        refresh();
    }

    private void paintCard(int i, String text, boolean active) {
        Color border = active ? theme.accent : theme.grid;
        cards[i].setBackground(active ? theme.bg : theme.panelBg);
        cards[i].setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(border, active ? 2 : 1),
                BorderFactory.createEmptyBorder(4, 6, 4, 6)));
        titles[i].setForeground(active ? theme.accent : theme.muted);
        bodies[i].setBackground(cards[i].getBackground());
        bodies[i].setForeground(active ? theme.fg : theme.muted);
        bodies[i].setText(text);
        bodies[i].setCaretPosition(0);
    }

    private void refresh() {
        Cpu cpu = machine.cpu();
        StepTrace t = cpu.lastTrace();
        headline.setForeground(theme.fg);
        english.setForeground(theme.muted);
        next.setForeground(theme.muted);
        Instruction nx = cpu.nextInstruction();
        next.setText(nx != null && !machine.program().hasErrors() ? "Next:  " + Fmt.addr(nx.address) + "  " + nx : " ");
        if (t == null || machine.program().hasErrors()) {
            headline.setText(machine.program().hasErrors() ? "Fix the errors to run the program" : "No instruction executed yet");
            english.setText("Press Step (F7) to execute one instruction and see what each stage of the processor does.");
            for (int i = 0; i < 5; i++) {
                paintCard(i, HINTS[i], false);
            }
            return;
        }
        headline.setText("#" + t.index + "   " + Fmt.addr(t.pc) + "   " + t.instruction);
        if (t.error != null) {
            headline.setForeground(theme.error);
            english.setForeground(theme.error);
            english.setText("Could not execute: " + t.error);
            paintCard(0, t.fetch(), true);
            paintCard(1, t.operands(), true);
            paintCard(2, t.execute(), true);
            paintCard(3, HINTS[3], false);
            paintCard(4, HINTS[4], false);
            return;
        }
        english.setText(t.english() + (t.warning != null ? "   ⚠ " + t.warning : ""));
        if (t.warning != null) {
            english.setForeground(theme.warning);
        }
        paintCard(0, t.fetch(), true);
        paintCard(1, t.operands(), true);
        paintCard(2, t.execute(), true);
        paintCard(3, t.memoryStage(), t.usesMemory());
        boolean writes = t.regWritten >= 0 || t.isBranch || t.instruction.op == simplerisc.core.Opcode.CMP;
        paintCard(4, t.writeback(), writes);
    }

    @Override
    public void programChanged() {
    }

    @Override
    public void stateChanged() {
        refresh();
    }
}
