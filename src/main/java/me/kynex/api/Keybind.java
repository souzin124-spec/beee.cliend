package me.kynex.api;

import org.lwjgl.glfw.GLFW;

/** Simple keybind used by modules and the GUI. */
public final class Keybind {
    public static final Keybind NONE = new Keybind(-1, false);

    private int key;
    private boolean mouse;

    public Keybind(int key, boolean mouse) {
        this.key = key;
        this.mouse = mouse;
    }

    public int getKey() {
        return key;
    }

    public boolean isMouse() {
        return mouse;
    }

    public void set(int key, boolean mouse) {
        this.key = key;
        this.mouse = mouse;
    }

    public boolean isEmpty() {
        return key < 0;
    }

    public String getDisplay() {
        if (isEmpty()) return "None";
        if (mouse) return "M" + key;
        String name = GLFW.glfwGetKeyName(key, 0);
        if (name != null) return name.toUpperCase();
        return "Key " + key;
    }
}
