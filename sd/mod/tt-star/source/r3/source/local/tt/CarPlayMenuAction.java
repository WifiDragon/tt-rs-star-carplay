package local.tt;

import de.audi.atip.hmi.HMIService;
import de.audi.atip.hmi.IRootWindow;
import de.audi.atip.hmi.modelaccess.ChoiceModelApp;
import de.audi.atip.hmi.view.Screen;

/** Open P5180's projection screen in response to one explicit UI gesture.
 * Both models belong to the same HMI instance and calls run on its UI queue.
 */
public final class CarPlayMenuAction {
    static final int ACTIVE_SMARTPHONE_DEVICE_CHOICE = 4239;
    static final int SWITCH_TO_TERMINAL_MODE_CHOICE = 4095;
    private static final int ACTIVE_CARPLAY = 1;
    // Terminal 0 connected this screen when the driver opened Apple CarPlay.
    private static final int PROJECTION_SCREEN_ID = 3200000;

    private final ChoiceModelApp activeDevice;
    private final ChoiceModelApp switchToProjection;
    private boolean dispatching;

    public CarPlayMenuAction(ChoiceModelApp activeDevice, ChoiceModelApp switchToProjection) {
        if (activeDevice == null || activeDevice.getID() != ACTIVE_SMARTPHONE_DEVICE_CHOICE
                || switchToProjection == null || switchToProjection.getID() != SWITCH_TO_TERMINAL_MODE_CHOICE) {
            throw new IllegalArgumentException("Expected P5180 active smartphone and projection menu models");
        }
        this.activeDevice = activeDevice;
        this.switchToProjection = switchToProjection;
    }

    /** Inspect the visible screen on the same HMI queue as the menu action.
     * The AltScreen Map page may show phone content under a separate screen ID.
     */
    public boolean requestFromCurrentScreen(HMIService hmi) {
        if (hmi == null) {
            return false;
        }
        IRootWindow root = hmi.getRootWindow(0);
        Screen screen = root == null ? null : root.getCurrentScreen();
        if (screen == null) {
            return false;
        }
        int id = screen.getID();
        return id > 0 && id != PROJECTION_SCREEN_ID && request();
    }

    /** True if the menu write returned normally. A false result is not a
     * signal to retry: an interrupted write may already have notified the UI.
     */
    public boolean request() {
        if (dispatching) {
            return false;
        }
        dispatching = true;
        try {
            if (activeDevice.getValue() != ACTIVE_CARPLAY) {
                return false;
            }
            int value = switchToProjection.getValue();
            if ((value != 0 && value != 1) || activeDevice.getValue() != ACTIVE_CARPLAY) {
                return false;
            }
            // Like the connection manager's "switch to CarPlay" button, this
            // changes the model to issue a notification. Neither value is a
            // statement about which screen is currently shown.
            switchToProjection.setValue(1 - value);
            return true;
        } catch (RuntimeException modelUnavailable) {
            return false;
        } finally {
            dispatching = false;
        }
    }
}
