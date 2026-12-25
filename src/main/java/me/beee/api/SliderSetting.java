package me.beee.api;

public final class SliderSetting extends Setting<Float> {
    private final float min, max, step;

    public SliderSetting(String name, String description, float def, float min, float max, float step) {
        super(name, description, def);
        this.min = min;
        this.max = max;
        this.step = step;
    }

    public float min() { return min; }
    public float max() { return max; }

    @Override
    public void set(Float v) {
        if (v == null || !Float.isFinite(v)) return;
        float snapped = Math.round(v / step) * step;
        super.set(Math.max(min, Math.min(max, snapped)));
    }
}
