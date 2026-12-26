package me.beee.combat;

import me.beee.api.SliderSetting;
import me.beee.social.Friends;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Items;
import net.minecraft.util.hit.EntityHitResult;

public final class MaceSwapModule extends SwapModule {
    public final SliderSetting minFall = (SliderSetting) add(new SliderSetting("Min fall", "Blocks, 0 = every hit", 1.5f, 0, 10, 0.5f));

    public MaceSwapModule() {
        super("Mace Swap", "Hit with your mace while falling");
    }

    @Override
    protected int choose(MinecraftClient mc) {
        if (!(mc.crosshairTarget instanceof EntityHitResult hit) || !(hit.getEntity() instanceof LivingEntity)
                || Friends.is(hit.getEntity()) || mc.player.fallDistance < minFall.get()) return -1;
        return CombatUtil.hotbar(mc.player, s -> s.isOf(Items.MACE));
    }
}
