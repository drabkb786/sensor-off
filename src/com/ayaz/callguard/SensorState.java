package com.ayaz.callguard;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses only SensorService's operating-mode line, never arbitrary log text. */
public final class SensorState {
    public static final String MARKER = "__ayaz_callguard_pause_v1__";
    public enum Mode { NORMAL, OUR_PAUSE, OTHER_MODE, UNKNOWN, DENIED }
    private static final Pattern MODE = Pattern.compile("^\\s*Mode\\s*:\\s*(NORMAL|RESTRICTED|DATA_INJECTION)(?:\\s*:\\s*([^\\r\\n]*))?\\s*$", Pattern.MULTILINE);
    private static final Pattern PRIVACY = Pattern.compile("^\\s*Sensor Privacy\\s*:\\s*enabled\\s*$", Pattern.MULTILINE | Pattern.CASE_INSENSITIVE);
    public final Mode mode;
    public final boolean privacyEnabled;

    private SensorState(Mode mode, boolean privacyEnabled) {
        this.mode = mode;
        this.privacyEnabled = privacyEnabled;
    }

    public static SensorState parse(String text) {
        if (text == null) return new SensorState(Mode.UNKNOWN, false);
        if (text.contains("Permission Denial") || text.contains("Permission denied")) {
            return new SensorState(Mode.DENIED, false);
        }
        Matcher m = MODE.matcher(text);
        Mode mode = Mode.UNKNOWN;
        if (m.find()) {
            if ("NORMAL".equals(m.group(1))) mode = Mode.NORMAL;
            else if ("RESTRICTED".equals(m.group(1)) && MARKER.equals(m.group(2) == null ? "" : m.group(2).trim())) mode = Mode.OUR_PAUSE;
            else mode = Mode.OTHER_MODE;
            // Conflicting/repeated operating mode lines are not trustworthy.
            if (m.find()) mode = Mode.UNKNOWN;
        }
        return new SensorState(mode, PRIVACY.matcher(text).find());
    }
}
