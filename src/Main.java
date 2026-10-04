import java.awt.GraphicsEnvironment;
import javax.swing.UIManager;
import simplerisc.core.Cli;
import simplerisc.ui.MainWindow;

/**
 * Entry point. Without arguments the graphical emulator starts; with {@code --cli} the remaining
 * arguments go to the command-line runner (see {@link Cli}).
 */
public class Main {

    public static void main(String[] args) {
        if (args.length > 0 && args[0].equals("--cli")) {
            String[] rest = new String[args.length - 1];
            System.arraycopy(args, 1, rest, 0, rest.length);
            Cli.main(rest);
            return;
        }
        if (GraphicsEnvironment.isHeadless()) {
            System.err.println("No display available. Use the command-line runner instead:\n"
                    + "  java -jar emuSimpleRisc.jar --cli [--trace] [--regs] program.asm");
            System.exit(4);
        }
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            // keep the default look and feel
        }
        MainWindow.launch();
    }
}
