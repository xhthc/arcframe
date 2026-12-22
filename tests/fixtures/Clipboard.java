package zombie.core;

public final class Clipboard {
    public static String written;
    public static boolean fail;

    public static void setClipboard(String text) {
        if (fail) throw new IllegalStateException("clipboard unavailable");
        written = text;
    }
}
