package local.tt;

import de.audi.atip.base.IFrameworkAccess;
import de.audi.atip.hmi.IHMIServiceApp;
import de.audi.atip.hmi.event.KeyEvent;
import de.audi.atip.hmi.event.RunnableEvent;
import java.util.Hashtable;
import org.dsi.ifc.base.DSIListener;
import org.dsi.ifc.keypanel.DSIKeyPanel;
import org.dsi.ifc.keypanel.DSIKeyPanelListener;
import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceReference;
import org.osgi.framework.ServiceRegistration;
import org.osgi.util.tracker.ServiceTracker;
import org.osgi.util.tracker.ServiceTrackerCustomizer;

/** Normal OSGi bundle lifecycle for the P5180 front MMI key panel. */
public final class CarPlayButtonActivator implements BundleActivator, ServiceTrackerCustomizer {
    private volatile BundleContext context;
    private volatile ServiceTracker frameworks;
    private volatile ServiceTracker panels;

    public void start(BundleContext context) throws Exception {
        this.context = context;
        frameworks = new ServiceTracker(context, IFrameworkAccess.class.getName(), null);
        try {
            frameworks.open();
            String panelType = DSIKeyPanel.class.getName();
            String filter = "(&(objectClass=" + panelType + ")(DEVICE_NAME=" + panelType
                    + ")(DEVICE_INSTANCE=0))";
            panels = new ServiceTracker(context, context.createFilter(filter), this);
            panels.open();
        } catch (Exception failure) {
            stop(context);
            throw failure;
        }
    }

    public void stop(BundleContext context) {
        ServiceTracker oldPanels = panels;
        panels = null; // Invalidate queued display requests before detaching.
        try {
            if (oldPanels != null) {
                oldPanels.close();
            }
        } finally {
            if (frameworks != null) {
                frameworks.close();
                frameworks = null;
            }
            this.context = null;
        }
    }

    public Object addingService(ServiceReference reference) {
        BundleContext owner = context;
        if (owner == null || panels == null) {
            return null;
        }
        DSIKeyPanel panel = (DSIKeyPanel) owner.getService(reference);
        if (panel == null) {
            return null;
        }
        Binding binding = new Binding(owner, reference, panel);
        boolean ready = false;
        try {
            binding.attach();
            ready = true;
            return binding;
        } finally {
            if (!ready) {
                binding.close();
            }
        }
    }

    public void modifiedService(ServiceReference reference, Object service) {
        ((Binding) service).listener.reset();
    }

    public void removedService(ServiceReference reference, Object service) {
        ((Binding) service).close();
    }

    private final class Binding implements CarPlayKeyPanelListener.Output {
        private final BundleContext owner;
        private final ServiceReference reference;
        private final DSIKeyPanel panel;
        private final CarPlayKeyPanelListener listener = new CarPlayKeyPanelListener(this);
        private ServiceRegistration registration;
        private boolean subscribed;
        private volatile boolean live;
        private boolean delivering; // HMI dispatcher thread only.

        Binding(BundleContext owner, ServiceReference reference, DSIKeyPanel panel) {
            this.owner = owner;
            this.reference = reference;
            this.panel = panel;
        }

        void attach() {
            Hashtable properties = new Hashtable();
            properties.put("DEVICE_NAME", DSIKeyPanelListener.class.getName());
            properties.put("DEVICE_INSTANCE", Integer.valueOf("0"));
            registration = owner.registerService(DSIListener.class.getName(), listener, properties);
            subscribed = true; // Subscription may be established before a failed return.
            panel.setNotification(DSIKeyPanel.ATTR_KEY2, listener);
            live = true;
        }

        private IFrameworkAccess currentFramework() {
            ServiceTracker keyboard = panels;
            ServiceTracker framework = frameworks;
            if (!live || keyboard == null || framework == null || keyboard.getService() != this) {
                return null;
            }
            return (IFrameworkAccess) framework.getService();
        }

        public long now() {
            try {
                IFrameworkAccess framework = currentFramework();
                return framework == null ? -1L : framework.getMonotonicTime();
            } catch (RuntimeException unavailable) {
                return -1L;
            }
        }

        public void onStarTarget(int logicalKey) {
            if (logicalKey != KeyEvent.KEY_TEL) {
                return;
            }
            try {
                final IFrameworkAccess framework = currentFramework();
                if (framework != null) {
                    // The DSI callback and HMI models have separate dispatchers.
                    framework.getHMIService().getEventDispatcher().postEvent(new RunnableEvent(new Runnable() {
                        public void run() {
                            showOnHmiThread(framework);
                        }
                    }));
                }
            } catch (RuntimeException dispatcherUnavailable) {
                System.err.println("TT CarPlay: HMI dispatcher unavailable");
            }
        }

        private void showOnHmiThread(IFrameworkAccess framework) {
            if (delivering) {
                return;
            }
            delivering = true;
            try {
                if (currentFramework() == framework) {
                    IHMIServiceApp hmi = framework.getHmiServiceApp();
                    CarPlayMenuAction action = new CarPlayMenuAction(
                            hmi.getChoiceModel(CarPlayMenuAction.ACTIVE_SMARTPHONE_DEVICE_CHOICE),
                            hmi.getChoiceModel(CarPlayMenuAction.SWITCH_TO_TERMINAL_MODE_CHOICE));
                    action.requestFromCurrentScreen(framework.getHMIService());
                }
            } catch (RuntimeException modelUnavailable) {
                System.err.println("TT CarPlay: projection menu unavailable");
            } finally {
                delivering = false;
            }
        }

        void close() {
            live = false;
            listener.reset();
            try {
                if (subscribed) {
                    panel.clearNotification(DSIKeyPanel.ATTR_KEY2, listener);
                }
            } finally {
                try {
                    if (registration != null) {
                        registration.unregister();
                    }
                } finally {
                    owner.ungetService(reference);
                }
            }
        }
    }
}
