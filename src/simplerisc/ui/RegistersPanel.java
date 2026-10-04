package simplerisc.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.AbstractTableModel;
import simplerisc.core.Cpu;

/** Registers r0..r15, PC and flags. Changed registers are highlighted; values can be edited for demos. */
public final class RegistersPanel extends JPanel implements Machine.Listener, Themed {
    private static final long serialVersionUID = 1L;

    private final Machine machine;
    private final JTable table;
    private final JLabel pcLabel = new JLabel();
    private final JLabel eLabel = new JLabel(" E = 0 ", JLabel.CENTER);
    private final JLabel gtLabel = new JLabel(" GT = 0 ", JLabel.CENTER);
    private final JComboBox<Fmt.Mode> formatBox = new JComboBox<Fmt.Mode>(Fmt.Mode.values());
    private Theme theme = Theme.LIGHT;
    private boolean[] changed = new boolean[Cpu.NUM_REGS];
    private boolean updatingBox;
    private Fmt.Mode lastMode;
    private final JLabel showAsLabel = new JLabel("Show as:");

    private final AbstractTableModel model = new AbstractTableModel() {
        private static final long serialVersionUID = 1L;

        @Override
        public int getRowCount() {
            return Cpu.NUM_REGS;
        }

        @Override
        public int getColumnCount() {
            return 3;
        }

        @Override
        public String getColumnName(int c) {
            return c == 0 ? "Register" : c == 1 ? "Value" : machine.mode() == Fmt.Mode.HEX ? "Decimal" : "Hex";
        }

        @Override
        public Object getValueAt(int r, int c) {
            int v = machine.cpu().reg(r);
            if (c == 0) {
                return r == Cpu.SP ? "r14 (sp)" : r == Cpu.RA ? "r15 (ra)" : "r" + r;
            }
            if (c == 1) {
                return Fmt.value(v, machine.mode());
            }
            return machine.mode() == Fmt.Mode.HEX ? Integer.toString(v) : Fmt.hex(v);
        }

        @Override
        public boolean isCellEditable(int r, int c) {
            return c == 1 && !machine.isRunning();
        }

        @Override
        public void setValueAt(Object value, int r, int c) {
            Integer v = Fmt.parse(String.valueOf(value));
            if (v == null) {
                java.awt.Toolkit.getDefaultToolkit().beep();
                return;
            }
            machine.setRegister(r, v);
        }
    };

    public RegistersPanel(Machine machine) {
        super(new BorderLayout(0, 4));
        this.machine = machine;
        machine.addListener(this);
        table = new JTable(model);
        table.setToolTipText("Double-click a value to change it (useful for demos). Accepts decimal, 0x hex and 0b binary.");

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        JPanel flags = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        flags.setOpaque(false);
        flags.add(pcLabel);
        eLabel.setOpaque(true);
        gtLabel.setOpaque(true);
        eLabel.setToolTipText("Flag E: set by cmp when the two operands are equal");
        gtLabel.setToolTipText("Flag GT: set by cmp when the first operand is greater (signed)");
        flags.add(eLabel);
        flags.add(gtLabel);
        top.add(flags, BorderLayout.CENTER);
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        bottom.setOpaque(false);
        bottom.add(showAsLabel);
        formatBox.setSelectedItem(machine.mode());
        formatBox.addActionListener(new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                if (!updatingBox) {
                    RegistersPanel.this.machine.setMode((Fmt.Mode) formatBox.getSelectedItem());
                }
            }
        });
        bottom.add(formatBox);
        top.add(bottom, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        applyTheme(Theme.LIGHT, 14);
    }

    @Override
    public void applyTheme(Theme t, int fontSize) {
        theme = t;
        setBackground(t.panelBg);
        Font mono = new Font(Font.MONOSPACED, Font.BOLD, fontSize);
        pcLabel.setFont(mono);
        pcLabel.setForeground(t.fg);
        showAsLabel.setForeground(t.fg);
        eLabel.setFont(mono);
        gtLabel.setFont(mono);
        Tables.apply(table, t, fontSize, new Tables.Style() {
            @Override
            public Color background(int row, int col) {
                return changed[row] ? theme.changed : null;
            }

            @Override
            public Color foreground(int row, int col) {
                return col == 2 ? theme.muted : null;
            }

            @Override
            public boolean bold(int row, int col) {
                return changed[row] || row == Cpu.SP || row == Cpu.RA;
            }
        }, 1, 2);
        Tables.setWidths(table, 90, 230, 130);
        refresh();
    }

    private void refresh() {
        Cpu cpu = machine.cpu();
        changed = machine.changedRegisters();
        int pc = cpu.pc();
        pcLabel.setText("PC = " + Fmt.addr(pc) + (cpu.program.describeAddress(pc).startsWith(".") && cpu.isRunnable()
                ? "  " + cpu.program.describeAddress(pc) : ""));
        eLabel.setText(" E = " + (cpu.flagE() ? 1 : 0) + " ");
        gtLabel.setText(" GT = " + (cpu.flagGT() ? 1 : 0) + " ");
        eLabel.setBackground(cpu.flagE() ? theme.accent : theme.gutterBg);
        eLabel.setForeground(cpu.flagE() ? Color.WHITE : theme.muted);
        gtLabel.setBackground(cpu.flagGT() ? theme.accent : theme.gutterBg);
        gtLabel.setForeground(cpu.flagGT() ? Color.WHITE : theme.muted);
        if (formatBox.getSelectedItem() != machine.mode()) {
            updatingBox = true;
            formatBox.setSelectedItem(machine.mode());
            updatingBox = false;
        }
        if (lastMode != machine.mode()) {
            lastMode = machine.mode();
            model.fireTableStructureChanged();
            applyColumnWidths();
        } else if (!table.isEditing()) {
            model.fireTableDataChanged();
        }
    }

    private void applyColumnWidths() {
        Tables.setWidths(table, 90, 230, 130);
    }

    @Override
    public void programChanged() {
    }

    @Override
    public void stateChanged() {
        refresh();
    }
}
