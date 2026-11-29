package de.audi.tghu.navi.app;

import de.audi.atip.hmi.model.ButtonListener;
import de.audi.atip.hmi.modelaccess.ButtonModelApp;
import de.audi.atip.hmi.modelaccess.ChoiceModelApp;
import de.audi.atip.log.LogChannel;
import de.audi.atip.log.NullLogChannel;
import de.audi.tghu.navi.app.map.MapInterface;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** Host-only boundary around the *actual* P5180 HKJokerHandler. Substitutes the
 * model lookup, unavailable navigation engine/display and message sink. The
 * original handler chooses the assignment, edge and whether to call the map.
 */
public final class NavigationProbe implements InvocationHandler {
    private static final int NAV_JOKER_BUTTON = 401304;
    public final MapInterface map = new MapInterface();
    private ButtonListener listener;

    public NavigationProbe(ChoiceModelApp assignment) {
        ButtonModelApp button = (ButtonModelApp) Proxy.newProxyInstance(
                ButtonModelApp.class.getClassLoader(), new Class[]{ButtonModelApp.class}, this);
        HKJokerHandler stockHandler = new HKJokerHandler(
                new NavigationEnv(assignment, button), new Navigation(map), new ManagementServices());
        if (listener != stockHandler) throw new AssertionError("stock navigation listener did not bind");
        if (stockHandler.getClass().getProtectionDomain().getCodeSource().getLocation().equals(
                getClass().getProtectionDomain().getCodeSource().getLocation())) {
            throw new AssertionError("test fixture supplied the navigation handler");
        }
    }

    public Object invoke(Object source, Method method, Object[] args) {
        if (method.getName().equals("setButtonListener")) {
            listener = (ButtonListener) args[0];
            return null;
        }
        throw new AssertionError("unexpected stock map button call " + method);
    }

    public void down() { listener.keyPressed(NAV_JOKER_BUTTON, 0, 0); }
    public void up() { listener.keyReleased(NAV_JOKER_BUTTON, 0, 0); }
}

final class NavigationEnv {
    private final ChoiceModelApp assignment;
    private final ButtonModelApp button;

    NavigationEnv(ChoiceModelApp assignment, ButtonModelApp button) {
        this.assignment = assignment;
        this.button = button;
    }

    public LogChannel getLogChannel() { return NullLogChannel.getInstance(); }
    public ChoiceModelApp getChoiceModel(int id) {
        if (id != 395) throw new AssertionError("unexpected navigation choice " + id);
        return assignment;
    }
    public ButtonModelApp getButtonModel(int id) {
        if (id != 401304) throw new AssertionError("unexpected navigation button " + id);
        return button;
    }
}

final class Navigation {
    private final MapInterface map;
    Navigation(MapInterface map) { this.map = map; }
    public MapInterface getMapInterface() { return map; }
}

final class ManagementServices {
    public void sendMessage(int messageId) { }
}
