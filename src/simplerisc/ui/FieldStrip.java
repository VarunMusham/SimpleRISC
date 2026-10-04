package simplerisc.ui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;
import javax.swing.JComponent;
import simplerisc.core.Encoding;
import simplerisc.core.Instruction;

/** Draws the 32-bit encoding of one instruction as labelled boxes (opcode | I | rd | rs1 | ...). */
public final class FieldStrip extends JComponent implements Themed {
    private static final long serialVersionUID = 1L;
    private static final int[] PALETTE = {0xC0392B, 0x2980B9, 0x27AE60, 0x8E44AD, 0xD35400, 0x16A085};

    private Instruction instruction;
    private Theme theme = Theme.LIGHT;
    private int fontSize = 14;

    public void setInstruction(Instruction in) {
        instruction = in;
        repaint();
    }

    @Override
    public void applyTheme(Theme t, int size) {
        theme = t;
        fontSize = size;
        revalidate();
        repaint();
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(300, fontSize * 5 + 18);
    }

    @Override
    public Dimension getMinimumSize() {
        return new Dimension(200, fontSize * 5 + 18);
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(theme.panelBg);
        g.fillRect(0, 0, getWidth(), getHeight());
        Font small = new Font(Font.SANS_SERIF, Font.PLAIN, Math.max(10, fontSize - 3));
        Font mono = new Font(Font.MONOSPACED, Font.BOLD, fontSize);
        if (instruction == null) {
            g.setColor(theme.muted);
            g.setFont(small);
            g.drawString("Select an instruction to see how it is encoded in 32 bits.", 8, 24);
            return;
        }
        List<Encoding.Field> fields = Encoding.fields(instruction);
        double total = 0;
        double[] weights = new double[fields.size()];
        for (int i = 0; i < weights.length; i++) {
            weights[i] = 40 + fields.get(i).width * 6;
            total += weights[i];
        }
        int avail = getWidth() - 8;
        double scale = avail / total;
        int x = 4;
        int boxH = fontSize * 4 + 8;
        int y = 6;
        for (int i = 0; i < weights.length; i++) {
            Encoding.Field f = fields.get(i);
            int w = (int) Math.round(weights[i] * scale);
            Color base = f.name.equals("unused") ? theme.muted : new Color(PALETTE[i % PALETTE.length]);
            g.setColor(new Color(base.getRed(), base.getGreen(), base.getBlue(), 45));
            g.fillRoundRect(x, y, w - 3, boxH, 8, 8);
            g.setColor(base);
            g.drawRoundRect(x, y, w - 3, boxH, 8, 8);
            g.setClip(x + 2, y, w - 7, boxH);
            g.setFont(small);
            g.setColor(base);
            FontMetrics sm = g.getFontMetrics();
            String title = f.name + " [" + f.width + "]";
            g.drawString(title, x + 5, y + sm.getAscent() + 2);
            g.setFont(mono);
            g.setColor(theme.fg);
            FontMetrics mm = g.getFontMetrics();
            g.drawString(f.bits(), x + 5, y + sm.getHeight() + mm.getAscent() + 2);
            g.setFont(small);
            g.setColor(theme.muted);
            g.drawString(f.meaning, x + 5, y + boxH - 5);
            g.setClip(null);
            x += w;
        }
        g.setFont(small);
        g.setColor(theme.muted);
        g.drawString("bit 31", 4, y + boxH + sm(g) + 2);
        String right = "bit 0";
        g.drawString(right, getWidth() - 4 - g.getFontMetrics().stringWidth(right), y + boxH + sm(g) + 2);
    }

    private int sm(Graphics2D g) {
        return g.getFontMetrics().getAscent();
    }
}
