package local.tt;

import de.audi.kbd.KeyMap;
import org.dsi.ifc.keypanel.Constants;
import org.dsi.ifc.keypanel.DSIKeyPanelListener;

/** Observes physical key notifications. The HMI owner checks the current
 * projection on its own queue before opening CarPlay. This listener holds
 * no key-panel service and cannot write to the panel or synthesize a key.
 */
public final class CarPlayKeyPanelListener implements DSIKeyPanelListener {
    public interface Output {
        /** Monotonic time of receipt, in milliseconds. */
        long now();
        void onStarTarget(int logicalKey);
    }

    private static final int VALID = 1;
    // The three short star presses captured in this TT lasted 194 to 239 ms.
    private static final long MAX_TAP_MS = 300;
    private static final long IDLE = -1;
    private static final long WAIT_FOR_RELEASE = -2;

    private final Output output;
    private long starDown = IDLE;
    private long lastTick = IDLE;

    public CarPlayKeyPanelListener(Output output) {
        if (output == null) {
            throw new IllegalArgumentException("A CarPlay display callback is required");
        }
        this.output = output;
    }

    /** Call when detaching the listener, entering standby, or losing the stream. */
    public synchronized void reset() {
        starDown = IDLE;
        lastTick = IDLE;
    }

    private synchronized boolean completedTap(int panel, int key, int state, int validity) {
        if (panel != Constants.KBD_MFW) {
            return false;
        }
        long now = output.now();
        if (validity != VALID || now < 0 || now < lastTick) {
            reset();
            return false;
        }
        lastTick = now;
        if (key != Constants.KEY_MFW_JOKER1) {
            if (starDown >= 0 && state != Constants.KST_RELEASED) {
                starDown = WAIT_FOR_RELEASE;
            }
            return false;
        }
        if (state == Constants.KST_PRESSED) {
            starDown = starDown == IDLE ? now : WAIT_FOR_RELEASE;
            return false;
        }
        if (state != Constants.KST_RELEASED) {
            starDown = WAIT_FOR_RELEASE;
            return false;
        }
        long start = starDown;
        starDown = IDLE;
        return start >= 0 && now > start && now - start <= MAX_TAP_MS;
    }

    public void updateKey2(int panel, int key, int state, int panelTime, int validity) {
        if (completedTap(panel, key, state, validity)) {
            // Resolve the phone target in the TT's own key map. It is passed
            // only to this application's action handler, never to the key panel.
            output.onStarTarget(KeyMap.getHmiKeyCode(Constants.KEY_TEL));
        }
    }

    public void asyncException(int code, String message, int request) {
        reset();
    }

    // DSI requires a complete listener interface even when only ATTR_KEY2 is subscribed.
    public void updateEncoder2(int panel, int encoder, int ticks, int time, int validity) {}
    public void updateDisplayTurnMechStatus(int status, int validity) {}
    public void updateRecognizerLanguage2(int panel, String language, int count, int validity) {}
    public void updateRecognizerMode(int panel, int mode, int validity) {}
    public void updateCharacterEvent2(int panel, String[] characters, int[] scores, int validity) {}
    public void updateGesture2(int panel, int type, int state, boolean active, int x, int y,
                               int dx, int dy, int time, int validity) {}
    public void genericSettingResponse(int panel, int setting, int value) {}
    public void updateProximity(int panel, int state, int validity) {}
    public void updateAdvancedProximity(int panel, int area, int position, int x, int y,
                                        int z, int dx, int dy, int elapsed, int validity) {}
    public void lastKey(int panel, int key, int state) {}
    public void updateKeyboardType(int type, int validity) {}
    public void updateTouchSensitiveArea(int panel, int x, int y, int width, int height, int validity) {}
    public void getVersionInfo(int panel, int kind, String version) {}
    public void updateInputPanelReady(int panel, int status, int validity) {}
    public void getProperty(int panel, int namespace, int property, int result, byte[] data) {}
}
