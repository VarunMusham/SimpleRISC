package simplerisc.ui;

import java.util.prefs.Preferences;

/** User preferences; every call is guarded because preferences can be unavailable on locked-down lab machines. */
public final class Prefs {
    private static final Preferences P = Preferences.userNodeForPackage(Prefs.class);

    private Prefs() {
    }

    public static String get(String key, String def) {
        try {
            return P.get(key, def);
        } catch (RuntimeException e) {
            return def;
        }
    }

    public static int getInt(String key, int def) {
        try {
            return P.getInt(key, def);
        } catch (RuntimeException e) {
            return def;
        }
    }

    public static boolean getBool(String key, boolean def) {
        try {
            return P.getBoolean(key, def);
        } catch (RuntimeException e) {
            return def;
        }
    }

    public static void put(String key, String value) {
        try {
            P.put(key, value);
        } catch (RuntimeException e) {
            // ignore
        }
    }

    public static void putInt(String key, int value) {
        put(key, Integer.toString(value));
    }

    public static void putBool(String key, boolean value) {
        put(key, Boolean.toString(value));
    }
}
