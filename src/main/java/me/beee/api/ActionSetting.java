package me.beee.api;

/** A button row. It holds no saved value. */
public final class ActionSetting extends Setting<Runnable> {
    public ActionSetting(String name, String description, Runnable action) {
        super(name, description, action);
    }
}
