package simplerisc.ui;

/** A view that can restyle itself for a theme and font size. */
public interface Themed {
    void applyTheme(Theme theme, int fontSize);
}
