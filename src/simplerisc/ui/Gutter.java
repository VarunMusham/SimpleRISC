package simplerisc.ui;

import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.swing.JComponent;
import javax.swing.text.BadLocationException;
import javax.swing.text.Element;
import simplerisc.core.Diagnostic;

/** Line numbers, breakpoint dots, the current-instruction arrow and error markers next to the editor. */
public final class Gutter extends JComponent {
    private static final long serialVersionUID = 1L;

    private final CodeEditor editor;
    private Theme theme = Theme.LIGHT;
    private Set<Integer> breakpoints = new HashSet<Integer>();
    private java.util.function.IntConsumer onLineClicked = new java.util.function.IntConsumer() {
        @Override
        public void accept(int line) {
        }
    };

    public Gutter(CodeEditor editor) {
        this.editor = editor;
        javax.swing.ToolTipManager.sharedInstance().registerComponent(this);
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                int line = lineAt(e.getY());
                if (line > 0) {
                    onLineClicked.accept(line);
                }
            }
        });
        setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        editor.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            private int digits = 3;

            private void check() {
                int d = Integer.toString(Gutter.this.editor.lineCount()).length();
                if (d != digits) {
                    digits = d;
                    revalidate();
                }
                repaint();
            }

            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent e) {
                check();
            }

            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent e) {
                check();
            }

            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent e) {
            }
        });
    }

    public void setOnLineClicked(java.util.function.IntConsumer c) {
        onLineClicked = c;
    }

    public void setBreakpoints(Set<Integer> lines) {
        breakpoints = new HashSet<Integer>(lines);
        repaint();
    }

    public void applyTheme(Theme t) {
        theme = t;
        setFont(editor.getFont());
        revalidate();
        repaint();
    }

    private int lineAt(int y) {
        int offset = editor.viewToModel(new Point(0, y));
        return editor.lineOfOffset(offset);
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics fm = getFontMetrics(editor.getFont());
        int digits = Math.max(3, Integer.toString(editor.lineCount()).length());
        return new Dimension(fm.charWidth('0') * digits + 44, 10);
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        int line = lineAt(e.getY());
        List<Diagnostic> ds = editor.diagnosticsOnLine(line);
        if (!ds.isEmpty()) {
            StringBuilder sb = new StringBuilder("<html>");
            for (Diagnostic d : ds) {
                sb.append(d.isError() ? "<b>Error:</b> " : "<b>Warning:</b> ").append(IsaReference.esc(d.message)).append("<br>");
            }
            return sb.append("</html>").toString();
        }
        return "Click to set or clear a breakpoint on line " + line;
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(theme.gutterBg);
        g.fillRect(0, 0, getWidth(), getHeight());
        g.setColor(theme.grid);
        g.drawLine(getWidth() - 1, 0, getWidth() - 1, getHeight());
        g.setFont(editor.getFont());
        FontMetrics fm = g.getFontMetrics();
        Rectangle clip = g.getClipBounds();
        Element root = editor.getDocument().getDefaultRootElement();
        int first = root.getElementIndex(editor.viewToModel(new Point(0, clip.y)));
        int last = root.getElementIndex(editor.viewToModel(new Point(0, clip.y + clip.height)));
        for (int i = first; i <= last; i++) {
            int line = i + 1;
            Rectangle r;
            try {
                r = editor.modelToView(root.getElement(i).getStartOffset());
            } catch (BadLocationException e) {
                continue;
            }
            if (r == null) {
                continue;
            }
            int cy = r.y + r.height / 2;
            boolean exec = line == editor.executionLine();
            if (exec) {
                g.setColor(theme.accent);
                int x = getWidth() - 14;
                g.fillPolygon(new int[]{x, x + 8, x}, new int[]{cy - 5, cy, cy + 5}, 3);
            }
            g.setColor(exec ? theme.fg : theme.gutterFg);
            String n = Integer.toString(line);
            g.drawString(n, getWidth() - 18 - fm.stringWidth(n), r.y + fm.getAscent());
            if (breakpoints.contains(line)) {
                g.setColor(theme.breakpoint);
                g.fillOval(4, cy - 6, 12, 12);
            }
            List<Diagnostic> ds = editor.diagnosticsOnLine(line);
            if (!ds.isEmpty()) {
                boolean err = false;
                for (Diagnostic d : ds) {
                    err |= d.isError();
                }
                g.setColor(err ? theme.error : theme.warning);
                int x = 20;
                g.fillPolygon(new int[]{x, x + 5, x + 10}, new int[]{cy + 5, cy - 5, cy + 5}, 3);
                g.setColor(theme.gutterBg);
                g.fillRect(x + 4, cy - 2, 2, 4);
            }
        }
    }
}
