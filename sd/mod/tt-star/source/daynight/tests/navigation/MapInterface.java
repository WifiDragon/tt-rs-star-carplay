package de.audi.tghu.navi.app.map;

/** Observable off-car map output. The caller is P5180's original navigation handler. */
public final class MapInterface {
    public int changes;
    public boolean toggleDayNightView() {
        changes++;
        return (changes & 1) != 0;
    }
}
