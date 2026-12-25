package me.beee.api;

import java.util.List;
import java.util.function.Supplier;

/** A string picked from a list that may change at runtime. */
public final class ChoiceSetting extends Setting<String> {
    private final Supplier<List<String>> options;

    public ChoiceSetting(String name, String description, String def, Supplier<List<String>> options) {
        super(name, description, def);
        this.options = options;
    }

    public void cycle(int dir) {
        List<String> list = options.get();
        if (list.isEmpty()) return;
        int i = list.indexOf(get());
        set(list.get(Math.floorMod(i < 0 ? 0 : i + dir, list.size())));
    }
}
