package local.tt;

import de.audi.atip.base.IFrameworkAccess;
import org.osgi.framework.BundleContext;

/** Binds the optional button listener to the framework supplied by AltScreen. */
public final class AltScreenButtons {
    // Callers may re-enter while OSGi is registering or removing services.
    private static long lastRequest;
    private static BundleContext requestedContext;
    private static boolean updating;

    // Only the thread reconciling requests touches the current binding.
    private static BundleContext activeContext;
    private static CarPlayButtonActivator activeButtons;

    private AltScreenButtons() {
    }

    public static void attach(IFrameworkAccess framework) {
        long request;
        synchronized (AltScreenButtons.class) {
            request = ++lastRequest;
        }
        BundleContext context = contextOf(framework);
        synchronized (AltScreenButtons.class) {
            // A slow lookup must not resurrect an older host after detach().
            if (request != lastRequest) {
                return;
            }
            requestedContext = context;
            if (updating) {
                return;
            }
            updating = true;
        }
        while (true) {
            // Never hold our monitor while calling the host or its trackers.
            if (activeContext != context) {
                changeBinding(context);
            }
            synchronized (AltScreenButtons.class) {
                if (context == requestedContext) {
                    updating = false;
                    return;
                }
                context = requestedContext;
            }
        }
    }

    public static void detach() {
        attach(null);
    }

    private static BundleContext contextOf(IFrameworkAccess framework) {
        if (framework != null) {
            try {
                return framework.getBundleCxt();
            } catch (RuntimeException unavailable) {
                System.err.println("TT CarPlay buttons: host context unavailable");
            } catch (LinkageError unavailable) {
                System.err.println("TT CarPlay buttons: host context API unavailable");
            }
        }
        return null;
    }

    private static void changeBinding(BundleContext context) {
        if (activeButtons != null) {
            stop(activeButtons, activeContext);
            activeButtons = null;
            activeContext = null;
        }
        if (context == null) {
            return;
        }
        synchronized (AltScreenButtons.class) {
            if (context != requestedContext) {
                return;
            }
        }
        CarPlayButtonActivator buttons = null;
        try {
            buttons = new CarPlayButtonActivator();
            buttons.start(context);
            activeButtons = buttons;
            activeContext = context;
        } catch (Exception unavailable) {
            System.err.println("TT CarPlay buttons: could not start listener");
        } catch (LinkageError unavailable) {
            System.err.println("TT CarPlay buttons: listener API unavailable");
        } finally {
            if (buttons != null && activeButtons == null) {
                stop(buttons, context);
            }
        }
    }

    private static void stop(CarPlayButtonActivator buttons, BundleContext context) {
        try {
            buttons.stop(context);
        } catch (RuntimeException unavailable) {
            System.err.println("TT CarPlay buttons: listener cleanup incomplete");
        } catch (LinkageError unavailable) {
            System.err.println("TT CarPlay buttons: listener cleanup API unavailable");
        }
    }
}
