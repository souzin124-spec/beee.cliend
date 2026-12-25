package me.beee.hud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

final class TotemWidget extends HudWidget {
    TotemWidget() {
        super("Totem Counter", "Totems you carry", 0.6f, 0.8f);
    }

    private static int count(MinecraftClient mc) {
        int n = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack s = mc.player.getInventory().getStack(i);
            if (s.isOf(Items.TOTEM_OF_UNDYING)) n += s.getCount();
        }
        ItemStack off = mc.player.getEquippedStack(EquipmentSlot.OFFHAND);
        return off.isOf(Items.TOTEM_OF_UNDYING) ? n + off.getCount() : n;
    }

    @Override public int width(MinecraftClient mc, boolean preview) { return 38; }
    @Override public int height(MinecraftClient mc, boolean preview) { return 18; }

    @Override
    protected void draw(DrawContext c, MinecraftClient mc, boolean preview) {
        c.fill(0, 0, 38, 18, 0x70000000);
        c.drawItem(new ItemStack(Items.TOTEM_OF_UNDYING), 1, 1);
        int n = count(mc);
        c.drawTextWithShadow(mc.textRenderer, "x" + n, 20, 5, n == 0 ? 0xFFFF5555 : 0xFFFFFFFF);
    }
}
