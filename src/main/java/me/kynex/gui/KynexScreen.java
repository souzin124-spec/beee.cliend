import net.minecraft.client.gui.Click;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;@Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x();
        double my = click.y();
        int button = click.button();

        pressX = (int) mx;
        pressY = (int) my;
        pressBtn = button;
        pressInViewport = mx >= vpX && mx < vpX + vpW && my >= vpY && my < vpY + vpH;
        pressed = null;
        dragZone = null;
        for (int i = zones.size() - 1; i >= 0; i--) {
            Zone z = zones.get(i);
            if (z.has((int) mx, (int) my)) {
                pressed = z;
                if (z.drag != null) dragZone = z;
                if (z.click != null) z.click.run((int) mx, (int) my, button);
                return true;
            }
        }
        if (themeOpen) {
            themeOpen = false;
            return true;
        }
        if (mx < wx || mx > wx + ww || my < wy || my > wy + wh) {
            close();
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (windowDirty) {
            KynexTheme.save();
            windowDirty = false;
        }
        dragZone = null;
        pressed = null;
        scrollDragging = false;
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (dragZone != null && dragZone.drag != null) {
            dragZone.drag.run((int) click.x(), (int) click.y());
            return true;
        }
        return super.mouseDragged(click, dx, dy);
    }

    // mouseScrolled giữ nguyên — API không đổi trên 1.21.11

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();

        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (themeOpen) {
                themeOpen = false;
                return true;
            }
            if (focusBuf != null) {
                clearFocus();
                return true;
            }
            close();
            return true;
        }
        if (focusBuf != null) {
            if (key == GLFW.GLFW_KEY_BACKSPACE && focusBuf.length() > 0) {
                focusBuf.setLength(focusBuf.length() - 1);
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER) {
                clearFocus();
                return true;
            }
        }
        if (bindingModule != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                bindingModule.getKeybind().set(-1, false);
            } else {
                bindingModule.getKeybind().set(key, false);
            }
            bindingModule = null;
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (focusBuf != null && input.isValidChar()) {
            focusBuf.append(input.asString());
            return true;
        }
        return super.charTyped(input);
    }

    @Override
    public boolean shouldPause() {
        return false;
    } 
