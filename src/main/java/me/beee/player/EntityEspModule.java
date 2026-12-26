package me.beee.player;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import me.beee.api.Category;
import me.beee.api.ColorSetting;
import me.beee.api.ListSetting;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;
import me.beee.module.Module;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

/** Used twice: once for passive mobs and once for hostile mobs. */
public final class EntityEspModule extends Module {
    /** Mobs the game files under MISC that players still think of as passive. */
    private static final Set<String> MISC_PASSIVE = Set.of("minecraft:villager", "minecraft:iron_golem",
            "minecraft:snow_golem", "minecraft:copper_golem");

    public final ListSetting mobs;
    public final ColorSetting color;
    public final Setting<Boolean> tracers = add(new Setting<>("Tracers", "", false));
    public final SliderSetting range = (SliderSetting) add(new SliderSetting("Range", "Blocks", 64, 8, 256, 8));

    public EntityEspModule(boolean hostile) {
        super(hostile ? "Hostile ESP" : "Passive ESP", "Selected mobs through walls", Category.PLAYER);
        mobs = (ListSetting) add(new ListSetting("Mobs", Set.copyOf(ids(hostile)), () -> ids(hostile),
                id -> Registries.ENTITY_TYPE.get(Identifier.of(id)).getName().getString()));
        color = (ColorSetting) add(new ColorSetting("Color", hostile ? 0 : 120));
    }

    private static List<String> ids(boolean hostile) {
        Set<String> out = new LinkedHashSet<>();
        for (EntityType<?> type : Registries.ENTITY_TYPE) {
            String id = Registries.ENTITY_TYPE.getId(type).toString();
            SpawnGroup group = type.getSpawnGroup();
            boolean match = hostile ? group == SpawnGroup.MONSTER
                    : (group != SpawnGroup.MONSTER && group != SpawnGroup.MISC) || MISC_PASSIVE.contains(id);
            if (match) out.add(id);
        }
        return out.stream().sorted().toList();
    }
}
