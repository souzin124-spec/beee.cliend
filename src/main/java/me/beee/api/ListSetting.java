package me.beee.api;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/** A set of ids picked from a long list. The set is replaced, never edited in place. */
public final class ListSetting extends Setting<Set<String>> {
    public final Supplier<List<String>> options;
    public final Function<String, String> label;

    public ListSetting(String name, Set<String> def, Supplier<List<String>> options, Function<String, String> label) {
        super(name, "", Set.copyOf(def));
        this.options = options;
        this.label = label;
    }

    public void toggle(String id) {
        Set<String> next = new LinkedHashSet<>(get());
        if (!next.remove(id)) next.add(id);
        set(Set.copyOf(next));
    }
}
