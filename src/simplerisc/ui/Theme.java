package simplerisc.ui;

import java.awt.Color;

/** Colour schemes for the content areas (editor, tables, panels). */
public final class Theme {
    public final String name;
    public final Color bg, fg, panelBg, altRow, grid, gutterBg, gutterFg, selection, selectionFg;
    public final Color keyword, register, number, label, comment;
    public final Color execLine, changed, error, warning, breakpoint, accent, muted, ok, output, memHighlight;

    private Theme(String name, int bg, int fg, int panelBg, int altRow, int grid, int gutterBg, int gutterFg,
                  int selection, int selectionFg, int keyword, int register, int number, int label, int comment,
                  int execLine, int changed, int error, int warning, int breakpoint, int accent, int muted,
                  int ok, int output, int memHighlight) {
        this.name = name;
        this.bg = new Color(bg);
        this.fg = new Color(fg);
        this.panelBg = new Color(panelBg);
        this.altRow = new Color(altRow);
        this.grid = new Color(grid);
        this.gutterBg = new Color(gutterBg);
        this.gutterFg = new Color(gutterFg);
        this.selection = new Color(selection);
        this.selectionFg = new Color(selectionFg);
        this.keyword = new Color(keyword);
        this.register = new Color(register);
        this.number = new Color(number);
        this.label = new Color(label);
        this.comment = new Color(comment);
        this.execLine = new Color(execLine);
        this.changed = new Color(changed);
        this.error = new Color(error);
        this.warning = new Color(warning);
        this.breakpoint = new Color(breakpoint);
        this.accent = new Color(accent);
        this.muted = new Color(muted);
        this.ok = new Color(ok);
        this.output = new Color(output);
        this.memHighlight = new Color(memHighlight);
    }

    public static final Theme LIGHT = new Theme("Light",
            0xFFFFFF, 0x1E1E1E, 0xF7F7F9, 0xF2F5FA, 0xD8DCE3, 0xEEF0F4, 0x8A8F98,
            0xBBD6FB, 0x000000, 0x7B1FA2, 0x00796B, 0xB45309, 0x1565C0, 0x6B7F5E,
            0xFFF1A8, 0xFFE0B2, 0xD32F2F, 0xE08A00, 0xD32F2F, 0x1976D2, 0x6B7280,
            0x2E7D32, 0x0D47A1, 0xCFE8FF);

    public static final Theme DARK = new Theme("Dark",
            0x1E1E1E, 0xD4D4D4, 0x252526, 0x2A2A2C, 0x3C3C3C, 0x252526, 0x858585,
            0x264F78, 0xFFFFFF, 0xC586C0, 0x4EC9B0, 0xCE9178, 0x569CD6, 0x6A9955,
            0x4B4B1F, 0x5C4B1E, 0xF14C4C, 0xE5A00D, 0xF14C4C, 0x3794FF, 0x9DA3AD,
            0x6CC070, 0x75BEFF, 0x1F3A5C);

    public static final Theme PROJECTOR = new Theme("High contrast (projector)",
            0x000000, 0xFFFFFF, 0x0A0A0A, 0x141414, 0x606060, 0x111111, 0xBBBBBB,
            0x1A4FFF, 0xFFFFFF, 0xFFE600, 0x00FFFF, 0xFFA040, 0x80C0FF, 0x7CFC00,
            0x0030C0, 0x805000, 0xFF5050, 0xFFB000, 0xFF3030, 0x40A0FF, 0xC0C0C0,
            0x50FF50, 0x80C8FF, 0x003C8C);

    public static final Theme[] ALL = {LIGHT, DARK, PROJECTOR};

    public static Theme byName(String name) {
        for (Theme t : ALL) {
            if (t.name.equals(name)) {
                return t;
            }
        }
        return LIGHT;
    }

    @Override
    public String toString() {
        return name;
    }
}
