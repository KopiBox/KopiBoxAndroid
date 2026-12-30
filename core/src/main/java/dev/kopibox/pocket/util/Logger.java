package dev.kopibox.pocket.util;

import com.badlogic.gdx.Gdx;

public final class Logger {
    private Logger() {}
    public static void info(String msg, Object... args) { Gdx.app.log("KopiBox", format(msg, args)); }
    public static void warn(String msg, Object... args) { Gdx.app.log("KopiBox", "WARN: " + format(msg, args)); }
    public static void warn(String msg, Throwable t) { Gdx.app.error("KopiBox", "WARN: " + msg, t); }
    public static void error(String msg, Object... args) { Gdx.app.error("KopiBox", format(msg, args)); }
    public static void error(String msg, Throwable t) { Gdx.app.error("KopiBox", msg, t); }
    public static void debug(String msg, Object... args) { Gdx.app.debug("KopiBox", format(msg, args)); }
    private static String format(String msg, Object... args) {
        if (args == null || args.length == 0) return msg;
        StringBuilder sb = new StringBuilder();
        int arg = 0;
        for (int i = 0; i < msg.length(); i++) {
            if (i + 1 < msg.length() && msg.charAt(i) == '{' && msg.charAt(i+1) == '}' && arg < args.length) {
                sb.append(String.valueOf(args[arg++]));
                i++;
            } else {
                sb.append(msg.charAt(i));
            }
        }
        while (arg < args.length) { sb.append(" ").append(String.valueOf(args[arg++])); }
        return sb.toString();
    }
}