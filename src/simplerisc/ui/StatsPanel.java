package simplerisc.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableCellRenderer;
import simplerisc.core.Cpu;
import simplerisc.core.Opcode;

/** Execution statistics: instruction counts, cycle estimates and the instruction mix. */
public final class StatsPanel extends JPanel implements Machine.Listener, Themed {
    private static final long serialVersionUID = 1L;

    private final Machine machine;
    private final JLabel summary = new JLabel();
    private final JTable table;
    private Theme theme = Theme.LIGHT;
    private long max = 1;
    private int[] order = new int[0];

    private final AbstractTableModel model = new AbstractTableModel() {
        private static final long serialVersionUID = 1L;

        @Override
        public int getRowCount() {
            return order.length;
        }

        @Override
        public int getColumnCount() {
            return 3;
        }

        @Override
        public String getColumnName(int c) {
            return new String[]{"Instruction", "Count", "Share"}[c];
        }

        @Override
        public Object getValueAt(int r, int c) {
            Opcode op = Opcode.values()[order[r]];
            long n = machine.cpu().stats.perOpcode[order[r]];
            switch (c) {
                case 0: return op.mnemonic();
                case 1: return n;
                default: return n;
            }
        }
    };

    public StatsPanel(Machine machine) {
        super(new BorderLayout(0, 6));
        this.machine = machine;
        machine.addListener(this);
        summary.setVerticalAlignment(JLabel.TOP);
        summary.setBorder(javax.swing.BorderFactory.createEmptyBorder(6, 8, 0, 8));
        table = new JTable(model);
        add(summary, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        applyTheme(Theme.LIGHT, 14);
    }

    @Override
    public void applyTheme(Theme t, int fontSize) {
        theme = t;
        setBackground(t.panelBg);
        summary.setForeground(t.fg);
        summary.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, Math.max(12, fontSize - 1)));
        Tables.apply(table, t, fontSize, new Tables.Style() {
            @Override
            public Color background(int row, int col) {
                return null;
            }

            @Override
            public Color foreground(int row, int col) {
                return null;
            }

            @Override
            public boolean bold(int row, int col) {
                return false;
            }
        }, 1);
        table.getColumnModel().getColumn(2).setCellRenderer(new TableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable tb, Object value, boolean sel, boolean focus, int row, int col) {
                final long n = (Long) value;
                return new JPanel() {
                    private static final long serialVersionUID = 1L;

                    @Override
                    protected void paintComponent(Graphics g) {
                        g.setColor(theme.bg);
                        g.fillRect(0, 0, getWidth(), getHeight());
                        if (n > 0) {
                            g.setColor(theme.accent);
                            g.fillRect(4, 4, (int) ((getWidth() - 8) * n / max), getHeight() - 8);
                        }
                    }
                };
            }
        });
        Tables.setWidths(table, 120, 100, 240);
        refresh();
    }

    private void refresh() {
        Cpu cpu = machine.cpu();
        Cpu.Stats s = cpu.stats;
        max = 1;
        for (long n : s.perOpcode) {
            max = Math.max(max, n);
        }
        java.util.List<Integer> used = new java.util.ArrayList<Integer>();
        for (int i = 0; i < s.perOpcode.length; i++) {
            if (s.perOpcode[i] > 0) {
                used.add(i);
            }
        }
        final long[] counts = s.perOpcode.clone();
        java.util.Collections.sort(used, new java.util.Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                return Long.compare(counts[b], counts[a]);
            }
        });
        order = new int[used.size()];
        for (int i = 0; i < order.length; i++) {
            order[i] = used.get(i);
        }
        long branches = s.branchesTaken + s.branchesNotTaken;
        summary.setText("<html><table cellpadding='1'>"
                + row("Instructions executed", String.valueOf(s.instructions))
                + row("Cycles, single-cycle CPU (1 per instruction)", String.valueOf(s.instructions))
                + row("Cycles, ideal 5-stage pipeline (n + 4)", String.valueOf(s.pipelinedCycles()))
                + row("Loads / stores", s.loads + " / " + s.stores)
                + row("Conditional+unconditional branches taken / not taken", s.branchesTaken + " / " + s.branchesNotTaken
                        + (branches > 0 ? "  (" + (100 * s.branchesTaken / branches) + "% taken)" : ""))
                + row("Calls / returns", s.calls + " / " + s.returns)
                + row("Deepest call nesting", String.valueOf(s.maxCallDepth))
                + row("Stack used at most", Math.max(0, machine.config.initialSp - s.minSp) + " bytes")
                + "</table></html>");
        model.fireTableDataChanged();
        Tables.setWidths(table, 120, 100, 240);
    }

    private static String row(String k, String v) {
        return "<tr><td>" + k + "</td><td>&nbsp;&nbsp;</td><td><b>" + v + "</b></td></tr>";
    }

    @Override
    public void programChanged() {
    }

    @Override
    public void stateChanged() {
        refresh();
    }
}
