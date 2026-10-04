package simplerisc.ui;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/**
 * Developer tool: drives the real window through scenarios and saves screenshots (needs a display,
 * e.g. {@code xvfb-run}). Usage: {@code Screenshots outDir scenario...}
 */
public final class Screenshots {
    private static MainWindow w;
    private static File outDir;

    static void ui(Runnable r) throws Exception {
        SwingUtilities.invokeAndWait(r);
        Thread.sleep(250);
        SwingUtilities.invokeAndWait(new Runnable() {
            @Override
            public void run() {
            }
        });
    }

    static void shot(String name) throws Exception {
        Thread.sleep(400);
        Rectangle r = w.getBounds();
        BufferedImage img = new Robot().createScreenCapture(r);
        ImageIO.write(img, "png", new File(outDir, name + ".png"));
        System.out.println("saved " + name);
    }

    static void key(Robot r, int code, boolean shift) {
        key(r, code, shift, false);
    }

    static void key(Robot r, int code, boolean shift, boolean ctrl) {
        if (shift) {
            r.keyPress(java.awt.event.KeyEvent.VK_SHIFT);
        }
        if (ctrl) {
            r.keyPress(java.awt.event.KeyEvent.VK_CONTROL);
        }
        r.keyPress(code);
        r.keyRelease(code);
        if (ctrl) {
            r.keyRelease(java.awt.event.KeyEvent.VK_CONTROL);
        }
        if (shift) {
            r.keyRelease(java.awt.event.KeyEvent.VK_SHIFT);
        }
    }

    static void report(String what, boolean ok) {
        System.out.println((ok ? "PASS  " : "FAIL  ") + what);
    }

    static void tab(final int i) throws Exception {
        ui(new Runnable() {
            @Override
            public void run() {
                w.rightTabs().setSelectedIndex(i);
            }
        });
    }

    static void load(final String src) throws Exception {
        ui(new Runnable() {
            @Override
            public void run() {
                w.loadProgram(src);
            }
        });
    }

    static void steps(final int n) throws Exception {
        ui(new Runnable() {
            @Override
            public void run() {
                for (int i = 0; i < n; i++) {
                    w.machine().step();
                }
            }
        });
    }

    public static void main(String[] args) throws Exception {
        outDir = new File(args[0]);
        outDir.mkdirs();
        SwingUtilities.invokeAndWait(new Runnable() {
            @Override
            public void run() {
                w = new MainWindow();
                w.setSize(new Dimension(1360, 860));
                w.setLocation(0, 0);
                w.setVisible(true);
                w.positionDividers();
            }
        });
        Thread.sleep(800);
        for (int a = 1; a < args.length; a++) {
            scenario(args[a]);
        }
        System.exit(0);
    }

    static void scenario(String name) throws Exception {
        if (name.equals("initial")) {
            shot("initial");
        } else if (name.equals("factorial")) {
            ui(new Runnable() {
                @Override
                public void run() {
                    w.loadExample("07");
                    w.machine().toggleBreakpoint(5);
                }
            });
            steps(26);
            shot("factorial_registers");
            tab(1);
            shot("factorial_machinecode");
            tab(2);
            shot("factorial_memory");
            tab(3);
            shot("factorial_callstack");
            tab(4);
            shot("factorial_stats");
        } else if (name.equals("sort")) {
            ui(new Runnable() {
                @Override
                public void run() {
                    w.loadExample("11");
                    w.machine().run();
                }
            });
            Thread.sleep(1000);
            tab(2);
            shot("sort_done");
        } else if (name.equals("errors")) {
            load(".main:\n    mov r1, 5\n    movv r2, 6\n    add r1, r2\n    mov r3, 70000\n    b .nowhere\n    ld r1, 3 r2\n");
            ui(new Runnable() {
                @Override
                public void run() {
                    w.machine().step();
                }
            });
            shot("errors");
        } else if (name.equals("runtime")) {
            load(".main:\n    mov r1, 7\n    mov r2, 0\n    div r3, r1, r2\n    .print r3\n");
            steps(3);
            shot("runtime_error");
        } else if (name.equals("interaction")) {
            final Robot robot = new Robot();
            robot.setAutoDelay(60);
            load(".main:\n    mov r1, 1\n    mov r2, 2\n    mov r3, 3\n    mov r4, 4\n");
            java.awt.Point p = w.editor().getLocationOnScreen();
            robot.mouseMove(p.x + 200, p.y + 60);
            robot.mousePress(java.awt.event.InputEvent.BUTTON1_DOWN_MASK);
            robot.mouseRelease(java.awt.event.InputEvent.BUTTON1_DOWN_MASK);
            Thread.sleep(300);
            key(robot, java.awt.event.KeyEvent.VK_F7, false);
            key(robot, java.awt.event.KeyEvent.VK_F7, false);
            Thread.sleep(300);
            report("F7 steps twice", w.machine().cpu().stats.instructions == 2);
            key(robot, java.awt.event.KeyEvent.VK_F7, true);
            Thread.sleep(300);
            report("Shift+F7 steps back", w.machine().cpu().stats.instructions == 1);
            // gutter click on line 4 toggles a breakpoint
            java.awt.Point g = w.editor().getLocationOnScreen();
            java.awt.Point lp = w.editor().pointOfLine(4);
            robot.mouseMove(g.x - 40, g.y + lp.y + 8);
            robot.mousePress(java.awt.event.InputEvent.BUTTON1_DOWN_MASK);
            robot.mouseRelease(java.awt.event.InputEvent.BUTTON1_DOWN_MASK);
            Thread.sleep(300);
            report("gutter click sets breakpoint on line 4", w.machine().breakpointLines().contains(4));
            key(robot, java.awt.event.KeyEvent.VK_F5, false);
            Thread.sleep(800);
            report("F5 runs to the breakpoint", w.machine().currentLine() == 4 && !w.machine().isRunning());
            robot.mouseMove(g.x - 40, g.y + lp.y + 8);
            robot.mousePress(java.awt.event.InputEvent.BUTTON1_DOWN_MASK);
            robot.mouseRelease(java.awt.event.InputEvent.BUTTON1_DOWN_MASK);
            Thread.sleep(300);
            report("second gutter click clears it", w.machine().breakpointLines().isEmpty());
            key(robot, java.awt.event.KeyEvent.VK_F5, false);
            Thread.sleep(800);
            report("F5 finishes the program", w.machine().cpu().status() == simplerisc.core.Cpu.Status.HALTED);
            key(robot, java.awt.event.KeyEvent.VK_R, false, true);
            Thread.sleep(300);
            report("Ctrl+R resets", w.machine().cpu().stats.instructions == 0);
            // typing in the editor re-assembles and shows the error
            robot.mouseMove(p.x + 200, p.y + 60);
            robot.mousePress(java.awt.event.InputEvent.BUTTON1_DOWN_MASK);
            robot.mouseRelease(java.awt.event.InputEvent.BUTTON1_DOWN_MASK);
            key(robot, java.awt.event.KeyEvent.VK_END, false, true);
            for (char c : "movv".toCharArray()) {
                key(robot, java.awt.event.KeyEvent.getExtendedKeyCodeForChar(c), false);
            }
            Thread.sleep(900);
            report("typing a bad mnemonic is reported live", w.machine().program().hasErrors());
            shot("interaction");
        } else if (name.equals("help")) {
            ui(new Runnable() {
                @Override
                public void run() {
                    HelpDialogs.reference(w, Theme.LIGHT);
                }
            });
            Thread.sleep(800);
            BufferedImage img = new Robot().createScreenCapture(new Rectangle(0, 0, 1600, 1000));
            ImageIO.write(img, "png", new File(outDir, "help.png"));
            System.out.println("saved help");
        } else if (name.equals("themes")) {
            ui(new Runnable() {
                @Override
                public void run() {
                    w.loadExample("05");
                }
            });
            steps(14);
            Prefs.put("theme", Theme.DARK.name);
            ui(new Runnable() {
                @Override
                public void run() {
                    w.setTheme(Theme.DARK);
                }
            });
            tab(2);
            shot("theme_dark");
            ui(new Runnable() {
                @Override
                public void run() {
                    w.setTheme(Theme.PROJECTOR);
                }
            });
            tab(1);
            shot("theme_projector");
            ui(new Runnable() {
                @Override
                public void run() {
                    w.setTheme(Theme.LIGHT);
                }
            });
        }
    }
}
