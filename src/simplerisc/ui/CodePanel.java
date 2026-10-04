package simplerisc.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import javax.swing.table.AbstractTableModel;
import simplerisc.core.Encoding;
import simplerisc.core.Instruction;
import simplerisc.core.Program;

/** The assembled program as machine code: address, 32-bit word, instruction, source line. */
public final class CodePanel extends JPanel implements Machine.Listener, Themed {
    private static final long serialVersionUID = 1L;

    private final Machine machine;
    private final JTable table;
    private final FieldStrip strip = new FieldStrip();
    private final JLabel caption = new JLabel(" ");
    private Theme theme = Theme.LIGHT;
    private boolean adjusting;

    private final AbstractTableModel model = new AbstractTableModel() {
        private static final long serialVersionUID = 1L;

        @Override
        public int getRowCount() {
            return machine.program().size();
        }

        @Override
        public int getColumnCount() {
            return 5;
        }

        @Override
        public String getColumnName(int c) {
            return new String[]{"", "Address", "Machine code", "Instruction", "Line"}[c];
        }

        @Override
        public Object getValueAt(int r, int c) {
            Instruction in = machine.program().instructions.get(r);
            switch (c) {
                case 0:
                    return machine.breakpointLines().contains(in.line) ? "●" : (in.address == machine.cpu().pc() && machine.cpu().isRunnable() ? "▶" : "");
                case 1:
                    return Fmt.addr(in.address);
                case 2:
                    return Fmt.hex(Encoding.encode(in));
                case 3:
                    String label = machine.program().labelAt(in.address);
                    return (label != null ? "." + label + ":  " : "") + in;
                default:
                    return in.line;
            }
        }
    };

    public CodePanel(Machine machine) {
        super(new BorderLayout(0, 4));
        this.machine = machine;
        machine.addListener(this);
        table = new JTable(model);
        table.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        table.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
            @Override
            public void valueChanged(ListSelectionEvent e) {
                if (!e.getValueIsAdjusting() && !adjusting) {
                    showSelected();
                }
            }
        });
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    int row = table.rowAtPoint(e.getPoint());
                    if (row >= 0) {
                        CodePanel.this.machine.toggleBreakpoint(CodePanel.this.machine.program().instructions.get(row).line);
                    }
                }
            }
        });
        table.setToolTipText("Double-click an instruction to toggle a breakpoint on it");
        JPanel south = new JPanel(new BorderLayout());
        south.setOpaque(false);
        south.add(caption, BorderLayout.NORTH);
        south.add(strip, BorderLayout.CENTER);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);
        applyTheme(Theme.LIGHT, 14);
    }

    @Override
    public void applyTheme(Theme t, int fontSize) {
        theme = t;
        setBackground(t.panelBg);
        caption.setFont(new Font(Font.MONOSPACED, Font.BOLD, fontSize));
        caption.setForeground(t.fg);
        strip.applyTheme(t, fontSize);
        Tables.apply(table, t, fontSize, new Tables.Style() {
            @Override
            public Color background(int row, int col) {
                Program p = CodePanel.this.machine.program();
                Instruction in = p.instructions.get(row);
                if (CodePanel.this.machine.cpu().isRunnable() && in.address == CodePanel.this.machine.cpu().pc()) {
                    return theme.execLine;
                }
                return null;
            }

            @Override
            public Color foreground(int row, int col) {
                if (col == 0) {
                    return theme.breakpoint;
                }
                return col == 4 ? theme.muted : null;
            }

            @Override
            public boolean bold(int row, int col) {
                return col == 3;
            }
        }, 1, 4);
        Tables.setWidths(table, 28, 80, 120, 260, 50);
        refresh();
    }

    private void refresh() {
        model.fireTableDataChanged();
        Tables.setWidths(table, 28, 80, 120, 260, 50);
        int pcRow = machine.cpu().isRunnable() ? machine.cpu().pc() / 4 : -1;
        adjusting = true;
        try {
            if (pcRow >= 0 && pcRow < table.getRowCount()) {
                table.setRowSelectionInterval(pcRow, pcRow);
                table.scrollRectToVisible(table.getCellRect(pcRow, 0, true));
            } else {
                table.clearSelection();
            }
        } finally {
            adjusting = false;
        }
        showSelected();
    }

    private void showSelected() {
        int row = table.getSelectedRow();
        Program p = machine.program();
        if (row < 0 || row >= p.size()) {
            strip.setInstruction(null);
            caption.setText(p.size() == 0 ? " " : " Select an instruction to see its 32-bit encoding");
            return;
        }
        Instruction in = p.instructions.get(row);
        strip.setInstruction(in);
        caption.setText(" " + Fmt.addr(in.address) + ":  " + in + "   →   " + Fmt.hex(Encoding.encode(in)));
    }

    @Override
    public void programChanged() {
    }

    @Override
    public void stateChanged() {
        refresh();
    }
}
