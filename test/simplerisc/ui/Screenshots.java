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
