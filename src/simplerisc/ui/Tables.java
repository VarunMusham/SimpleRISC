package simplerisc.ui;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;

/** Shared table styling for all views. */
final class Tables {
    private Tables() {
    }

    /** Per-cell appearance hook; any method may return null for the default. */
    interface Style {
        Color background(int row, int col);

        Color foreground(int row, int col);

        boolean bold(int row, int col);
    }

    static void apply(final JTable table, final Theme theme, int fontSize, final Style style, final int... rightAligned) {
        table.setFont(new Font(Font.MONOSPACED, Font.PLAIN, fontSize));
        table.setRowHeight(fontSize + 6);
        table.setBackground(theme.bg);
        table.setForeground(theme.fg);
        table.setGridColor(theme.grid);
        table.setSelectionBackground(theme.selection);
        table.setSelectionForeground(theme.selectionFg);
        table.setShowVerticalLines(false);
        table.setFillsViewportHeight(true);
        table.setIntercellSpacing(new java.awt.Dimension(0, 1));
        JTableHeader header = table.getTableHeader();
        header.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.max(11, fontSize - 2)));
        header.setBackground(theme.gutterBg);
        header.setForeground(theme.fg);
        header.setReorderingAllowed(false);
        final DefaultTableCellRenderer renderer = new DefaultTableCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            public Component getTableCellRendererComponent(JTable t, Object value, boolean selected, boolean focus,
                                                           int row, int col) {
                JLabel c = (JLabel) super.getTableCellRendererComponent(t, value, selected, false, row, col);
                int mrow = t.convertRowIndexToModel(row);
                Color bg = style == null ? null : style.background(mrow, col);
                Color fg = style == null ? null : style.foreground(mrow, col);
                boolean bold = style != null && style.bold(mrow, col);
                if (selected) {
                    c.setBackground(theme.selection);
                    c.setForeground(theme.selectionFg);
                } else {
                    c.setBackground(bg != null ? bg : (row % 2 == 1 ? theme.altRow : theme.bg));
                    c.setForeground(fg != null ? fg : theme.fg);
                }
                c.setFont(t.getFont().deriveFont(bold ? Font.BOLD : Font.PLAIN));
                boolean right = false;
                for (int r : rightAligned) {
                    right |= r == col;
                }
                c.setHorizontalAlignment(right ? SwingConstants.RIGHT : SwingConstants.LEFT);
                c.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 6, 0, 6));
                return c;
            }
        };
        table.setDefaultRenderer(Object.class, renderer);
        table.setDefaultRenderer(String.class, renderer);
        table.setDefaultRenderer(Integer.class, renderer);
        table.setDefaultRenderer(Long.class, renderer);
        table.repaint();
    }

    static void setWidths(JTable table, int... widths) {
        for (int i = 0; i < widths.length && i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
    }
}
