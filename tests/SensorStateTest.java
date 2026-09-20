import com.ayaz.callguard.SensorState;

public class SensorStateTest {
    private static int count;
    private static void expect(String text, SensorState.Mode mode, boolean privacy) {
        SensorState state = SensorState.parse(text);
        if (state.mode != mode || state.privacyEnabled != privacy) throw new AssertionError("Incorrect parse: " + text + " -> " + state.mode);
        count++;
    }
    public static void main(String[] args) {
        expect("Sensor list...\nMode : NORMAL\nSensor Privacy: disabled\n", SensorState.Mode.NORMAL, false);
        expect("Mode : RESTRICTED : " + SensorState.MARKER + "\nSensor Privacy: disabled\n", SensorState.Mode.OUR_PAUSE, false);
        expect("Mode : RESTRICTED : another.tool\n", SensorState.Mode.OTHER_MODE, false);
        expect("Mode : RESTRICTED : " + SensorState.MARKER + ".extra\n", SensorState.Mode.OTHER_MODE, false);
        expect("Mode : DATA_INJECTION : " + SensorState.MARKER + "\n", SensorState.Mode.OTHER_MODE, false);
        expect("Permission Denial: can't dump SensorService\n", SensorState.Mode.DENIED, false);
        expect("Permission denied\nMode : NORMAL\n", SensorState.Mode.DENIED, false);
        expect("OEM output with unknown operating state", SensorState.Mode.UNKNOWN, false);
        expect("log: Mode : NORMAL\n", SensorState.Mode.UNKNOWN, false);
        expect("Mode : NORMAL\nSensor Privacy: enabled\n", SensorState.Mode.NORMAL, true);
        expect("Mode : NORMAL\nMode : RESTRICTED : " + SensorState.MARKER, SensorState.Mode.UNKNOWN, false);
        expect("\r\nMode : RESTRICTED : " + SensorState.MARKER + "\r\n", SensorState.Mode.OUR_PAUSE, false);
        expect(null, SensorState.Mode.UNKNOWN, false);
        expect("", SensorState.Mode.UNKNOWN, false);
        System.out.println(count + " sensor-state and ownership checks passed.");
    }
}
