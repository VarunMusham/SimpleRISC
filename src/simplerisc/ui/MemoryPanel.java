package simplerisc.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.AbstractTableModel;
import simplerisc.core.Cpu;
import simplerisc.core.StepTrace;

/**
 * Data memory as 32-bit words (sorted by address) with the little-endian byte layout, the stack
 * pointer marker, and the word touched by the last instruction highlighted.
 */
public final class MemoryPanel extends JPanel implements Machine.Listener, Themed {
    private static final long serialVersionUID = 1L;
    private static final int MAX_ROWS = 4000;

    private final Machine machine;
    private final JTable table;
    private final JCheckBox showStack = new JCheckBox("Show stack", true);
    private final JTextField gotoField = new JTextField(8);
    private final TreeSet<Integer> watched = new TreeSet<Integer>();
    private final JLabel summary = new JLabel(" ");
    private final JLabel watchLabel = new JLabel("Watch address:");
    private List<Integer> rows = new ArrayList<Integer>();
    private int lastAccess = -1;
    private StepTrace.MemKind lastKind = StepTrace.MemKind.NONE;
    private int sp;
    private Theme theme = Theme.LIGHT;

    private final AbstractTableModel model = new AbstractTableModel() {
        private static final long serialVersionUID = 1L;

        @Override
        public int getRowCount() {
            return rows.size();
        }

        @Override
        public int getColumnCount() {
            return 4;
        }

        @Override
        public String getColumnName(int c) {
            return new String[]{"Address", "Value", "Bytes (little-endian)", ""}[c];
        }

        @Override
        public Object getValueAt(int r, int c) {
            int a = rows.get(r);
            Cpu cpu = machine.cpu();
            boolean defined = cpu.memory.isWordDefined(a);
            switch (c) {
                case 0:
                    return String.format("0x%04X  (%d)", a, a);
                case 1:
                    return defined ? Fmt.value(cpu.memory.readWord(a), machine.mode()) : "—";
                case 2:
                    return defined ? Fmt.bytesLE(cpu.memory.readWord(a)) : "-- -- -- --";
                default:
                    StringBuilder sb = new StringBuilder();
                    if (a == (sp & ~3)) {
                        sb.append("◀ sp  ");
                    }
                    if (a == lastAccess) {
                        sb.append(lastKind == StepTrace.MemKind.WRITE ? "◀ just written" : "◀ just read");
                    }
                    if (a >= machine.config.initialSp - 4 && a < machine.config.initialSp) {
                        sb.append("  (stack bottom)");
                    }
                    return sb.toString().trim();
            }
        }
    };

    public MemoryPanel(Machine machine) {
        super(new BorderLayout(0, 4));
        this.machine = machine;
        machine.addListener(this);
        table = new JTable(model);

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        top.setOpaque(false);
        showStack.setOpaque(false);
        showStack.setToolTipText("Always list the words between sp and the bottom of the stack, even if never written");
        showStack.addActionListener(new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                refresh();
            }
        });
        top.add(showStack);
        top.add(watchLabel);
        gotoField.setToolTipText("Type an address (decimal or 0x hex) and press Enter to add it to the list");
        gotoField.addActionListener(new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                addWatch();
            }
        });
        top.add(gotoField);
        JButton clear = new JButton("Clear watches");
        clear.addActionListener(new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                watched.clear();
                refresh();
            }
        });
        top.add(clear);
        add(top, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        summary.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 6, 2, 6));
        add(summary, BorderLayout.SOUTH);
        applyTheme(Theme.LIGHT, 14);
    }

    private void addWatch() {
        Integer a = Fmt.parse(gotoField.getText());
        if (a == null || a < 0) {
            java.awt.Toolkit.getDefaultToolkit().beep();
            return;
        }
        watched.add(a & ~3);
        refresh();
        int idx = rows.indexOf(a & ~3);
        if (idx >= 0) {
            table.scrollRectToVisible(table.getCellRect(idx, 0, true));
            table.setRowSelectionInterval(idx, idx);
        }
    }

    @Override
    public void applyTheme(Theme t, int fontSize) {
        theme = t;
        setBackground(t.panelBg);
        showStack.setForeground(t.fg);
        watchLabel.setForeground(t.fg);
        summary.setForeground(t.muted);
        summary.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, Math.max(11, fontSize - 2)));
        Tables.apply(table, t, fontSize, new Tables.Style() {
            @Override
            public Color background(int row, int col) {
                return rows.get(row) == lastAccess ? theme.memHighlight : null;
            }

            @Override
            public Color foreground(int row, int col) {
                int a = rows.get(row);
                if (col == 3) {
                    return theme.accent;
                }
                return col > 0 && !MemoryPanel.this.machine.cpu().memory.isWordDefined(a) ? theme.muted : null;
            }

            @Override
            public boolean bold(int row, int col) {
                return rows.get(row) == (sp & ~3) || rows.get(row) == lastAccess;
            }
        }, 1);
        Tables.setWidths(table, 150, 200, 170, 180);
        refresh();
    }

    private void refresh() {
        Cpu cpu = machine.cpu();
        sp = cpu.reg(Cpu.SP);
        Set<Integer> set = new TreeSet<Integer>(cpu.memory.definedWordAddresses());
        set.addAll(watched);
        if (showStack.isSelected() && sp >= 0) {
            int from = sp & ~3;
            int to = machine.config.initialSp - 4;
            if (to - from > 4 * 63) {
                to = from + 4 * 63;
            }
            for (int a = from; a <= to; a += 4) {
                set.add(a);
            }
            set.add(from);
        }
        StepTrace t = cpu.lastTrace();
        lastAccess = -1;
        lastKind = StepTrace.MemKind.NONE;
        if (t != null && t.error == null && t.usesMemory() && cpu.stats.instructions == t.index) {
            lastAccess = t.memAddress & ~3;
            lastKind = t.memKind;
            set.add(lastAccess);
        }
        rows = new ArrayList<Integer>(set);
        if (rows.size() > MAX_ROWS) {
            rows = new ArrayList<Integer>(rows.subList(0, MAX_ROWS));
        }
        model.fireTableDataChanged();
        Tables.setWidths(table, 150, 200, 170, 180);
        if (lastAccess >= 0) {
            int idx = rows.indexOf(lastAccess);
            if (idx >= 0) {
                table.scrollRectToVisible(table.getCellRect(idx, 0, true));
            }
        }
        int words = cpu.memory.definedWordAddresses().size();
        summary.setText(words + " word" + (words == 1 ? "" : "s") + " written · sp = " + sp + " (" + Fmt.hex(sp) + ") · "
                + "stack in use: " + Math.max(0, machine.config.initialSp - sp) + " bytes");
    }

    @Override
    public void programChanged() {
    }

    @Override
    public void stateChanged() {
        refresh();
    }
}
