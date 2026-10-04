package simplerisc.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JToolBar;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.CaretEvent;
import javax.swing.event.CaretListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import simplerisc.core.Cpu;

/** The application window: editor, machine views, stage explanation, console and controls. */
public final class MainWindow extends JFrame implements Machine.Listener {
    private static final long serialVersionUID = 1L;
    private static final int MIN_FONT = 10, MAX_FONT = 40, DEFAULT_FONT = 16;

    private final Machine machine = new Machine();
    private final CodeEditor editor = new CodeEditor();
    private final Gutter gutter = new Gutter(editor);
    private final JScrollPane editorScroll = new JScrollPane(editor);
    private final RegistersPanel registers = new RegistersPanel(machine);
    private final CodePanel codePanel = new CodePanel(machine);
    private final MemoryPanel memoryPanel = new MemoryPanel(machine);
    private final CallStackPanel callStackPanel = new CallStackPanel(machine);
    private final StatsPanel statsPanel = new StatsPanel(machine);
    private final StagePanel stagePanel = new StagePanel(machine);
    private final ConsolePanel console;
    private final JTabbedPane rightTabs = new JTabbedPane();
    private final JLabel statusLabel = new JLabel(" ");
    private final JLabel positionLabel = new JLabel(" ");
    private final JPanel statusBar = new JPanel(new BorderLayout());
    private final JToolBar toolbar = new JToolBar();
    private final List<Themed> themed = new ArrayList<Themed>();
    private final Timer assembleTimer;
    private JSplitPane topSplit, bottomSplit, mainSplit;

    private Theme theme;
    private int fontSize;
    private File file;
    private boolean dirty;
    private boolean loading;

    private final Action runAction = new Act("Run", "Run the program (F5); press again to pause", KeyEvent.VK_F5, 0) {
        private static final long serialVersionUID = 1L;

        @Override
        public void actionPerformed(ActionEvent e) {
            flush();
            if (machine.isRunning()) {
                machine.pause();
            } else {
                if (machine.program().hasErrors()) {
                    console.showProblems();
                }
                machine.run();
            }
        }
    };
    private final Action stepAction = new Act("Step", "Execute one instruction (F7)", KeyEvent.VK_F7, 0) {
        private static final long serialVersionUID = 1L;

        @Override
        public void actionPerformed(ActionEvent e) {
            flush();
            if (machine.program().hasErrors()) {
                console.showProblems();
            }
            machine.step();
        }
    };
    private final Action backAction = new Act("Back", "Undo the last instruction (Shift+F7)", KeyEvent.VK_F7, KeyEvent.SHIFT_DOWN_MASK) {
        private static final long serialVersionUID = 1L;

        @Override
        public void actionPerformed(ActionEvent e) {
            machine.stepBack();
        }
    };
    private final Action overAction = new Act("Step over", "Run a whole call in one go (F8)", KeyEvent.VK_F8, 0) {
        private static final long serialVersionUID = 1L;

        @Override
        public void actionPerformed(ActionEvent e) {
            flush();
            machine.stepOver();
        }
    };
    private final Action outAction = new Act("Step out", "Run until the current function returns (Shift+F8)", KeyEvent.VK_F8, KeyEvent.SHIFT_DOWN_MASK) {
        private static final long serialVersionUID = 1L;

        @Override
        public void actionPerformed(ActionEvent e) {
            flush();
            machine.stepOut();
        }
    };
    private final Action runToAction = new Act("Run to cursor", "Run until the line with the cursor (Ctrl+F8)", KeyEvent.VK_F8, KeyEvent.CTRL_DOWN_MASK) {
        private static final long serialVersionUID = 1L;

        @Override
        public void actionPerformed(ActionEvent e) {
            flush();
            machine.runToLine(editor.caretLine());
        }
    };
    private final Action resetAction = new Act("Reset", "Reset registers, memory and the PC (Ctrl+R)", KeyEvent.VK_R, KeyEvent.CTRL_DOWN_MASK) {
        private static final long serialVersionUID = 1L;

        @Override
        public void actionPerformed(ActionEvent e) {
            flush();
            machine.reset();
        }
    };
    private final Action breakpointAction = new Act("Toggle breakpoint", "Toggle a breakpoint on the cursor line (F9)", KeyEvent.VK_F9, 0) {
        private static final long serialVersionUID = 1L;

        @Override
        public void actionPerformed(ActionEvent e) {
            machine.toggleBreakpoint(editor.caretLine());
        }
    };

    /** Action with a tooltip and an accelerator. */
    private abstract static class Act extends AbstractAction {
        private static final long serialVersionUID = 1L;

        Act(String name, String tip, int key, int mods) {
            super(name);
            putValue(Action.SHORT_DESCRIPTION, tip);
            putValue(Action.ACCELERATOR_KEY, KeyStroke.getKeyStroke(key, mods));
        }
    }

    public MainWindow() {
        super("SimpleRISC Emulator");
        theme = Theme.byName(Prefs.get("theme", Theme.LIGHT.name));
        fontSize = Math.max(MIN_FONT, Math.min(MAX_FONT, Prefs.getInt("fontSize", DEFAULT_FONT)));
        machine.config.enforceAlignment = Prefs.getBool("enforceAlignment", true);
        machine.setSpeed(Prefs.getInt("speed", Machine.FAST));
        try {
            machine.setMaxSteps(Long.parseLong(Prefs.get("maxSteps", "1000000")));
        } catch (NumberFormatException e) {
            machine.setMaxSteps(1000000);
        }
        try {
            machine.setMode(Fmt.Mode.valueOf(Prefs.get("mode", Fmt.Mode.DECIMAL.name())));
        } catch (IllegalArgumentException e) {
            machine.setMode(Fmt.Mode.DECIMAL);
        }
        console = new ConsolePanel(machine, new Runnable() {
            @Override
            public void run() {
                exportTrace();
            }
        });
        console.setOnGotoLine(new java.util.function.IntConsumer() {
            @Override
            public void accept(int line) {
                editor.gotoLine(line);
            }
        });

        assembleTimer = new Timer(300, new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                machine.setSource(editor.getText());
            }
        });
        assembleTimer.setRepeats(false);

        buildLayout();
        setJMenuBar(buildMenuBar());
        wire();
        themed.add(registers);
        themed.add(codePanel);
        themed.add(memoryPanel);
        themed.add(callStackPanel);
        themed.add(statsPanel);
        themed.add(stagePanel);
        themed.add(console);
        machine.addListener(this);

        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                exit();
            }
        });
        applyAll();
        setMinimumSize(new Dimension(900, 600));
        setSize(1360, 860);
        setLocationByPlatform(true);
        java.util.List<Examples.Example> ex = Examples.all();
        if (!ex.isEmpty()) {
            loadExample(ex.get(0));
        } else {
            loadSource("", null);
        }
    }

    // ------------------------------------------------------------------ layout

    private void buildLayout() {
        editorScroll.setRowHeaderView(gutter);
        editorScroll.getVerticalScrollBar().setUnitIncrement(24);

        rightTabs.addTab("Registers", registers);
        rightTabs.addTab("Machine code", codePanel);
        rightTabs.addTab("Memory", memoryPanel);
        rightTabs.addTab("Call stack", callStackPanel);
        rightTabs.addTab("Statistics", statsPanel);

        editorScroll.setMinimumSize(new Dimension(240, 160));
        rightTabs.setMinimumSize(new Dimension(240, 160));
        stagePanel.setMinimumSize(new Dimension(300, 100));
        console.setMinimumSize(new Dimension(300, 80));
        topSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, editorScroll, rightTabs);
        topSplit.setResizeWeight(0.55);
        topSplit.setContinuousLayout(true);
        bottomSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, stagePanel, console);
        bottomSplit.setResizeWeight(0.6);
        bottomSplit.setContinuousLayout(true);
        mainSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, topSplit, bottomSplit);
        mainSplit.setResizeWeight(0.58);
        mainSplit.setContinuousLayout(true);
        JSplitPane main = mainSplit;

        toolbar.setFloatable(false);
        toolbar.setRollover(true);
        toolbar.add(button(new Act("New", "New program (Ctrl+N)", KeyEvent.VK_N, KeyEvent.CTRL_DOWN_MASK) {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                newFile();
            }
        }));
        toolbar.add(button(new Act("Open", "Open a program (Ctrl+O)", KeyEvent.VK_O, KeyEvent.CTRL_DOWN_MASK) {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                openFile();
            }
        }));
        toolbar.add(button(new Act("Save", "Save the program (Ctrl+S)", KeyEvent.VK_S, KeyEvent.CTRL_DOWN_MASK) {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                saveFile(false);
            }
        }));
        toolbar.addSeparator();
        toolbar.add(button(runAction));
        toolbar.add(button(stepAction));
        toolbar.add(button(backAction));
        toolbar.add(button(overAction));
        toolbar.add(button(outAction));
        toolbar.add(button(resetAction));
        toolbar.addSeparator();
        toolbar.add(new JLabel(" Speed: "));
        final JComboBox<String> speed = new JComboBox<String>(Machine.SPEED_NAMES);
        speed.setSelectedIndex(machine.speed());
        speed.setMaximumSize(new Dimension(140, 28));
        speed.setToolTipText("How fast Run executes. Choose a slow speed to watch the highlight move.");
        speed.setFocusable(false);
        speed.addActionListener(new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                machine.setSpeed(speed.getSelectedIndex());
                Prefs.putInt("speed", speed.getSelectedIndex());
            }
        });
        toolbar.add(speed);
        toolbar.addSeparator();
        toolbar.add(button(new Act("A−", "Smaller font (Ctrl+-)", KeyEvent.VK_MINUS, KeyEvent.CTRL_DOWN_MASK) {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                zoom(-1);
            }
        }));
        toolbar.add(button(new Act("A+", "Bigger font (Ctrl+=)", KeyEvent.VK_EQUALS, KeyEvent.CTRL_DOWN_MASK) {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                zoom(1);
            }
        }));

        statusBar.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
        statusBar.add(statusLabel, BorderLayout.CENTER);
        statusBar.add(positionLabel, BorderLayout.EAST);

        setLayout(new BorderLayout());
        add(toolbar, BorderLayout.NORTH);
        add(main, BorderLayout.CENTER);
        add(statusBar, BorderLayout.SOUTH);
    }

    private JButton button(Action a) {
        JButton b = new JButton(a);
        b.setFocusable(false);
        b.setHideActionText(false);
        return b;
    }

    private JMenuBar buildMenuBar() {
        JMenuBar bar = new JMenuBar();

        JMenu fileMenu = new JMenu("File");
        fileMenu.setMnemonic(KeyEvent.VK_F);
        fileMenu.add(item("New", KeyEvent.VK_N, KeyEvent.CTRL_DOWN_MASK, new Runnable() {
            @Override
            public void run() {
                newFile();
            }
        }));
        fileMenu.add(item("Open…", KeyEvent.VK_O, KeyEvent.CTRL_DOWN_MASK, new Runnable() {
            @Override
            public void run() {
                openFile();
            }
        }));
        fileMenu.add(item("Save", KeyEvent.VK_S, KeyEvent.CTRL_DOWN_MASK, new Runnable() {
            @Override
            public void run() {
                saveFile(false);
            }
        }));
        fileMenu.add(item("Save as…", KeyEvent.VK_S, KeyEvent.CTRL_DOWN_MASK | KeyEvent.SHIFT_DOWN_MASK, new Runnable() {
            @Override
            public void run() {
                saveFile(true);
            }
        }));
        fileMenu.addSeparator();
        fileMenu.add(item("Export execution trace (CSV)…", 0, 0, new Runnable() {
            @Override
            public void run() {
                exportTrace();
            }
        }));
        fileMenu.addSeparator();
        fileMenu.add(item("Exit", KeyEvent.VK_Q, KeyEvent.CTRL_DOWN_MASK, new Runnable() {
            @Override
            public void run() {
                exit();
            }
        }));
        bar.add(fileMenu);

        JMenu examples = new JMenu("Examples");
        examples.setMnemonic(KeyEvent.VK_X);
        for (final Examples.Example ex : Examples.all()) {
            JMenuItem mi = new JMenuItem(ex.title);
            mi.setToolTipText(ex.about);
            mi.addActionListener(new java.awt.event.ActionListener() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    if (confirmDiscard()) {
                        loadExample(ex);
                    }
                }
            });
            examples.add(mi);
        }
        bar.add(examples);

        JMenu runMenu = new JMenu("Run");
        runMenu.setMnemonic(KeyEvent.VK_R);
        runMenu.add(new JMenuItem(runAction));
        runMenu.add(new JMenuItem(stepAction));
        runMenu.add(new JMenuItem(backAction));
        runMenu.add(new JMenuItem(overAction));
        runMenu.add(new JMenuItem(outAction));
        runMenu.add(new JMenuItem(runToAction));
        runMenu.addSeparator();
        runMenu.add(new JMenuItem(breakpointAction));
        runMenu.add(item("Clear all breakpoints", 0, 0, new Runnable() {
            @Override
            public void run() {
                machine.clearBreakpoints();
            }
        }));
        runMenu.addSeparator();
        runMenu.add(new JMenuItem(resetAction));
        bar.add(runMenu);

        JMenu view = new JMenu("View");
        view.setMnemonic(KeyEvent.VK_V);
        view.add(item("Bigger font", KeyEvent.VK_EQUALS, KeyEvent.CTRL_DOWN_MASK, new Runnable() {
            @Override
            public void run() {
                zoom(1);
            }
        }));
        view.add(item("Smaller font", KeyEvent.VK_MINUS, KeyEvent.CTRL_DOWN_MASK, new Runnable() {
            @Override
            public void run() {
                zoom(-1);
            }
        }));
        view.add(item("Default font size", KeyEvent.VK_0, KeyEvent.CTRL_DOWN_MASK, new Runnable() {
            @Override
            public void run() {
                fontSize = DEFAULT_FONT;
                applyAll();
            }
        }));
        view.addSeparator();
        ButtonGroup themes = new ButtonGroup();
        for (final Theme t : Theme.ALL) {
            JRadioButtonMenuItem mi = new JRadioButtonMenuItem("Theme: " + t.name, t == theme);
            mi.addActionListener(new java.awt.event.ActionListener() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    theme = t;
                    Prefs.put("theme", t.name);
                    applyAll();
                }
            });
            themes.add(mi);
            view.add(mi);
        }
        view.addSeparator();
        ButtonGroup modes = new ButtonGroup();
        for (final Fmt.Mode m : Fmt.Mode.values()) {
            JRadioButtonMenuItem mi = new JRadioButtonMenuItem("Numbers: " + m.label, m == machine.mode());
            mi.addActionListener(new java.awt.event.ActionListener() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    machine.setMode(m);
                    Prefs.put("mode", m.name());
                }
            });
            modes.add(mi);
            view.add(mi);
        }
        bar.add(view);

        JMenu settings = new JMenu("Settings");
        settings.setMnemonic(KeyEvent.VK_S);
        final JCheckBoxMenuItem align = new JCheckBoxMenuItem("Require word-aligned ld/st addresses", machine.config.enforceAlignment);
        align.setToolTipText("When on, ld/st with an address that is not a multiple of 4 is a runtime error");
        align.addActionListener(new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                machine.config.enforceAlignment = align.isSelected();
                Prefs.putBool("enforceAlignment", align.isSelected());
                machine.reset();
            }
        });
        settings.add(align);
        settings.addSeparator();
        ButtonGroup limits = new ButtonGroup();
        for (final long n : new long[]{100000L, 1000000L, 10000000L}) {
            JRadioButtonMenuItem mi = new JRadioButtonMenuItem("Stop a run after " + String.format("%,d", n) + " instructions", n == machine.maxSteps());
            mi.addActionListener(new java.awt.event.ActionListener() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    machine.setMaxSteps(n);
                    Prefs.put("maxSteps", Long.toString(n));
                }
            });
            limits.add(mi);
            settings.add(mi);
        }
        bar.add(settings);

        JMenu help = new JMenu("Help");
        help.setMnemonic(KeyEvent.VK_H);
        help.add(item("Instruction reference", KeyEvent.VK_F1, 0, new Runnable() {
            @Override
            public void run() {
                HelpDialogs.reference(MainWindow.this, theme);
            }
        }));
        help.add(item("Keyboard shortcuts", 0, 0, new Runnable() {
            @Override
            public void run() {
                HelpDialogs.shortcuts(MainWindow.this, theme);
            }
        }));
        help.add(item("About", 0, 0, new Runnable() {
            @Override
            public void run() {
                HelpDialogs.about(MainWindow.this, theme);
            }
        }));
        bar.add(help);
        return bar;
    }

    private JMenuItem item(String text, int key, int mods, final Runnable action) {
        JMenuItem mi = new JMenuItem(text);
        if (key != 0) {
            mi.setAccelerator(KeyStroke.getKeyStroke(key, mods));
        }
        mi.addActionListener(new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
        return mi;
    }

    private void wire() {
        editor.setOnTextChanged(new Runnable() {
            @Override
            public void run() {
                if (!loading) {
                    setDirty(true);
                    assembleTimer.restart();
                }
            }
        });
        editor.setOnZoom(new java.util.function.IntConsumer() {
            @Override
            public void accept(int delta) {
                zoom(delta);
            }
        });
        gutter.setOnLineClicked(new java.util.function.IntConsumer() {
            @Override
            public void accept(int line) {
                machine.toggleBreakpoint(line);
            }
        });
        editor.addCaretListener(new CaretListener() {
            @Override
            public void caretUpdate(CaretEvent e) {
                updateStatusBar();
            }
        });
    }

    // ------------------------------------------------------------------ theme / zoom

    private void zoom(int delta) {
        int n = Math.max(MIN_FONT, Math.min(MAX_FONT, fontSize + delta * 2));
        if (n != fontSize) {
            fontSize = n;
            applyAll();
        }
    }

    private void applyAll() {
        Prefs.putInt("fontSize", fontSize);
        editor.applyTheme(theme, fontSize);
        gutter.applyTheme(theme);
        int panelFont = Math.max(11, fontSize - 2);
        for (Themed t : themed) {
            t.applyTheme(theme, panelFont);
        }
        rightTabs.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.max(12, fontSize - 3)));
        console.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.max(12, fontSize - 3)));
        statusBar.setBackground(theme.gutterBg);
        statusLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, Math.max(12, fontSize - 2)));
        positionLabel.setFont(statusLabel.getFont());
        positionLabel.setForeground(theme.muted);
        editorScroll.getViewport().setBackground(theme.bg);
        editorScroll.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, theme.grid));
        getContentPane().setBackground(theme.panelBg);
        stateChanged();
        revalidate();
        repaint();
    }

    // ------------------------------------------------------------------ machine events

    @Override
    public void programChanged() {
        editor.setProgram(machine.program());
    }

    @Override
    public void stateChanged() {
        editor.setExecutionLine(machine.currentLine(), machine.hasRuntimeError());
        if (machine.currentLine() > 0) {
            editor.scrollToLine(machine.currentLine());
        }
        gutter.setBreakpoints(machine.breakpointLines());
        statusLabel.setText(machine.statusText());
        Machine.Kind k = machine.statusKind();
        statusLabel.setForeground(k == Machine.Kind.ERROR ? theme.error : k == Machine.Kind.WARN ? theme.warning
                : k == Machine.Kind.OK ? theme.ok : theme.fg);
        updateActions();
        updateStatusBar();
    }

    private void updateActions() {
        Cpu cpu = machine.cpu();
        boolean ok = !machine.program().hasErrors();
        boolean idle = !machine.isRunning();
        runAction.putValue(Action.NAME, machine.isRunning() ? "Pause" : "Run");
        runAction.setEnabled(machine.isRunning() || cpu.isRunnable());
        stepAction.setEnabled(ok && idle && cpu.isRunnable());
        overAction.setEnabled(ok && idle && cpu.isRunnable());
        outAction.setEnabled(ok && idle && cpu.isRunnable());
        runToAction.setEnabled(ok && idle && cpu.isRunnable());
        backAction.setEnabled(idle && cpu.canStepBack());
        resetAction.setEnabled(true);
    }

    private void updateStatusBar() {
        int line = editor.caretLine();
        int col = editor.getCaretPosition() - editor.lineStart(line) + 1;
        positionLabel.setText("Line " + line + ", col " + col + "   |   instructions: " + machine.cpu().stats.instructions
                + "   |   PC " + Fmt.addr(machine.cpu().pc()));
    }

    // ------------------------------------------------------------------ files

    private void flush() {
        if (assembleTimer.isRunning()) {
            assembleTimer.stop();
            machine.setSource(editor.getText());
        }
    }

    private void setDirty(boolean d) {
        dirty = d;
        String name = file != null ? file.getName() : "untitled";
        setTitle((dirty ? "*" : "") + name + " – SimpleRISC Emulator");
    }

    private void loadSource(String text, File f) {
        loading = true;
        try {
            editor.loadText(text);
        } finally {
            loading = false;
        }
        file = f;
        assembleTimer.stop();
        machine.clearBreakpoints();
        machine.setSource(text);
        setDirty(false);
    }

    /** Replaces the editor contents with a program (no file attached). */
    public void loadProgram(String text) {
        machine.setBanner("");
        loadSource(text, null);
    }

    public void loadExample(String filePrefix) {
        for (Examples.Example ex : Examples.all()) {
            if (ex.file.startsWith(filePrefix)) {
                loadExample(ex);
            }
        }
    }

    private void loadExample(Examples.Example ex) {
        machine.setBanner(ex.title + " – " + ex.about);
        loadSource(ex.source, null);
        setTitle(ex.title + " – SimpleRISC Emulator");
        dirty = false;
        console.showOutput();
    }

    private boolean confirmDiscard() {
        if (!dirty) {
            return true;
        }
        int r = JOptionPane.showConfirmDialog(this, "The program has unsaved changes. Discard them?", "Unsaved changes",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        return r == JOptionPane.YES_OPTION;
    }

    private void newFile() {
        if (confirmDiscard()) {
            machine.setBanner("");
            loadSource(".main:\n    \n", null);
        }
    }

    private JFileChooser chooser() {
        JFileChooser fc = new JFileChooser(Prefs.get("lastDir", System.getProperty("user.home")));
        fc.setFileFilter(new FileNameExtensionFilter("SimpleRISC assembly (*.asm, *.s, *.txt, *.inp)", "asm", "s", "txt", "inp"));
        return fc;
    }

    private void openFile() {
        if (!confirmDiscard()) {
            return;
        }
        JFileChooser fc = chooser();
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File f = fc.getSelectedFile();
        Prefs.put("lastDir", f.getParent() == null ? "" : f.getParent());
        try {
            String text = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).replace("\r\n", "\n");
            machine.setBanner("");
            loadSource(text, f);
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "Cannot read " + f + ":\n" + e.getMessage(), "Open failed", JOptionPane.ERROR_MESSAGE);
        }
    }

    private boolean saveFile(boolean saveAs) {
        File target = file;
        if (target == null || saveAs) {
            JFileChooser fc = chooser();
            if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
                return false;
            }
            target = fc.getSelectedFile();
            if (target.getName().indexOf('.') < 0) {
                target = new File(target.getParentFile(), target.getName() + ".asm");
            }
            if (target.exists() && !target.equals(file)
                    && JOptionPane.showConfirmDialog(this, target.getName() + " already exists. Overwrite?", "Save",
                    JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
                return false;
            }
            Prefs.put("lastDir", target.getParent() == null ? "" : target.getParent());
        }
        try {
            Files.write(target.toPath(), editor.getText().getBytes(StandardCharsets.UTF_8));
            file = target;
            setDirty(false);
            return true;
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "Cannot write " + target + ":\n" + e.getMessage(), "Save failed", JOptionPane.ERROR_MESSAGE);
            return false;
        }
    }

    private void exportTrace() {
        if (machine.trace().isEmpty()) {
            JOptionPane.showMessageDialog(this, "The execution trace is empty. Step or run the program first.");
            return;
        }
        JFileChooser fc = new JFileChooser(Prefs.get("lastDir", System.getProperty("user.home")));
        fc.setSelectedFile(new File("trace.csv"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        StringBuilder sb = new StringBuilder("index,address,line,instruction,effect\n");
        for (Machine.TraceRow r : machine.trace()) {
            if (r.gap) {
                continue;
            }
            sb.append(r.index).append(',').append(Fmt.addr(r.pc)).append(',').append(r.line).append(',')
              .append(csv(r.instruction)).append(',').append(csv(r.effect)).append('\n');
        }
        try {
            Files.write(fc.getSelectedFile().toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "Cannot write the file:\n" + e.getMessage(), "Export failed", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static String csv(String s) {
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    private void exit() {
        if (confirmDiscard()) {
            dispose();
            System.exit(0);
        }
    }

    /** Sets the three dividers to sensible proportions; call once the window has its final size. */
    public void positionDividers() {
        mainSplit.setDividerLocation(0.54);
        topSplit.setDividerLocation(0.50);
        bottomSplit.setDividerLocation(0.50);
    }

    /** Switches the colour scheme (also used by the screenshot tool). */
    public void setTheme(Theme t) {
        theme = t;
        Prefs.put("theme", t.name);
        applyAll();
    }

    /** Test hook: the machine behind this window. */
    public Machine machine() {
        return machine;
    }

    public CodeEditor editor() {
        return editor;
    }

    public JTabbedPane rightTabs() {
        return rightTabs;
    }

    public static void launch() {
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                MainWindow w = new MainWindow();
                w.setExtendedState(JFrame.MAXIMIZED_BOTH);
                w.setVisible(true);
                SwingUtilities.invokeLater(new Runnable() {
                    @Override
                    public void run() {
                        w.positionDividers();
                    }
                });
            }
        });
    }
}
