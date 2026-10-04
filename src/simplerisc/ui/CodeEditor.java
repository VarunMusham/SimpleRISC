package simplerisc.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.event.MouseWheelListener;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.AbstractAction;
import javax.swing.JViewport;
import javax.swing.KeyStroke;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.UndoableEditEvent;
import javax.swing.event.UndoableEditListener;
import javax.swing.text.AbstractDocument;
import javax.swing.text.BadLocationException;
import javax.swing.text.Element;
import javax.swing.text.Highlighter;
import javax.swing.text.JTextComponent;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import javax.swing.undo.UndoManager;
import simplerisc.core.Assembler;
import simplerisc.core.Diagnostic;
import simplerisc.core.Opcode;
import simplerisc.core.Program;

/** The assembly source editor: syntax colouring, error underlines, current-instruction highlight. */
public final class CodeEditor extends javax.swing.JTextPane {
    private static final long serialVersionUID = 1L;

    private static final Pattern TOKEN = Pattern.compile(
            "(?<label>\\.?[A-Za-z_][\\w$.]*(?=\\s*:))"
            + "|(?<reg>\\b(?:[rR]\\d+|[sS][pP]|[rR][aA])\\b)"
            + "|(?<num>'(?:\\\\.|[^'\\\\])'|(?<![\\w.$])[-+]?(?:0[xX][0-9a-fA-F]+|0[bB][01]+|\\d+)\\b)"
            + "|(?<word>\\.?[A-Za-z_][\\w$.]*)");

    private Theme theme = Theme.LIGHT;
    private int fontSize = 16;
    private final UndoManager undo = new UndoManager();
    private boolean styling;
    private final Timer restyleTimer;
    private Program program;
    private int execLine;
    private boolean execIsError;
    private Runnable onTextChanged = new Runnable() {
        @Override
        public void run() {
        }
    };
    private java.util.function.IntConsumer onZoom = new java.util.function.IntConsumer() {
        @Override
        public void accept(int delta) {
        }
    };
    private final List<Object> marks = new ArrayList<Object>();
    private final SimpleAttributeSet normal = new SimpleAttributeSet();
    private final SimpleAttributeSet kw = new SimpleAttributeSet();
    private final SimpleAttributeSet reg = new SimpleAttributeSet();
    private final SimpleAttributeSet num = new SimpleAttributeSet();
    private final SimpleAttributeSet lab = new SimpleAttributeSet();
    private final SimpleAttributeSet com = new SimpleAttributeSet();

    public CodeEditor() {
        setEditorKit(new javax.swing.text.StyledEditorKit());
        setMargin(new java.awt.Insets(4, 6, 4, 6));
        javax.swing.ToolTipManager.sharedInstance().registerComponent(this);
        restyleTimer = new Timer(120, new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                restyle();
            }
        });
        restyleTimer.setRepeats(false);

        getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                changed();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                changed();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
            }
        });
        getDocument().addUndoableEditListener(new UndoableEditListener() {
            @Override
            public void undoableEditHappened(UndoableEditEvent e) {
                if (styling) {
                    return;
                }
                if (e.getEdit() instanceof AbstractDocument.DefaultDocumentEvent
                        && ((AbstractDocument.DefaultDocumentEvent) e.getEdit()).getType() == DocumentEvent.EventType.CHANGE) {
                    return;
                }
                undo.addEdit(e.getEdit());
            }
        });
        getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_Z, KeyEvent.CTRL_DOWN_MASK), "undo");
        getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_Y, KeyEvent.CTRL_DOWN_MASK), "redo");
        getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_Z, KeyEvent.CTRL_DOWN_MASK | KeyEvent.SHIFT_DOWN_MASK), "redo");
        getActionMap().put("undo", new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                if (undo.canUndo()) {
                    undo.undo();
                }
            }
        });
        getActionMap().put("redo", new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                if (undo.canRedo()) {
                    undo.redo();
                }
            }
        });
        getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_TAB, 0), "indent");
        getActionMap().put("indent", new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                replaceSelection("    ");
            }
        });
        getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "smart-enter");
        getActionMap().put("smart-enter", new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                replaceSelection("\n" + currentIndent());
            }
        });
        addMouseWheelListener(new MouseWheelListener() {
            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                if (e.isControlDown()) {
                    onZoom.accept(e.getWheelRotation() < 0 ? 1 : -1);
                    e.consume();
                } else if (getParent() != null) {
                    getParent().dispatchEvent(javax.swing.SwingUtilities.convertMouseEvent(CodeEditor.this, e, getParent()));
                }
            }
        });
        applyTheme(Theme.LIGHT, 16);
    }

    private String currentIndent() {
        try {
            int line = getDocument().getDefaultRootElement().getElementIndex(getCaretPosition());
            Element el = getDocument().getDefaultRootElement().getElement(line);
            String text = getDocument().getText(el.getStartOffset(), el.getEndOffset() - el.getStartOffset());
            int i = 0;
            while (i < text.length() && (text.charAt(i) == ' ' || text.charAt(i) == '\t')) {
                i++;
            }
            return text.substring(0, i);
        } catch (BadLocationException e) {
            return "";
        }
    }

    public void setOnTextChanged(Runnable r) {
        onTextChanged = r;
    }

    public void setOnZoom(java.util.function.IntConsumer c) {
        onZoom = c;
    }

    private void changed() {
        restyleTimer.restart();
        onTextChanged.run();
    }

    /** Replaces the whole text and clears the undo history. */
    public void loadText(String text) {
        setText(text);
        undo.discardAllEdits();
        setCaretPosition(0);
        restyle();
    }

    // ------------------------------------------------------------------ appearance

    public void applyTheme(Theme t, int size) {
        theme = t;
        fontSize = size;
        setFont(new Font(Font.MONOSPACED, t == Theme.PROJECTOR ? Font.BOLD : Font.PLAIN, size));
        setBackground(t.bg);
        setForeground(t.fg);
        setCaretColor(t.fg);
        setSelectionColor(t.selection);
        setSelectedTextColor(t.selectionFg);
        StyleConstants.setForeground(normal, t.fg);
        StyleConstants.setForeground(kw, t.keyword);
        StyleConstants.setBold(kw, true);
        StyleConstants.setForeground(reg, t.register);
        StyleConstants.setForeground(num, t.number);
        StyleConstants.setForeground(lab, t.label);
        StyleConstants.setBold(lab, true);
        StyleConstants.setForeground(com, t.comment);
        StyleConstants.setItalic(com, true);
        restyle();
        refreshMarks();
    }

    public int lineHeightPx() {
        return getFontMetrics(getFont()).getHeight();
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return getParent() instanceof JViewport && getUI().getPreferredSize(this).width <= getParent().getWidth();
    }

    // ------------------------------------------------------------------ syntax colouring

    private void restyle() {
        if (styling) {
            return;
        }
        styling = true;
        try {
            StyledDocument doc = getStyledDocument();
            String text = doc.getText(0, doc.getLength());
            doc.setCharacterAttributes(0, text.length(), normal, true);
            String[] raw = text.split("\n", -1);
            String[] masked = Assembler.maskComments(text);
            int offset = 0;
            for (int i = 0; i < raw.length; i++) {
                styleLine(doc, raw[i], i < masked.length ? masked[i] : raw[i], offset);
                offset += raw[i].length() + 1;
            }
        } catch (BadLocationException e) {
            // document changed while styling; the next change will restyle
        } finally {
            styling = false;
        }
    }

    private void styleLine(StyledDocument doc, String raw, String masked, int offset) {
        int len = Math.min(raw.length(), masked.length());
        int i = 0;
        while (i < len) {
            if (raw.charAt(i) != masked.charAt(i)) {
                int j = i;
                while (j < len && raw.charAt(j) != masked.charAt(j)) {
                    j++;
                }
                doc.setCharacterAttributes(offset + i, j - i, com, true);
                i = j;
            } else {
                i++;
            }
        }
        Matcher m = TOKEN.matcher(masked);
        boolean seenMnemonic = false;
        boolean branch = false;
        while (m.find()) {
            SimpleAttributeSet style = null;
            if (m.group("label") != null) {
                style = lab;
            } else if (m.group("reg") != null) {
                style = reg;
            } else if (m.group("num") != null) {
                style = num;
            } else if (m.group("word") != null) {
                String w = m.group("word");
                if (!seenMnemonic) {
                    seenMnemonic = true;
                    Opcode.Lookup lk = Opcode.lookup(w);
                    if (lk != null) {
                        style = kw;
                        branch = lk.opcode.isBranch();
                    }
                } else if (branch) {
                    style = lab;
                }
            }
            if (style != null) {
                doc.setCharacterAttributes(offset + m.start(), m.end() - m.start(), style, true);
            }
        }
    }

    // ------------------------------------------------------------------ marks (current line, errors)

    public void setProgram(Program p) {
        program = p;
        refreshMarks();
    }

    public void setExecutionLine(int line, boolean isError) {
        if (line != execLine || isError != execIsError) {
            execLine = line;
            execIsError = isError;
            refreshMarks();
        }
    }

    public int executionLine() {
        return execLine;
    }

    public List<Diagnostic> diagnosticsOnLine(int line) {
        if (program == null) {
            return Collections.emptyList();
        }
        List<Diagnostic> out = new ArrayList<Diagnostic>();
        for (Diagnostic d : program.diagnostics) {
            if (d.line == line) {
                out.add(d);
            }
        }
        return out;
    }

    public int lineCount() {
        return getDocument().getDefaultRootElement().getElementCount();
    }

    public int lineStart(int line) {
        int idx = Math.max(0, Math.min(lineCount(), line) - 1);
        return getDocument().getDefaultRootElement().getElement(idx).getStartOffset();
    }

    public int lineOfOffset(int offset) {
        return getDocument().getDefaultRootElement().getElementIndex(offset) + 1;
    }

    public int caretLine() {
        return lineOfOffset(getCaretPosition());
    }

    public void gotoLine(int line) {
        int start = lineStart(line);
        setCaretPosition(start);
        requestFocusInWindow();
        try {
            Rectangle r = modelToView(start);
            if (r != null) {
                r.height *= 3;
                r.y -= r.height / 3;
                scrollRectToVisible(r);
            }
        } catch (BadLocationException e) {
            // ignore
        }
    }

    /** Scrolls so that the line is visible without moving the caret. */
    public void scrollToLine(int line) {
        try {
            Rectangle r = modelToView(lineStart(line));
            if (r != null) {
                r.height *= 4;
                r.y -= r.height / 4;
                scrollRectToVisible(r);
            }
        } catch (BadLocationException e) {
            // ignore
        }
    }

    private void refreshMarks() {
        Highlighter h = getHighlighter();
        for (Object o : marks) {
            h.removeHighlight(o);
        }
        marks.clear();
        try {
            if (execLine > 0 && execLine <= lineCount()) {
                int s = lineStart(execLine);
                marks.add(h.addHighlight(s, s, new LinePainter(execIsError ? withAlpha(theme.error, 70) : theme.execLine)));
            }
            if (program != null) {
                int len = getDocument().getLength();
                for (Diagnostic d : program.diagnostics) {
                    if (d.line < 1 || d.line > lineCount()) {
                        continue;
                    }
                    int s = Math.min(len, lineStart(d.line) + d.startCol);
                    int e = Math.min(len, lineStart(d.line) + d.endCol);
                    if (e <= s) {
                        e = Math.min(len, s + 1);
                    }
                    if (e > s) {
                        marks.add(h.addHighlight(s, e, new SquigglePainter(d.isError() ? theme.error : theme.warning)));
                    }
                }
            }
        } catch (BadLocationException e) {
            // ignore: marks are cosmetic
        }
        repaint();
    }

    private static Color withAlpha(Color c, int alpha) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha);
    }

    private static final class LinePainter implements Highlighter.HighlightPainter {
        private final Color color;

        LinePainter(Color color) {
            this.color = color;
        }

        @Override
        public void paint(Graphics g, int p0, int p1, Shape bounds, JTextComponent c) {
            try {
                Rectangle r = c.modelToView(p0);
                g.setColor(color);
                g.fillRect(0, r.y, c.getWidth(), r.height);
            } catch (BadLocationException e) {
                // ignore
            }
        }
    }

    private static final class SquigglePainter implements Highlighter.HighlightPainter {
        private final Color color;

        SquigglePainter(Color color) {
            this.color = color;
        }

        @Override
        public void paint(Graphics g, int p0, int p1, Shape bounds, JTextComponent c) {
            try {
                Rectangle a = c.modelToView(p0);
                Rectangle b = c.modelToView(p1);
                int y = a.y + a.height - 2;
                int x1 = a.x;
                int x2 = Math.max(b.x, x1 + 6);
                g.setColor(color);
                for (int x = x1; x < x2; x += 4) {
                    g.drawLine(x, y, x + 2, y - 2);
                    g.drawLine(x + 2, y - 2, x + 4, y);
                }
            } catch (BadLocationException e) {
                // ignore
            }
        }
    }

    // ------------------------------------------------------------------ tooltips

    @Override
    public String getToolTipText(MouseEvent e) {
        int offset = viewToModel(e.getPoint());
        int line = lineOfOffset(offset);
        int col = offset - lineStart(line);
        for (Diagnostic d : diagnosticsOnLine(line)) {
            if (col >= d.startCol && col <= d.endCol) {
                return "<html><b>" + (d.isError() ? "Error" : "Warning") + ":</b> " + IsaReference.esc(d.message) + "</html>";
            }
        }
        try {
            Element el = getDocument().getDefaultRootElement().getElement(line - 1);
            String text = getDocument().getText(el.getStartOffset(), el.getEndOffset() - el.getStartOffset() - 1);
            Matcher m = Pattern.compile("\\.?[A-Za-z_][\\w$.]*").matcher(text);
            while (m.find()) {
                if (col >= m.start() && col <= m.end()) {
                    String tip = IsaReference.tooltip(m.group());
                    if (tip != null && text.substring(0, m.start()).replaceAll("^\\s*(\\.?[A-Za-z_][\\w$.]*\\s*:\\s*)*", "").trim().isEmpty()) {
                        return tip;
                    }
                }
            }
        } catch (BadLocationException ex) {
            // no tooltip
        }
        return null;
    }

    public Set<Integer> linesWithMarks() {
        Set<Integer> s = new HashSet<Integer>();
        if (program != null) {
            for (Diagnostic d : program.diagnostics) {
                s.add(d.line);
            }
        }
        return s;
    }

    public Point pointOfLine(int line) {
        try {
            Rectangle r = modelToView(lineStart(line));
            return new Point(r.x, r.y);
        } catch (BadLocationException e) {
            return new Point(0, 0);
        }
    }
}
