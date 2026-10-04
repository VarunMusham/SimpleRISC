package simplerisc.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.util.List;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.AbstractTableModel;
import simplerisc.core.Cpu;
import simplerisc.core.Program;

/** Active function calls: one row per call that has not returned yet, innermost first. */
public final class CallStackPanel extends JPanel implements Machine.Listener, Themed {
    private static final long serialVersionUID = 1L;

    private final Machine machine;
    private final JTable table;
    private final JLabel note = new JLabel(" ");

    private final AbstractTableModel model = new AbstractTableModel() {
        private static final long serialVersionUID = 1L;

        @Override
        public int getRowCount() {
            return machine.cpu().callDepth() + 1;
        }

        @Override
        public int getColumnCount() {
            return 5;
        }

        @Override
        public String getColumnName(int c) {
            return new String[]{"Depth", "Function", "Called from", "Returns to", "sp at call"}[c];
        }

        @Override
        public Object getValueAt(int r, int c) {
            Cpu cpu = machine.cpu();
            Program p = cpu.program;
            List<Cpu.Frame> frames = cpu.callStack();
            int depth = frames.size() - r;
            if (depth == 0) {
                switch (c) {
                    case 0: return 0;
                    case 1: return p.describeAddress(p.entry) + "  (program entry)";
                    default: return "";
                }
            }
            Cpu.Frame f = frames.get(depth - 1);
            switch (c) {
                case 0: return depth;
                case 1: return p.describeAddress(f.callee);
                case 2: return "line " + p.lineOfAddress(f.callSite) + "  (" + Fmt.addr(f.callSite) + ")";
                case 3: return Fmt.addr(f.returnAddress);
                default: return Integer.toString(f.spAtCall);
            }
        }
    };

    public CallStackPanel(Machine machine) {
        super(new BorderLayout(0, 4));
        this.machine = machine;
        machine.addListener(this);
        table = new JTable(model);
        add(new JScrollPane(table), BorderLayout.CENTER);
        note.setBorder(javax.swing.BorderFactory.createEmptyBorder(2, 6, 4, 6));
        add(note, BorderLayout.SOUTH);
        applyTheme(Theme.LIGHT, 14);
    }

    @Override
    public void applyTheme(final Theme t, int fontSize) {
        setBackground(t.panelBg);
        note.setForeground(t.muted);
        note.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, Math.max(11, fontSize - 2)));
        Tables.apply(table, t, fontSize, new Tables.Style() {
            @Override
            public Color background(int row, int col) {
                return row == 0 && machine.cpu().callDepth() > 0 ? t.execLine : null;
            }

            @Override
            public Color foreground(int row, int col) {
                return null;
            }

            @Override
            public boolean bold(int row, int col) {
                return row == 0;
            }
        }, 0, 4);
        Tables.setWidths(table, 60, 220, 160, 110, 90);
        refresh();
    }

    private void refresh() {
        model.fireTableDataChanged();
        Tables.setWidths(table, 60, 220, 160, 110, 90);
        int d = machine.cpu().callDepth();
        note.setText(d == 0 ? "No active calls. call pushes a row here, ret removes it (tracked by the emulator, not stored in memory)."
                : d + " active call" + (d == 1 ? "" : "s") + ". The innermost function is at the top.");
    }

    @Override
    public void programChanged() {
    }

    @Override
    public void stateChanged() {
        refresh();
    }
}
