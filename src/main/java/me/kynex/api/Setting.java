package me.kynex.api;

import java.util.function.Consumer;

/** Minimal setting used by the Kynex GUI. */
public class Setting<T> {
    private final String name;
    private final String description;
    private T value;
    private final T defaultValue;
    private Consumer<T> onChanged;

    public Setting(String name, String description, T defaultValue) {
        this.name = name;
        this.description = description == null ? "" : description;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public T get() {
        return value;
    }

    public void set(T value) {
        this.value = value;
        if (onChanged != null) onChanged.accept(value);
    }

    public T getDefault() {
        return defaultValue;
    }

    public Setting<T> onChanged(Consumer<T> c) {
        this.onChanged = c;
        return this;
    }

    public String getConfigName() {
        return name;
    }

    // helpers for GUI row kinds
    public boolean isBoolean() {
        return value instanceof Boolean;
    }

    public boolean isNumber() {
        return value instanceof Number;
    }

    public boolean isEnum() {
        return value instanceof Enum;
    }

    public boolean isString() {
        return value instanceof String;
    }
}
