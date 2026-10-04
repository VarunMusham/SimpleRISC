package simplerisc.ui;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** The bundled example programs (resources under /simplerisc/examples). */
public final class Examples {
    private Examples() {
    }

    public static final class Example {
        public final String file, title, about, source;

        Example(String file, String title, String about, String source) {
            this.file = file;
            this.title = title;
            this.about = about;
            this.source = source;
        }
    }

    private static String readResource(String name) throws IOException {
        InputStream in = Examples.class.getResourceAsStream("/simplerisc/examples/" + name);
        if (in == null) {
            throw new IOException("missing resource " + name);
        }
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) {
                sb.append(line).append('\n');
            }
            return sb.toString();
        } finally {
            in.close();
        }
    }

    /** Removes the Title/About/expect header (metadata for the menu and the test-suite) from the text shown to students. */
    static String stripHeader(String src) {
        String[] lines = src.split("\n", -1);
        int i = 0;
        while (i < lines.length && lines[i].startsWith("//")
                && (lines[i].startsWith("// Title:") || lines[i].startsWith("// About:") || lines[i].startsWith("// expect")
                || lines[i].startsWith("//        "))) {
            i++;
        }
        while (i < lines.length && lines[i].trim().isEmpty()) {
            i++;
        }
        StringBuilder sb = new StringBuilder();
        for (; i < lines.length; i++) {
            sb.append(lines[i]);
            if (i < lines.length - 1) {
                sb.append('\n');
            }
        }
        return sb.toString();
    }

    public static List<Example> all() {
        List<Example> list = new ArrayList<Example>();
        try {
            for (String name : readResource("index.txt").split("\n")) {
                name = name.trim();
                if (name.isEmpty()) {
                    continue;
                }
                String src = readResource(name);
                String title = name;
                StringBuilder about = new StringBuilder();
                for (String line : src.split("\n")) {
                    if (line.startsWith("// Title:")) {
                        title = line.substring(9).trim();
                    } else if (line.startsWith("// About:")) {
                        about.append(line.substring(9).trim());
                    } else if (line.startsWith("//        ") && about.length() > 0) {
                        about.append(' ').append(line.substring(2).trim());
                    }
                }
                list.add(new Example(name, title, about.toString(), stripHeader(src)));
            }
        } catch (IOException e) {
            // no examples available (e.g. resources not on the class path): the menu stays empty
        }
        return list;
    }
}
