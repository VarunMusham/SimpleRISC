package simplerisc.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Window;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JScrollPane;

/** Reference, shortcut and about windows. */
final class HelpDialogs {
    private HelpDialogs() {
    }

    static void show(Window owner, String title, String html, Theme theme, int width, int height) {
        JDialog d = new JDialog(owner, title);
        JEditorPane pane = new JEditorPane("text/html", html);
        pane.setEditable(false);
        pane.setBackground(theme.bg);
        pane.setCaretPosition(0);
        d.add(new JScrollPane(pane), BorderLayout.CENTER);
        d.setPreferredSize(new Dimension(width, height));
        d.pack();
        d.setLocationRelativeTo(owner);
        d.setVisible(true);
    }

    static void reference(Window owner, Theme theme) {
        show(owner, "SimpleRISC reference", IsaReference.html(theme), theme, 900, 720);
    }

    static void shortcuts(Window owner, Theme theme) {
        String html = "<html><body style='font-family:sans-serif;background:" + hex(theme.bg) + ";color:" + hex(theme.fg) + ";'>"
                + "<h2>Keyboard shortcuts</h2><table cellpadding='4' border='0'>"
                + row("F5", "Run / Pause")
                + row("F7", "Step (execute one instruction)")
                + row("Shift+F7", "Step back (undo the last instruction)")
                + row("F8", "Step over (run a whole <tt>call</tt> in one go)")
                + row("Shift+F8", "Step out (run until the current function returns)")
                + row("Ctrl+F8", "Run to the line with the cursor")
                + row("F9", "Toggle a breakpoint on the cursor line")
                + row("Ctrl+R", "Reset the processor")
                + row("Ctrl+= / Ctrl+- / Ctrl+0", "Bigger / smaller / default font (also Ctrl+mouse wheel)")
                + row("Ctrl+N / O / S", "New / Open / Save")
                + row("Ctrl+Z / Ctrl+Y", "Undo / redo typing")
                + "</table><h3>Tips</h3><ul>"
                + "<li>Click the left margin of the editor to set a breakpoint.</li>"
                + "<li>Hover over an instruction for a one-line explanation, over a red wavy underline for the error.</li>"
                + "<li>Double-click a register value to change it, e.g. to try a program with different inputs.</li>"
                + "<li>The program is assembled while you type; fix the red marks before running.</li>"
                + "</ul></body></html>";
        show(owner, "Keyboard shortcuts", html, theme, 640, 520);
    }

    static void about(Window owner, Theme theme) {
        String html = "<html><body style='font-family:sans-serif;background:" + hex(theme.bg) + ";color:" + hex(theme.fg) + ";'>"
                + "<h2>SimpleRISC Emulator</h2>"
                + "<p>An educational emulator for the <b>SimpleRISC</b> instruction set, made for lectures and labs: "
                + "single-step programs, watch every register, memory word and processor stage change, step backwards, "
                + "and see how each instruction is encoded in 32 bits.</p>"
                + "<p>Original emulator by Nikhil and Tushar (CSE, IIT Delhi). This version has a new assembler, "
                + "execution engine and user interface.</p>"
                + "<p>Command line (no GUI): <tt>java -jar emuSimpleRisc.jar --cli --trace program.asm</tt></p>"
                + "</body></html>";
        show(owner, "About", html, theme, 560, 360);
    }

    private static String row(String k, String v) {
        return "<tr><td><b><tt>" + k + "</tt></b></td><td>" + v + "</td></tr>";
    }

    private static String hex(java.awt.Color c) {
        return String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue());
    }
}
