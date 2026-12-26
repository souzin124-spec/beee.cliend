package me.beee.player;

import java.util.ArrayList;
import java.util.List;
import me.beee.gui.BeeeDraw;
import me.beee.module.ModuleManager;
import me.beee.social.Friends;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/** Draws every ESP box, tracer and nametag as one HUD layer. */
public final class Overlay {
    private static final EquipmentSlot[] GEAR = {EquipmentSlot.MAINHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND};

    private Overlay() {
    }

    public static void render(DrawContext c, float tickProgress) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null || mc.options.hudHidden) return;
        NametagsModule tags = ModuleManager.NAMETAGS;
        PlayerEspModule players = ModuleManager.PLAYER_ESP;
        BlockEspModule blocks = ModuleManager.BLOCK_ESP;
        EntityEspModule passive = ModuleManager.PASSIVE_ESP, hostile = ModuleManager.HOSTILE_ESP;
        if (!(tags.isToggled() || players.isToggled() || blocks.isToggled()
                || passive.isToggled() || hostile.isToggled())) return;
        Projector view = new Projector(mc, tickProgress);

        if (blocks.isToggled()) {
            int color = blocks.color.argb();
            for (BlockPos p : blocks.visible()) {
                view.box(c, p.getX(), p.getY(), p.getZ(), p.getX() + 1, p.getY() + 1, p.getZ() + 1, color);
                if (blocks.tracers.get()) view.tracer(c, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, color);
            }
        }

        List<Entity> tagged = new ArrayList<>();
        for (Entity e : mc.world.getEntities()) {
            if (e == mc.player || e.isRemoved()) continue;
            float distance = mc.player.distanceTo(e);
            if (e instanceof PlayerEntity) {
                if (players.isToggled() && distance <= players.range.get()) {
                    outline(c, view, e, tickProgress, Friends.is(e) ? 0xFF55FF55 : players.color.argb(),
                            players.tracers.get());
                }
                if (tags.isToggled() && tags.players.get() && distance <= tags.range.get()) tagged.add(e);
            } else if (e instanceof ItemEntity) {
                if (tags.isToggled() && tags.items.get() && distance <= tags.range.get()) tagged.add(e);
            } else if (e instanceof LivingEntity && (passive.isToggled() || hostile.isToggled())) {
                String id = Registries.ENTITY_TYPE.getId(e.getType()).toString();
                for (EntityEspModule m : new EntityEspModule[]{passive, hostile}) {
                    if (m.isToggled() && distance <= m.range.get() && m.mobs.get().contains(id)) {
                        outline(c, view, e, tickProgress, m.color.argb(), m.tracers.get());
                    }
                }
            }
        }
        // Far to near, so closer tags end up on top.
        tagged.sort((a, b) -> Float.compare(mc.player.distanceTo(b), mc.player.distanceTo(a)));
        for (Entity e : tagged) {
            if (e instanceof PlayerEntity p) playerTag(c, mc, view, p, tickProgress);
            else itemTag(c, view, (ItemEntity) e, tickProgress);
        }
    }

    private static void outline(DrawContext c, Projector view, Entity e, float td, int color, boolean tracer) {
        Vec3d at = e.getLerpedPos(td);
        Box b = e.getBoundingBox().offset(at.x - e.getX(), at.y - e.getY(), at.z - e.getZ());
        view.box(c, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, color);
        if (tracer) view.tracer(c, at.x, (b.minY + b.maxY) / 2, at.z, color);
    }

    private static void itemTag(DrawContext c, Projector view, ItemEntity e, float td) {
        Vec3d at = e.getLerpedPos(td);
        float[] s = view.project(at.x, at.y + 0.75, at.z);
        if (s == null) return;
        ItemStack stack = e.getStack();
        String text = stack.getName().getString() + " \u00a76x" + stack.getCount();
        label(c, text, Math.round(s[0]), Math.round(s[1]), 0xFFFFFFFF);
    }

    private static void playerTag(DrawContext c, MinecraftClient mc, Projector view, PlayerEntity p, float td) {
        Vec3d at = p.getLerpedPos(td);
        float[] s = view.project(at.x, p.getBoundingBox().maxY - p.getY() + at.y + 0.35, at.z);
        if (s == null) return;
        NametagsModule tags = ModuleManager.NAMETAGS;
        float scale = tags.playerSize.get();
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(s[0], s[1]);
        c.getMatrices().scale(scale, scale);

        float health = p.getHealth() + p.getAbsorptionAmount();
        String hp = health > 13 ? "\u00a7a" : health > 6 ? "\u00a7e" : "\u00a7c";
        String text = (Friends.is(p) ? "\u00a7a[F] \u00a7r" : "") + p.getName().getString() + " " + hp + (int) Math.ceil(health);
        PlayerListEntry entry = mc.getNetworkHandler() == null ? null
                : mc.getNetworkHandler().getPlayerListEntry(p.getUuid());
        if (entry != null) text += " \u00a7b[" + entry.getLatency() + "ms]";
        label(c, text, 0, -10, 0xFFFFFFFF);

        if (tags.gear.get()) {
            List<ItemStack> gear = new ArrayList<>();
            for (EquipmentSlot slot : GEAR) {
                ItemStack stack = p.getEquippedStack(slot);
                if (!stack.isEmpty()) gear.add(stack);
            }
            int x = -gear.size() * 9;
            for (ItemStack stack : gear) {
                c.drawItem(stack, x + 1, -28);
                c.drawStackOverlay(mc.textRenderer, stack, x + 1, -28);
                gearText(c, stack, x + 9);
                x += 18;
            }
        }
        c.getMatrices().popMatrix();
    }

    /** Durability above the icon, enchantments stacked above that, both at half size. */
    private static void gearText(DrawContext c, ItemStack stack, int centre) {
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(centre, -28);
        c.getMatrices().scale(0.5f, 0.5f);
        int y = -10;
        if (stack.isDamageable()) {
            float left = 1 - stack.getDamage() / (float) stack.getMaxDamage();
            int color = left > 0.5f ? 0xFF55FF55 : left > 0.2f ? 0xFFFFFF55 : 0xFFFF5555;
            BeeeDraw.textC(c, Math.round(left * 100) + "%", 0, y, color);
            y -= 10;
        }
        ItemEnchantmentsComponent enchants = stack.getEnchantments();
        int shown = 0;
        for (var e : enchants.getEnchantmentEntries()) {
            RegistryEntry<Enchantment> type = e.getKey();
            if (shown++ == 4 || type.getKey().isEmpty()) break;
            String path = type.getKey().get().getValue().getPath();
            BeeeDraw.textC(c, path.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + e.getIntValue(), 0, y, 0xFFFFFFFF);
            y -= 9;
        }
        c.getMatrices().popMatrix();
    }

    private static void label(DrawContext c, String text, int x, int y, int color) {
        int half = BeeeDraw.w(text) / 2;
        c.fill(x - half - 2, y - 2, x + half + 3, y + 9, 0x80000000);
        BeeeDraw.textC(c, text, x, y, color);
    }
}
