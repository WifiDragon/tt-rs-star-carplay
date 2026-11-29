package local.tt;

import de.audi.atip.base.IFrameworkAccess;
import de.audi.atip.hmi.HMIService;
import de.audi.atip.hmi.IHMIServiceApp;
import de.audi.atip.hmi.IRootWindow;
import de.audi.atip.hmi.event.EventDispatcherAdmin;
import de.audi.atip.hmi.modelaccess.ChoiceModelApp;
import de.audi.atip.hmi.view.Screen;
import de.audi.atip.interapp.terminalmode.DefaultTerminalModeUpdateListener;
import de.audi.atip.interapp.terminalmode.ITerminalModeUpdateListener;
import de.audi.atip.interapp.terminalmode.TerminalModeDevice;
import de.audi.atip.power.IPowerManager;
import de.audi.atip.power.PowerEventListener;
import org.osgi.framework.ServiceRegistration;

/** Only observes the phone service. The screen request uses the same choice as r3. */
final class DayNightShortcut extends DefaultTerminalModeUpdateListener implements PowerEventListener {
    final IFrameworkAccess host;
    private final HMIService hmi;
    private final EventDispatcherAdmin dispatcher;
    private final ChoiceModelApp assignment;
    private final ChoiceModelApp activePhone;
    private final ChoiceModelApp showCarPlay;
    private final DayNightKeyFilter filter;
    private ServiceRegistration registration;
    private ServiceRegistration powerRegistration;
    private boolean registeredFilter;
    private volatile boolean live;

    // Guarded by this instance. A fresh attachment gets a new identity even if
    // the same iPhone reconnects. Duplicate snapshots keep the current identity.
    private Object deviceToken;
    private volatile Object attachment;
    private volatile Object powerCycle = new Object();
    private boolean sleeping;
    private long pendingSince = -1;
    private boolean videoFocused;
    private static final long RETRY_MS = 1500L;

    DayNightShortcut(IFrameworkAccess host) {
        this.host = host;
        hmi = host.getHMIService();
        dispatcher = hmi.getEventDispatcherAdmin();
        IHMIServiceApp models = host.getHmiServiceApp();
        assignment = choice(models, 395);
        activePhone = choice(models, 4239);
        showCarPlay = choice(models, 4095);
        filter = new DayNightKeyFilter(this);
    }

    private static ChoiceModelApp choice(IHMIServiceApp models, int id) {
        ChoiceModelApp model = models.getChoiceModel(id);
        if (model == null || model.getID() != id) throw new IllegalStateException("Missing P5180 choice");
        return model;
    }

    void start() {
        registration = host.getBundleCxt().registerService(ITerminalModeUpdateListener.class.getName(), this, null);
        if (registration == null) throw new IllegalStateException("Phone observer unavailable");
        powerRegistration = host.getBundleCxt().registerService(PowerEventListener.class.getName(), this, null);
        if (powerRegistration == null) throw new IllegalStateException("Standby observer unavailable");
        registeredFilter = true;
        dispatcher.addEventFilter(filter);
        live = true;
    }

    void close() {
        live = false;
        try {
            if (registeredFilter) {
                try { filter.releaseOnStop(); }
                finally { dispatcher.removeEventFilter(filter); }
            }
        } catch (RuntimeException ignored) {
            // An already stopped host may have destroyed its queue.
        } finally {
            registeredFilter = false;
            if (powerRegistration != null) {
                try { powerRegistration.unregister(); } catch (IllegalStateException alreadyRemoved) {}
                powerRegistration = null;
            }
            if (registration != null) {
                try { registration.unregister(); } catch (IllegalStateException alreadyRemoved) {}
                registration = null;
            }
        }
    }

    public synchronized void updateActiveDeviceState(TerminalModeDevice device) {
        Object next = null;
        if (device != null && device.getConnectionMethod() == TerminalModeDevice.CONN_METHOD_CARPLAY
                && device.isAttached() && device.isActive()) next = device.getToken();
        if (next == null ? deviceToken == null : next.equals(deviceToken)) return;
        deviceToken = next;
        attachment = next == null || sleeping ? null : new Object();
        pendingSince = -1;
        videoFocused = false;
    }

    public synchronized void updateTMVideoFocus(boolean focused) {
        if (videoFocused && !focused) pendingSince = -1;
        videoFocused = focused;
    }

    Object session() { return live ? attachment : null; }
    Object powerCycle() { return powerCycle; }
    boolean dayNightSelected() { return assignment.getValue() == 4; }

    public synchronized void notifyPowerListenerOnEnterState(int state, int terminal) {
        if (terminal != 0) return;
        boolean sleep = state == IPowerManager.HMI_STANDBY || state == IPowerManager.HMI_STANDBY_RESTRICTED
                || state == IPowerManager.HMI_ON_NO_DISPLAY;
        if (sleep == sleeping) return;
        sleeping = sleep;
        powerCycle = new Object();
        attachment = sleep || deviceToken == null ? null : new Object();
        pendingSince = -1;
        videoFocused = false;
    }
    public void notifyPowerListenerOnExitState(int state, int terminal) {}
    public void notifyPowerTriggerAction(int action, int terminal) {}
    public void updateClampState(boolean a, boolean b, boolean c, boolean d) {}

    /** Called on the HMI thread, never from inside the input queue's filter lock. */
    boolean eligible(Object seen) {
        return seen != null && session() == seen && dayNightSelected()
                && activePhone.getValue() == 1 && session() == seen;
    }

    private int screenId() {
        IRootWindow root = hmi.getRootWindow(0);
        Screen screen = root == null ? null : root.getCurrentScreen();
        return screen == null ? -1 : screen.getID();
    }

    private synchronized boolean stayOnScreen(Object seen, int id) {
        if (session() != seen) return false;
        if (id == 3200000) pendingSince = -1;
        return true;
    }

    /** Check again immediately before writing. No model calls inside our monitor. */
    boolean handle(Object seen, boolean duplicate) {
        if (!eligible(seen)) return false;
        if (duplicate) return true;
        try {
            return showIfBackground(seen);
        } catch (RuntimeException screenUnavailable) {
            // An unreadable menu says nothing about whether Audi should toggle
            // its map. Fall back only if the assignment or attachment changed.
            return eligible(seen);
        }
    }

    private boolean showIfBackground(Object seen) {
        int id = screenId();
        if (id <= 0 || id == 3200000) return stayOnScreen(seen, id);
        if (session() != seen) return false;
        int previous = showCarPlay.getValue();
        if (!eligible(seen)) return false;
        if (previous != 0 && previous != 1) return true;
        long now = host.getMonotonicTime();
        id = screenId();
        if (id <= 0 || id == 3200000) return stayOnScreen(seen, id);
        synchronized (this) {
            if (session() != seen) return false;
            if (pendingSince >= 0 && now >= pendingSince && now - pendingSince < RETRY_MS) {
                pendingSince = now; // A continuous burst must not toggle a slow-opening screen twice.
                return true;
            }
            pendingSince = now;
        }
        try {
            showCarPlay.setValue(1 - previous);
        } catch (RuntimeException uncertainDelivery) {
            // The write might already have notified the menu. Never also toggle the map.
            System.err.println("TT star: CarPlay screen request unconfirmed.");
        }
        return true;
    }
}
