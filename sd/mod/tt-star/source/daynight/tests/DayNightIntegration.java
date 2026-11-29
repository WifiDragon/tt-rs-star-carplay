package de.audi.tghu.fwhmi;

import de.audi.atip.base.IFrameworkAccess;
import de.audi.atip.hmi.event.ATIPEvent;
import de.audi.atip.hmi.event.ATIPEventListener;
import de.audi.atip.hmi.event.KeyEvent;
import de.audi.atip.hmi.modelaccess.ChoiceModelApp;
import de.audi.atip.interapp.terminalmode.ITerminalModeUpdateListener;
import de.audi.atip.interapp.terminalmode.TerminalModeDevice;
import de.audi.atip.keyhandling.IVirtualGUIManager;
import de.audi.atip.log.NullLogChannel;
import de.audi.atip.power.IPowerManager;
import de.audi.atip.power.PowerEventListener;
import de.audi.kbd.KeyMap;
import de.audi.tghu.navi.app.NavigationProbe;
import de.esolutions.fw.util.commons.job.BaseJobFilter;
import de.audi.kbd.hmi.KeyInputListener;
import de.esolutions.fw.util.commons.job.IJobFilter;
import de.esolutions.fw.util.commons.job.Job;
import java.io.BufferedReader;
import java.io.FileReader;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import local.tt.AltScreenButtons;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceRegistration;

/** Off-car test of the installed application's entry point and the P5180 HMI
 * queue. Phone notifications, front screen, models and the downstream
 * navigation engine are simulated. The original navigation handler is exercised.
 * Clock and queue are driven explicitly.
 */
public final class DayNightIntegration {
    static final int DAY_NIGHT = 4;
    static final int TERMINAL = KeyMap.kbdID2termID(4);
    static final int STAR = KeyEvent.KEY_JOKER1;
    static final int HOLD = KeyEvent.KEY_JOKER1_LONGPRESS;
    static final int HOME = 34, CARPLAY = 3200000;
    static final int DOWN = KeyEvent.KEY_PRESSED, UP = KeyEvent.KEY_RELEASED;
    static int groups;

    static void expect(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    static Object proxy(Class type, InvocationHandler handler) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class[] {type}, handler);
    }

    static final class Host implements InvocationHandler, ATIPEventListener {
        final IFrameworkAccess framework = (IFrameworkAccess) proxy(IFrameworkAccess.class, this);
        final HMIEventQueue queue = new HMIEventQueue(framework, NullLogChannel.getInstance(), true);
        final KeyInputListener physicalReceiver = new KeyInputListener(TERMINAL, framework,
                (IVirtualGUIManager) proxy(IVirtualGUIManager.class, this));
        long time = 10000;
        int screen = HOME;
        int assignment = DAY_NIGHT;
        int active;
        int menuToggle;
        int requests, otherKeys, longKeys, otherAssignment, syntheticEdges;
        int starDowns, starUps;
        int installs, removals;
        IJobFilter installedFilter;
        boolean showImmediately = true;
        boolean dispatchThread;
        boolean screenReadFails, menuReadFails;
        Runnable onMenuRead;
        boolean failAfterWrite;
        final Object samePhoneToken = "remembered-iPhone";
        TerminalModeDevice currentPhone;
        ITerminalModeUpdateListener phoneListener;
        PowerEventListener powerListener;
        int frontPower = IPowerManager.HMI_ON;
        final BundleContext context = (BundleContext) proxy(BundleContext.class, this);

        public Object invoke(Object object, Method method, Object[] args) {
            String name = method.getName();
            if (name.equals("getBundleCxt")) return context;
            if (name.equals("registerService")) {
                final Object subscriber = args[1];
                final boolean phone = ITerminalModeUpdateListener.class.getName().equals(args[0]);
                if (phone) {
                    expect(phoneListener == null, "duplicate connection watcher");
                    phoneListener = (ITerminalModeUpdateListener) subscriber;
                    phoneListener.updateActiveDeviceState(currentPhone);
                } else {
                    expect(PowerEventListener.class.getName().equals(args[0]), "unknown subscription " + args[0]);
                    expect(powerListener == null, "duplicate power watcher");
                    powerListener = (PowerEventListener) subscriber;
                    powerListener.notifyPowerListenerOnEnterState(frontPower, 0);
                }
                return proxy(ServiceRegistration.class, new InvocationHandler() {
                    public Object invoke(Object token, Method operation, Object[] unused) {
                        expect(operation.getName().equals("unregister"), "unsupported registration operation");
                        if (phone) {
                            expect(phoneListener == subscriber, "removed somebody else's phone watcher");
                            phoneListener = null;
                        } else {
                            expect(powerListener == subscriber, "removed somebody else's power watcher");
                            powerListener = null;
                        }
                        return null;
                    }
                });
            }
            if (name.equals("getHMIService") || name.equals("getHmiServiceApp")
                    || name.equals("getEventDispatcherAdmin") || name.equals("getEventDispatcher")
                    || name.equals("getHMITerminalRegistry") || name.equals("getKeyEventDistributor")
                    || name.equals("getMonotonicTimeSource") || name.equals("getCurrentScreen")) {
                return proxy(method.getReturnType(), this);
            }
            if (name.equals("setHardkeyListeners")) return null;
            if (name.equals("getLogChannel")) return NullLogChannel.getInstance();
            if (name.equals("keyPressed") || name.equals("keyReleased")) {
                originalKey((KeyEvent) args[0]);
                return null;
            }
            if (name.equals("getRootWindow")) {
                expect(((Integer) args[0]).intValue() == 0, "wrong terminal");
                if (screenReadFails) throw new IllegalStateException("transient display query failure");
                return proxy(method.getReturnType(), this);
            }
            if (name.equals("getID")) return Integer.valueOf(screen);
            if (name.equals("getCurrentTime") || name.equals("getMonotonicTime")) return Long.valueOf(time);
            if (name.equals("isDispatchThread")) return Boolean.valueOf(dispatchThread);
            if (name.equals("isFrontMU")) return Boolean.TRUE;
            if (name.equals("getChoiceModel")) {
                final int id = ((Integer) args[args.length - 1]).intValue();
                return choice(id);
            }
            if (name.equals("addEventFilter")) {
                IJobFilter filter = (IJobFilter) args[0];
                expect(installedFilter == null, "duplicate input filter");
                queue.addFilter(filter);
                installedFilter = filter;
                installs++;
                return null;
            }
            if (name.equals("removeEventFilter")) {
                expect(installedFilter != null && installedFilter == args[0], "removed foreign filter");
                expect(queue.removeFilter(installedFilter), "filter was not installed in stock queue");
                installedFilter = null;
                removals++;
                return null;
            }
            if (name.equals("postEvent")) {
                Job posted = args.length == 2
                        ? new Job(args[0], time + ((Number) args[1]).longValue())
                        : new Job(args[0]);
                queue.enqueue(posted);
                return posted;
            }
            if (name.equals("toString")) return "P5180 test host";
            if (name.equals("hashCode")) return Integer.valueOf(System.identityHashCode(object));
            if (name.equals("equals")) return Boolean.valueOf(object == args[0]);
            throw new AssertionError("unsupported platform call " + method);
        }

        final NavigationProbe navigation = new NavigationProbe(choice(395));

        ChoiceModelApp choice(final int id) {
            return (ChoiceModelApp) proxy(ChoiceModelApp.class, new InvocationHandler() {
                public Object invoke(Object receiver, Method m, Object[] a) {
                    String op = m.getName();
                    if (op.equals("getID")) return Integer.valueOf(id);
                    if (op.equals("getValue")) {
                        if (id == 395) return Integer.valueOf(assignment);
                        if (id == 4239) return Integer.valueOf(active);
                        if (id == 4095) {
                            if (menuReadFails) throw new IllegalStateException("transient menu query failure");
                            Runnable callback = onMenuRead;
                            onMenuRead = null;
                            if (callback != null) callback.run();
                            return Integer.valueOf(menuToggle);
                        }
                    }
                    if (op.equals("setValue") && id == 4095) {
                        int next = ((Integer) a[0]).intValue();
                        expect(active == 1, "attempt to open disconnected CarPlay");
                        expect(screen != CARPLAY, "request to open an already visible CarPlay");
                        expect(next == 1 - menuToggle, "invalid original menu action");
                        menuToggle = next;
                        requests++;
                        if (showImmediately) show(CARPLAY);
                        if (failAfterWrite) throw new IllegalStateException("lost menu acknowledgement");
                        return null;
                    }
                    throw new AssertionError("unexpected model call " + id + ": " + m);
                }
            });
        }

        public void processEvent(ATIPEvent event) {
            syntheticEdges++;
        }

        void originalKey(KeyEvent key) {
            if (key.getKeyCode() == HOLD && key.getID() == DOWN) longKeys++;
            if (key.getTerminalID() != TERMINAL || key.getKeyCode() != STAR) {
                if (key.getID() == UP) otherKeys++;
                return;
            }
            if (key.getID() == DOWN) {
                starDowns++;
                navigation.down();
            }
            if (key.getID() == UP) {
                starUps++;
                navigation.up();
                if (assignment != DAY_NIGHT) otherAssignment++;
            }
        }

        void attach() {
            AltScreenButtons.attach(framework);
            expect(installedFilter != null, "application failed to bind its event filter");
        }

        void detach() {
            AltScreenButtons.detach();
            expect(installedFilter == null, "application left a filter attached");
            expect(phoneListener == null && powerListener == null, "application retained a watcher");
        }

        void phone(boolean connected) {
            active = connected ? 1 : 0;
            if (!connected) screen = HOME;
            publish(connected ? new TerminalModeDevice(samePhoneToken, "iPhone",
                    TerminalModeDevice.CONN_METHOD_CARPLAY, true, true, true) : null);
        }

        void power(int state, int terminal) {
            if (terminal == 0) frontPower = state;
            if (powerListener != null) powerListener.notifyPowerListenerOnEnterState(state, terminal);
        }

        void publish(TerminalModeDevice snapshot) {
            currentPhone = snapshot;
            if (phoneListener != null) {
                phoneListener.updateActiveDeviceState(currentPhone);
            }
        }

        Job edge(int kind, int key, int terminal, int delta) {
            time += delta;
            Job job = new Job(new KeyEvent(physicalReceiver, kind, time, key, terminal));
            queue.enqueue(job);
            return job;
        }

        void down() { edge(DOWN, STAR, TERMINAL, 30); }
        void up() { edge(UP, STAR, TERMINAL, 150); }
        void tap() { down(); up(); }
        void show(int nextScreen) {
            screen = nextScreen;
            if (phoneListener != null) phoneListener.updateTMVideoFocus(nextScreen == CARPLAY);
        }

        void flush() {
            int pumped = 0;
            while (queue.getDueJobs() > 0) {
                expect(++pumped <= 100, "queue never settled");
                Job job = queue.getNextJob();
                dispatchThread = true;
                try {
                    if (!job.isCanceled()) ((ATIPEvent) job.getPayload()).dispatch();
                } finally {
                    dispatchThread = false;
                }
            }
        }

        void check(int expectedRequests, int expectedMapChanges, String label) {
            flush();
            expect(requests == expectedRequests && navigation.map.changes == expectedMapChanges,
                    label + ": requests " + requests + " expected " + expectedRequests
                    + ", map toggles " + navigation.map.changes + " expected " + expectedMapChanges);
        }
    }

    static void ordinary(Host h) {
        h.attach();
        h.tap(); h.check(0, 1, "unplugged");
        h.phone(true);
        h.tap(); h.check(1, 1, "connected from Audi Home");
        for (int i = 0; i < 10; ++i) h.tap();
        h.check(1, 1, "burst while already in full CarPlay");
        expect(h.starDowns == 1 && h.starUps == 1, "connected short press reached stock hardkey actions");
        h.show(HOME);
        h.tap(); h.check(2, 1, "return after leaving a displayed CarPlay");
        h.phone(false);
        h.tap(); h.tap(); h.check(2, 3, "two unplugged presses");
        h.detach();
        groups++;
    }

    static void rapidPending(Host h) {
        h.phone(true);
        h.attach();
        h.showImmediately = false;
        // Enqueue multiple presses before the screen can acknowledge the first.
        for (int i = 0; i < 4; ++i) h.tap();
        h.check(1, 0, "concurrent queued taps before acknowledgement");
        // Keep pressing for over eight seconds. Each gap is under 1.5 seconds,
        // while the GUI still reports Audi Home throughout the burst.
        for (int i = 0; i < 9; ++i) {
            h.time += 800;
            h.tap(); h.check(1, 0, "continuous unacknowledged burst " + i);
        }
        expect(h.starDowns == 0 && h.starUps == 0, "slow screen let native hardkey events through");
        h.time += 1600;
        h.tap(); h.check(2, 0, "deliberate retry after a quiet interval");
        h.show(CARPLAY);
        h.tap(); h.check(2, 0, "tap after acknowledgement");
        h.show(HOME);
        h.tap(); h.check(3, 0, "fresh press after returning to Audi");
        h.time += 10000;
        h.tap(); h.check(4, 0, "manual retry after missing acknowledgement");
        h.detach();
        groups++;
    }

    static void reconnects(Host h) {
        h.phone(true);
        h.attach();
        h.down(); h.flush();
        h.phone(false);
        h.up(); h.check(0, 1, "unplug while held");
        h.phone(true);
        h.tap(); h.check(1, 1, "first genuine press after reconnect");
        h.show(HOME);
        h.down(); h.flush();
        h.phone(false); h.phone(true);
        h.up(); h.check(1, 2, "same phone reattached while held");
        h.tap(); h.check(2, 2, "new press after same-phone reattachment");
        for (int i = 0; i < 20; ++i) {
            h.phone(false); h.tap(); h.check(2 + i, 3 + i, "unplug cycle " + i);
            h.phone(true); h.tap(); h.check(3 + i, 3 + i, "new attachment cycle " + i);
        }
        // A session can end while the menu model still reads CarPlay: the service's
        // attachment and activity flags are independent of model 4239.
        h.show(HOME);
        int requests = h.requests, maps = h.navigation.map.changes;
        for (int i = 0; i < 2; ++i) {
            h.down(); h.flush();
            h.publish(new TerminalModeDevice(h.samePhoneToken, "iPhone",
                    TerminalModeDevice.CONN_METHOD_CARPLAY, i == 0, true, i == 1));
            h.phone(true);
            h.up(); h.check(requests, ++maps, "same-token service flag loss during press " + i);
            h.tap(); h.check(++requests, maps, "first complete tap after restored service flags " + i);
            h.show(HOME);
        }
        h.detach();
        groups++;
    }

    static void pendingDisconnect(Host h) {
        h.phone(true); h.attach();
        h.down(); h.flush();
        h.up();
        h.phone(false); h.phone(true);
        h.flush();
        expect(h.requests == 0, "queued press crossed into the new phone attachment");
        int map = h.navigation.map.changes;
        h.tap(); h.check(1, map, "first fresh press after stale queued release");
        h.detach();
        groups++;
    }

    static void unrelated(Host h) {
        h.phone(true); h.attach();
        h.edge(DOWN, KeyEvent.KEY_TEL, TERMINAL, 10);
        h.edge(UP, KeyEvent.KEY_TEL, TERMINAL, 140);
        h.edge(DOWN, KeyEvent.KEY_DRIVE_SELECT, TERMINAL, 20);
        h.edge(UP, KeyEvent.KEY_DRIVE_SELECT, TERMINAL, 140);
        h.edge(DOWN, STAR, TERMINAL + 1, 20);
        h.edge(UP, STAR, TERMINAL + 1, 140);
        h.check(0, 0, "other keys and terminal");
        expect(h.otherKeys == 3, "other keys were dropped");
        h.queue.enqueue(new Job(new KeyEvent(h, DOWN, h.time += 30, STAR, TERMINAL)));
        h.queue.enqueue(new Job(new KeyEvent(h, UP, h.time += 150, STAR, TERMINAL)));
        h.check(0, 0, "synthetic events from another receiver");
        expect(h.syntheticEdges == 2, "same-code synthetic input was captured");
        h.down(); h.edge(DOWN, HOLD, TERMINAL, 600); h.edge(UP, STAR, TERMINAL, 300);
        h.check(0, 1, "long press preserves the original delivered release");
        expect(h.longKeys == 1, "long press was swallowed");
        h.assignment = 2;
        h.tap(); h.check(0, 1, "different original assignment");
        expect(h.otherAssignment == 1, "original assignment did not run");
        h.assignment = DAY_NIGHT;
        h.tap(); h.check(1, 1, "day/night reselected");
        h.detach();
        groups++;
    }

    static void interleavedInput(Host h) {
        h.phone(true); h.attach();
        h.down(); h.flush();
        h.edge(DOWN, KeyEvent.KEY_TEL, TERMINAL, 40);
        h.edge(UP, KeyEvent.KEY_TEL, TERMINAL, 15);
        h.up(); h.check(0, 1, "front phone key pressed while holding star");
        expect(h.otherKeys == 1 && h.starDowns == 1 && h.starUps == 1,
                "chord did not reach its original receivers exactly once");
        h.down(); h.flush();
        h.assignment = 2;
        h.up(); h.check(0, 1, "original assignment changed while star was held");
        expect(h.otherAssignment == 1 && h.starDowns == 2 && h.starUps == 2,
                "assignment change lost or duplicated a factory edge");
        h.assignment = DAY_NIGHT;
        h.down(); h.flush();
        h.phone(false);
        h.up(); h.check(0, 2, "unplugged release returned to Day/night");
        h.phone(true);
        h.tap(); h.check(1, 2, "first complete post-chord tap");
        h.detach();
        groups++;
    }

    static void lifecycle(Host h) {
        h.phone(true);
        h.attach(); h.attach();
        expect(h.installs == 1, "repeated layout attached twice");
        h.down(); h.flush(); h.detach();
        h.up(); h.check(0, 1, "removed binding passed release");
        h.attach(); h.tap(); h.check(1, 1, "first complete press on new binding");
        h.detach(); h.detach();
        expect(h.installs == 2 && h.removals == 2, "unbalanced filter lifecycle");
        h.screen = HOME;
        h.tap(); h.check(1, 2, "original action after detach");
        groups++;
    }

    static void staleDuringDelivery(final Host h) {
        h.phone(true); h.attach();
        h.onMenuRead = new Runnable() {
            public void run() {
                h.phone(false);
                h.phone(true);
            }
        };
        h.tap(); h.check(0, 1, "same iPhone reattached during screen request preparation");
        expect(h.starDowns == 1 && h.starUps == 1, "rejected candidate lost factory key edges");
        h.tap(); h.check(1, 1, "fresh tap on the replacement session");
        h.show(HOME);
        h.onMenuRead = new Runnable() {
            public void run() { h.show(CARPLAY); }
        };
        h.tap(); h.check(1, 1, "CarPlay became visible while preparing the menu request");
        h.screenReadFails = true;
        h.tap(); h.check(1, 1, "connected foreground with a transient unreadable window");
        h.screenReadFails = false;
        h.show(HOME); h.menuReadFails = true;
        h.tap(); h.check(1, 1, "connected background with a transient unreadable menu command");
        expect(h.starDowns == 1 && h.starUps == 1, "failed UI queries reached stock hardkey actions");
        h.menuReadFails = false;
        h.showImmediately = false; h.failAfterWrite = true;
        h.tap(); h.tap(); h.check(2, 1, "uncertain delivery does not retry or toggle the map");
        h.failAfterWrite = false;
        h.time += 10000;
        h.tap(); h.check(3, 1, "subsequent press after request timed out");
        h.detach();
        groups++;
    }

    static void inactivityAndBounce(Host h) {
        h.active = 1; // A stale model alone cannot establish a CarPlay attachment.
        h.attach();
        h.tap(); h.check(0, 1, "stale model after unplug");
        h.publish(new TerminalModeDevice("other", "Android", TerminalModeDevice.CONN_METHOD_ANDROIDAUTO,
                true, true, true));
        h.tap(); h.check(0, 2, "non-CarPlay projection");
        h.phone(true); h.active = 0;
        h.tap(); h.check(0, 3, "phone notification precedes active HMI model");
        h.active = 1;
        h.down(); h.flush();
        h.publish(h.currentPhone);
        h.up(); h.check(1, 3, "repeated unchanged connection report during short press");
        h.show(HOME);
        h.down(); h.up();
        h.edge(UP, STAR, TERMINAL, 0);
        h.check(2, 3, "duplicate release after a real short press");
        int stockDowns = h.starDowns;
        h.down(); h.edge(DOWN, STAR, TERMINAL, 0); h.up();
        h.check(2, 3, "duplicated down on foreground short press");
        expect(h.starDowns == stockDowns, "duplicate down reached the original voice/hardkey path");
        h.detach();
        groups++;
    }

    static void cancellationAndRebinding(Host h) {
        final int[] blockedEdges = {0};
        IJobFilter earlier = new BaseJobFilter() {
            public void enqueue(Job job, int length) {
                Object payload = job.getPayload();
                if (payload instanceof KeyEvent && ((KeyEvent) payload).getKeyCode() == STAR) {
                    blockedEdges[0]++;
                    return;
                }
                super.enqueue(job, length);
            }
        };
        h.queue.addFilter(earlier);
        h.phone(true); h.attach();
        h.tap(); h.check(0, 0, "pre-existing queue filter still blocks both star events");
        expect(blockedEdges[0] == 2, "lost KeyEvent metadata or bypassed an earlier filter");
        expect(h.queue.removeFilter(earlier), "another filter was displaced");
        h.down(); h.flush();
        h.edge(UP, STAR, TERMINAL, 150).cancel();
        h.check(0, 0, "canceled original release was resurrected");
        h.down(); h.up(); h.detach();
        Host next = new Host(); next.phone(true); next.attach();
        h.flush();
        expect(h.requests == 0 && next.requests == 0, "old queued press affected a replacement host");
        next.tap(); next.check(1, 0, "fresh press on replacement host");
        next.detach();
        groups++;
    }

    static void timingAndWatchdog(Host h) {
        h.phone(true);
        h.attach();
        h.down(); h.flush();
        h.edge(UP, STAR, TERMINAL, 0); h.check(1, 0, "same-timestamp batched edges");
        h.show(HOME);
        h.down(); h.flush();
        h.edge(UP, STAR, TERMINAL, 350); h.check(2, 0, "350 ms without native long marker");
        h.down(); h.flush();
        h.time += 1400; h.flush();
        expect(h.starDowns == 1, "lost release retained a factory press after watchdog deadline");
        h.up(); h.check(2, 1, "release arriving after the watchdog");
        h.show(HOME); h.tap(); h.check(3, 1, "next genuine tap after lost release");
        h.down(); h.edge(DOWN, HOLD, TERMINAL, 200); h.edge(UP, STAR, TERMINAL, 20);
        h.check(3, 2, "native long classification wins even with a short synthetic duration");
        expect(h.longKeys == 1, "early long marker was lost");
        h.detach();
        groups++;
    }

    static void powerTransitions(Host h) {
        int[] sleepStates = {IPowerManager.HMI_STANDBY, IPowerManager.HMI_STANDBY_RESTRICTED,
                IPowerManager.HMI_ON_NO_DISPLAY};
        h.phone(true); h.attach();
        for (int i = 0; i < sleepStates.length; ++i) {
            h.down(); h.flush();
            h.power(sleepStates[i], 0);
            h.power(IPowerManager.HMI_ON, 0);
            h.up();
            h.check(i, 0, "old release after front terminal power state " + sleepStates[i]);
            h.tap(); h.check(i + 1, 0, "fresh complete tap after waking " + i);
            h.show(HOME);
        }
        int requests = h.requests;
        h.down(); h.flush();
        h.power(IPowerManager.HMI_STANDBY, 0);
        h.time += 1600; h.flush();
        h.power(IPowerManager.HMI_ON, 0);
        expect(h.starDowns == 0, "old watchdog delivered a stock DOWN after standby");
        h.up(); h.flush();
        int lateReleaseChanges = h.navigation.map.changes;
        h.down(); h.flush();
        h.power(IPowerManager.HMI_STANDBY, 1);
        h.up(); h.check(++requests, lateReleaseChanges, "secondary terminal standby left the front gesture intact");
        h.show(HOME);
        h.tap();
        h.power(IPowerManager.HMI_STANDBY, 0); h.power(IPowerManager.HMI_ON, 0);
        h.flush();
        expect(h.requests == requests, "a pending gesture requested CarPlay after sleep/wake");
        int maps = h.navigation.map.changes;
        expect(lateReleaseChanges == 0 && maps == 0,
                "stale power-cycle inputs toggled native map: late release " + lateReleaseChanges
                        + ", fully queued pair " + (maps - lateReleaseChanges));
        h.phone(false); h.tap(); h.check(requests, 1, "factory map remained usable after standby");
        h.detach();
        groups++;
    }

    static void recordedTaps(Host h, String path) throws Exception {
        h.attach(); h.phone(true);
        int rows = 0, edges = 0;
        BufferedReader in = new BufferedReader(new FileReader(path));
        try {
            expect(in.readLine().startsWith("tick_ms\tboard\tkey"), "unexpected trace schema");
            String line;
            while ((line = in.readLine()) != null) {
                String[] record = line.split("\t");
                rows++;
                if (!record[1].equals("4") || !record[2].equals("58") || !record[5].equals("1")) continue;
                h.time = Long.parseLong(record[0]);
                int kind = record[3].equals("1") ? DOWN : UP;
                h.edge(kind, STAR, TERMINAL, 0); h.flush();
                edges++;
            }
        } finally {
            in.close();
        }
        expect(rows == 57 && edges == 6, "expected three recorded short presses");
        h.check(1, 0, "three captured gestures: background then foreground");
        expect(h.starDowns == 0 && h.starUps == 0, "captured gestures reached stock listener");
        h.detach();
        groups++;
    }

    public static void main(String[] args) throws Exception {
        Host baseline = new Host();
        baseline.tap();
        baseline.check(0, 1, "unmodified P5180 map handler");
        if (args.length == 1 && args[0].equals("stock")) {
            System.out.println("Verified original key receiver and navigation handler with no plugin");
            return;
        }
        try {
            ordinary(new Host());
            rapidPending(new Host());
            reconnects(new Host());
            pendingDisconnect(new Host());
            unrelated(new Host());
            lifecycle(new Host());
            interleavedInput(new Host());
            inactivityAndBounce(new Host());
            cancellationAndRebinding(new Host());
            timingAndWatchdog(new Host());
            recordedTaps(new Host(), args[0]);
            staleDuringDelivery(new Host());
            powerTransitions(new Host());
        } finally {
            AltScreenButtons.detach();
        }
        System.out.println("Passed " + groups + " integrated P5180 Day/night scenario groups");
    }
}
