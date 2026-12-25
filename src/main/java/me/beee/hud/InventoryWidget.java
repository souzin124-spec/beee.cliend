package me.beee.hud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;

final class InventoryWidget extends HudWidget {
    InventoryWidget() {
        super("Inventory", "Your inventory on screen", 0.01f, 0.35f);
    }

    @Override public int width(MinecraftClient mc, boolean preview) { return 9 * 18 + 2; }
    @Override public int height(MinecraftClient mc, boolean preview) { return 3 * 18 + 2; }

    @Override
    protected void draw(DrawContext c, MinecraftClient mc, boolean preview) {
        c.fill(0, 0, width(mc, preview), height(mc, preview), 0x70000000);
        for (int i = 0; i < 27; i++) {
            int x = 1 + (i % 9) * 18, y = 1 + (i / 9) * 18;
            c.fill(x + 1, y + 1, x + 17, y + 17, 0x30FFFFFF);
            ItemStack stack = mc.player.getInventory().getStack(i + 9);
            if (stack.isEmpty()) continue;
            c.drawItem(stack, x + 1, y + 1);
            c.drawStackOverlay(mc.textRenderer, stack, x + 1, y + 1);
        }
    }
}
