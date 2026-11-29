package local.tt;

import de.audi.atip.hmi.event.EventDispatcher;
import de.audi.atip.hmi.event.KeyEvent;
import de.audi.atip.hmi.event.RunnableEvent;
import de.audi.kbd.KeyMap;
import de.esolutions.fw.util.commons.job.BaseJobFilter;
import de.esolutions.fw.util.commons.job.Job;
import org.dsi.ifc.keypanel.Constants;

/** Interposes only on the front keyboard's own events. Downstream queue filters
 * still see a key with its original receiver, timestamps, terminal and key code.
 * Model access, classification and native delivery happen on the HMI thread.
 */
final class DayNightKeyFilter extends BaseJobFilter {
    private static final int TERMINAL = KeyMap.kbdID2termID(Constants.KBD_MFW);
    private static final int STAR = KeyEvent.KEY_JOKER1;
    // P5180 emits KEY_JOKER1_LONGPRESS for a real hold. The deadline only
    // bounds an orphaned DOWN that never received its native long/release.
    private static final long ORPHAN_MS = 1000;
    private static final long DUPLICATE_RELEASE_MS = 300;
    private final DayNightShortcut binding;
    private final EventDispatcher dispatcher;
    private boolean pairedInput; // Only accessed under the host queue's enqueue lock.
    private RoutedKey held;       // All fields below are HMI-thread only.
    private Job watchdog;
    private Object lastClaim;
    private Object lastReceiver;
    private Object abandonedReceiver;
    private long lastRelease;

    DayNightKeyFilter(DayNightShortcut binding) {
        this.binding = binding;
        dispatcher = binding.host.getHMIService().getEventDispatcher();
    }

    public void enqueue(Job job, int size) {
        Object payload = job.getPayload();
        if (job.isCanceled() || payload == null || payload.getClass() != KeyEvent.class) {
            super.enqueue(job, size);
            return;
        }
        KeyEvent key = (KeyEvent) payload;
        if (key.getTerminalID() != TERMINAL || key.getReceiver() == null ||
                !"de.audi.kbd.hmi.KeyInputListener".equals(key.getReceiver().getClass().getName())) {
            super.enqueue(job, size);
            return;
        }
        boolean star = key.getKeyCode() == STAR;
        if (!star && !pairedInput) {
            super.enqueue(job, size);
            return;
        }
        if (star && key.getID() == KeyEvent.KEY_PRESSED) pairedInput = true;
        if (star && key.getID() == KeyEvent.KEY_RELEASED) pairedInput = false;
        RoutedKey routed = new RoutedKey(job, key, binding.session());
        super.enqueue(new Job(routed, job.getDue()), size);
    }

    private final class RoutedKey extends KeyEvent {
        final Job job;
        final KeyEvent original;
        final Object session;
        final Object power;

        RoutedKey(Job job, KeyEvent event, Object session) {
            super(event.getReceiver(), event.getID(), event.getWhen(), event.getKeyCode(), event.getTerminalID());
            this.original = event;
            this.job = job;
            this.session = session;
            this.power = binding.powerCycle();
            setPostedNow(event.getPosted());
            setSdsAction(event.getSdsAction());
            setIgnorePopupRemoval(event.ignorePopupRemoval());
            setConsumed(event.isConsumed());
        }

        public void dispatch() {
            if (!job.isCanceled()) route(this);
        }

        void forward() {
            if (!job.isCanceled()) {
                original.setTerminalID(getTerminalID());
                original.setSdsAction(getSdsAction());
                original.setIgnorePopupRemoval(ignorePopupRemoval());
                if (isConsumed()) original.setConsumed(true);
                original.dispatch();
                if (original.isConsumed()) consume(original.isRepaintNeeded());
            }
        }
    }

    private boolean eligible(Object session) {
        try { return binding.eligible(session); }
        catch (RuntimeException unavailable) { return false; }
    }

    private void route(final RoutedKey key) {
        if (held != null && held.power != binding.powerCycle()) {
            flushHeld(); // Discards the old DOWN and remembers its matching UP.
            lastClaim = null;
        }
        if (key.getKeyCode() == STAR) {
            if (key.power != binding.powerCycle() && key.session != null) {
                boolean staleDayNight = false;
                try { staleDayNight = binding.dayNightSelected(); } catch (RuntimeException unavailable) {}
                if (staleDayNight) {
                    abandonedReceiver = key.getID() == KeyEvent.KEY_PRESSED ? key.getReceiver() : null;
                    return;
                }
            }
            if (key.getID() == KeyEvent.KEY_PRESSED) abandonedReceiver = null;
            if (key.getID() == KeyEvent.KEY_RELEASED && abandonedReceiver == key.getReceiver()) {
                abandonedReceiver = null;
                return;
            }
        }
        if (key.getKeyCode() != STAR || key.isConsumed() || key.original.isConsumed()) {
            lastClaim = null;
            flushHeld();
            key.forward();
            return;
        }
        if (key.getID() == KeyEvent.KEY_PRESSED) {
            lastClaim = null;
            if (held != null) {
                long gap = key.getWhen() - held.getWhen();
                if (key.session == held.session && key.getReceiver() == held.getReceiver()
                        && gap >= 0 && gap <= 25 && eligible(key.session)) return;
                flushHeld();
                key.forward();
                return;
            }
            if (eligible(key.session)) {
                held = key;
                try {
                    // Lost release or a disappearing keyboard must not retain a press.
                    watchdog = dispatcher.postEvent(new RunnableEvent(new Runnable() {
                        public void run() { if (held == key) flushHeld(); }
                    }), ORPHAN_MS);
                    if (watchdog != null) return;
                } catch (RuntimeException unavailable) {}
                held = null;
            }
            key.forward();
            return;
        }
        if (key.getID() == KeyEvent.KEY_RELEASED) {
            RoutedKey down = held;
            boolean duplicate = down == null && lastClaim != null && key.session == lastClaim
                    && lastReceiver == key.getReceiver() && key.getWhen() >= lastRelease
                    && key.getWhen() - lastRelease <= DUPLICATE_RELEASE_MS;
            boolean tap = down != null && down.session == key.session && down.getReceiver() == key.getReceiver()
                    && !down.job.isCanceled() && key.getWhen() >= down.getWhen()
                    && key.getWhen() - down.getWhen() < ORPHAN_MS;
            if (tap || duplicate) {
                // Screen dispatch can synchronously detach this binding. Remove
                // the held edge from shared state before issuing the request.
                clearHeld();
                boolean claimed;
                try { claimed = binding.handle(key.session, duplicate); }
                catch (RuntimeException unavailable) { claimed = false; }
                if (claimed) {
                    lastClaim = key.session;
                    lastReceiver = key.getReceiver();
                    lastRelease = key.getWhen();
                    return;
                }
                if (down != null && down.power != binding.powerCycle()) return;
                if (down != null) down.forward();
            }
        }
        lastClaim = null;
        flushHeld();
        key.forward();
    }

    private void clearHeld() {
        held = null;
        if (watchdog != null) {
            watchdog.cancel();
            watchdog = null;
        }
    }

    private void flushHeld() {
        RoutedKey down = held;
        clearHeld();
        if (down != null) {
            if (down.power == binding.powerCycle()) down.forward();
            else abandonedReceiver = down.getReceiver();
        }
    }

    void releaseOnStop() {
        if (dispatcher.isDispatchThread()) flushHeld();
        else dispatcher.postEvent(new RunnableEvent(new Runnable() {
            public void run() { flushHeld(); }
        }));
    }
}
