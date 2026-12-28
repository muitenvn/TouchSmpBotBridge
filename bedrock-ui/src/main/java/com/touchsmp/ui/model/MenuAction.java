package com.touchsmp.ui.model;

import java.util.Locale;

public record MenuAction(Type type, String value) {
    public enum Type {
        PLAYER_COMMAND,
        CONSOLE_COMMAND,
        OPEN_MENU,
        CLOSE,
        MESSAGE
    }

    public static MenuAction parse(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.isEmpty()) return null;

        if (s.equalsIgnoreCase("close")) {
            return new MenuAction(Type.CLOSE, "");
        }

        int colon = s.indexOf(':');
        if (colon <= 0) {
            // Bare command shorthand
            return new MenuAction(Type.PLAYER_COMMAND, s.startsWith("/") ? s.substring(1) : s);
        }

        String prefix = s.substring(0, colon).trim().toLowerCase(Locale.ROOT);
        String val = s.substring(colon + 1).trim();

        return switch (prefix) {
            case "player-command", "player", "cmd", "command" ->
                    new MenuAction(Type.PLAYER_COMMAND, val.startsWith("/") ? val.substring(1) : val);
            case "console-command", "console", "server" ->
                    new MenuAction(Type.CONSOLE_COMMAND, val.startsWith("/") ? val.substring(1) : val);
            case "open-menu", "open", "menu" ->
                    new MenuAction(Type.OPEN_MENU, val);
            case "message", "msg" ->
                    new MenuAction(Type.MESSAGE, val);
            case "close" ->
                    new MenuAction(Type.CLOSE, "");
            default ->
                    new MenuAction(Type.PLAYER_COMMAND, val.startsWith("/") ? val.substring(1) : val);
        };
    }
}
