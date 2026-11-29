package local.tt;

import de.audi.atip.base.IFrameworkAccess;

/** Entry used by the installed TT panel on startup and subsequent layout changes. */
public final class AltScreenButtons {
    private static IFrameworkAccess requested;
    private static DayNightShortcut active;
    private static boolean changing;

    private AltScreenButtons() {}

    public static void attach(IFrameworkAccess host) {
        synchronized (AltScreenButtons.class) {
            requested = host;
            if (changing || (active != null && active.host == host)) return;
            changing = true;
        }
        while (true) {
            DayNightShortcut next = null;
            try {
                if (active != null) active.close();
                if (host != null) {
                    next = new DayNightShortcut(host);
                    next.start();
                }
            } catch (RuntimeException unavailable) {
                if (next != null) next.close();
                next = null;
                System.err.println("TT star: day/night shortcut unavailable.");
            } catch (LinkageError unavailable) {
                if (next != null) next.close();
                next = null;
                System.err.println("TT star: required P5180 interface unavailable.");
            }
            synchronized (AltScreenButtons.class) {
                active = next;
                if (host == requested) {
                    changing = false;
                    return;
                }
                host = requested;
            }
        }
    }

    public static void detach() { attach(null); }
}
