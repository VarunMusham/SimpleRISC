package simplerisc.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextPane;
import javax.swing.table.AbstractTableModel;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import simplerisc.core.Cpu;
import simplerisc.core.Diagnostic;

/** Bottom tabs: program output, assembler problems and the execution trace. */
public final class ConsolePanel extends JTabbedPane implements Machine.Listener, Themed {
    private static final long serialVersionUID = 1L;
    private static final int MAX_OUTPUT_LINES = 1000;

    private final Machine machine;
    private final JTextPane output = new JTextPane();
    private final JTable problems;
    private final JTable trace;
    private final JButton exportButton = new JButton("Export CSV…");
    private final JButton clearButton = new JButton("Clear");
    private java.util.function.IntConsumer onGotoLine = new java.util.function.IntConsumer() {
        @Override
        public void accept(int line) {
        }
    };
    private Theme theme = Theme.LIGHT;
    private int fontSize = 14;

    private final AbstractTableModel problemModel = new AbstractTableModel() {
        private static final long serialVersionUID = 1L;

        @Override
        public int getRowCount() {
            return machine.program().diagnostics.size();
        }

        @Override
        public int getColumnCount() {
            return 4;
        }

        @Override
        public String getColumnName(int c) {
            return new String[]{"", "Line", "Col", "Message"}[c];
        }

        @Override
        public Object getValueAt(int r, int c) {
            Diagnostic d = machine.program().diagnostics.get(r);
            switch (c) {
                case 0: return d.isError() ? "✖" : "⚠";
                case 1: return d.line;
                case 2: return d.startCol + 1;
                default: return d.message;
            }
        }
    };

    private final AbstractTableModel traceModel = new AbstractTableModel() {
        private static final long serialVersionUID = 1L;

        @Override
        public int getRowCount() {
            return machine.trace().size();
        }

        @Override
        public int getColumnCount() {
            return 5;
        }

        @Override
        public String getColumnName(int c) {
            return new String[]{"#", "Address", "Line", "Instruction", "Effect"}[c];
        }

        @Override
        public Object getValueAt(int r, int c) {
            Machine.TraceRow row = machine.trace().get(r);
            switch (c) {
                case 0: return row.gap ? "" : Long.toString(row.index);
                case 1: return row.gap ? "" : Fmt.addr(row.pc);
                case 2: return row.gap ? "" : Integer.toString(row.line);
                case 3: return row.instruction;
                default: return row.effect;
            }
        }
    };

    public ConsolePanel(Machine machine, final Runnable exportAction) {
        this.machine = machine;
        machine.addListener(this);
        output.setEditable(false);
        problems = new JTable(problemModel);
        trace = new JTable(traceModel);
        problems.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int row = problems.rowAtPoint(e.getPoint());
                if (row >= 0) {
                    onGotoLine.accept(ConsolePanel.this.machine.program().diagnostics.get(row).line);
                }
            }
        });
        trace.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int row = trace.rowAtPoint(e.getPoint());
                if (row >= 0 && e.getClickCount() == 2) {
                    int line = ConsolePanel.this.machine.trace().get(row).line;
                    if (line > 0) {
                        onGotoLine.accept(line);
                    }
                }
            }
        });
        addTab("Output", new JScrollPane(output));
        addTab("Problems", new JScrollPane(problems));
        JPanel tracePane = new JPanel(new BorderLayout());
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        bar.setOpaque(false);
        clearButton.addActionListener(new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                ConsolePanel.this.machine.clearTrace();
            }
        });
        exportButton.addActionListener(new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                exportAction.run();
            }
        });
        bar.add(clearButton);
        bar.add(exportButton);
        tracePane.add(bar, BorderLayout.NORTH);
        tracePane.add(new JScrollPane(trace), BorderLayout.CENTER);
        addTab("Execution trace", tracePane);
        applyTheme(Theme.LIGHT, 14);
    }

    public void setOnGotoLine(java.util.function.IntConsumer c) {
        onGotoLine = c;
    }

    public void showProblems() {
        setSelectedIndex(1);
    }

    public void showOutput() {
        setSelectedIndex(0);
    }

    @Override
    public void applyTheme(final Theme t, int size) {
        theme = t;
        fontSize = size;
        output.setBackground(t.bg);
        output.setFont(new Font(Font.MONOSPACED, Font.PLAIN, size));
        Tables.apply(problems, t, size, new Tables.Style() {
            @Override
            public Color background(int row, int col) {
                return null;
            }

            @Override
            public Color foreground(int row, int col) {
                Diagnostic d = machine.program().diagnostics.get(row);
                return col == 0 ? (d.isError() ? t.error : t.warning) : null;
            }

            @Override
            public boolean bold(int row, int col) {
                return false;
            }
        }, 1, 2);
        Tables.setWidths(problems, 30, 60, 50, 800);
        Tables.apply(trace, t, size, new Tables.Style() {
            @Override
            public Color background(int row, int col) {
                return null;
            }

            @Override
            public Color foreground(int row, int col) {
                List<Machine.TraceRow> rows = machine.trace();
                if (row >= rows.size()) {
                    return null;
                }
                Machine.TraceRow r = rows.get(row);
                return r.error ? t.error : r.gap ? t.muted : col == 4 ? t.accent : null;
            }

            @Override
            public boolean bold(int row, int col) {
                return col == 3;
            }
        }, 0, 1, 2);
        Tables.setWidths(trace, 60, 80, 50, 240, 600);
        refreshAll();
    }

    private void append(StyledDocument doc, String text, Color color, boolean bold) {
        SimpleAttributeSet a = new SimpleAttributeSet();
        StyleConstants.setForeground(a, color);
        StyleConstants.setBold(a, bold);
        try {
            doc.insertString(doc.getLength(), text, a);
        } catch (BadLocationException e) {
            // ignore
        }
    }

    private void refreshAll() {
        refreshOutput();
        problemModel.fireTableDataChanged();
        Tables.setWidths(problems, 30, 60, 50, 800);
        refreshTrace();
        int n = machine.program().diagnostics.size();
        setTitleAt(1, n == 0 ? "Problems" : "Problems (" + n + ")");
    }

    private void refreshOutput() {
        Cpu cpu = machine.cpu();
        StyledDocument doc = output.getStyledDocument();
        try {
            doc.remove(0, doc.getLength());
        } catch (BadLocationException e) {
            // ignore
        }
        List<Cpu.Print> prints = cpu.prints();
        int from = Math.max(0, prints.size() - MAX_OUTPUT_LINES);
        if (from > 0) {
            append(doc, "… " + from + " earlier lines not shown\n", theme.muted, false);
        }
        for (int i = from; i < prints.size(); i++) {
            append(doc, prints.get(i).text + "\n", theme.output, true);
        }
        boolean initial = cpu.stats.instructions == 0 && cpu.status() == Cpu.Status.READY && !machine.program().hasErrors();
        if (machine.hasOutcome()) {
            Machine.Kind k = machine.statusKind();
            Color c = k == Machine.Kind.ERROR ? theme.error : k == Machine.Kind.WARN ? theme.warning
                    : k == Machine.Kind.OK ? theme.ok : theme.muted;
            append(doc, (prints.isEmpty() ? "" : "\n") + machine.statusText() + "\n", c, k != Machine.Kind.INFO);
        } else if (prints.isEmpty() && initial) {
            if (!machine.banner().isEmpty()) {
                append(doc, machine.banner() + "\n\n", theme.fg, false);
            }
            append(doc, "Program output appears here (.print r1 shows a register).\n", theme.muted, false);
        }
        output.setCaretPosition(doc.getLength());
    }

    private void refreshTrace() {
        int before = traceModel.getRowCount();
        traceModel.fireTableDataChanged();
        Tables.setWidths(trace, 60, 80, 50, 240, 600);
        int rows = machine.trace().size();
        if (rows > 0) {
            trace.scrollRectToVisible(trace.getCellRect(rows - 1, 0, true));
        }
        exportButton.setEnabled(rows > 0);
        clearButton.setEnabled(rows > 0 || before > 0);
    }

    @Override
    public void programChanged() {
        refreshAll();
    }

    @Override
    public void stateChanged() {
        refreshAll();
    }
}
