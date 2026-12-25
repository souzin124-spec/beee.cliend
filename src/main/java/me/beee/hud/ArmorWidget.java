package me.beee.hud;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

final class ArmorWidget extends HudWidget {
    private static final EquipmentSlot[] SLOTS =
            {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    ArmorWidget() {
        super("Armor HUD", "Armor and durability", 0.72f, 0.7f);
    }

    private static List<ItemStack> armor(MinecraftClient mc, boolean preview) {
        List<ItemStack> out = new ArrayList<>();
        for (EquipmentSlot slot : SLOTS) {
            ItemStack s = mc.player.getEquippedStack(slot);
            if (!s.isEmpty()) out.add(s);
        }
        if (out.isEmpty() && preview) {
            out.add(new ItemStack(Items.DIAMOND_HELMET));
            out.add(new ItemStack(Items.DIAMOND_CHESTPLATE));
        }
        return out;
    }

    @Override public int width(MinecraftClient mc, boolean preview) { return 50; }
    @Override public int height(MinecraftClient mc, boolean preview) { return armor(mc, preview).size() * 18; }

    @Override
    protected void draw(DrawContext c, MinecraftClient mc, boolean preview) {
        c.fill(0, 0, 50, height(mc, preview), 0x70000000);
        int y = 0;
        for (ItemStack s : armor(mc, preview)) {
            c.drawItem(s, 1, y + 1);
            if (s.isDamageable()) {
                int left = s.getMaxDamage() - s.getDamage();
                float pct = left / (float) s.getMaxDamage();
                int color = pct > 0.5f ? 0xFF55FF55 : pct > 0.2f ? 0xFFFFFF55 : 0xFFFF5555;
                c.drawTextWithShadow(mc.textRenderer, String.valueOf(left), 20, y + 5, color);
            }
            y += 18;
        }
    }
}
