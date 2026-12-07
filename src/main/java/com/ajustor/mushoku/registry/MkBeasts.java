package com.ajustor.mushoku.registry;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.monster.Beast;
import com.ajustor.mushoku.monster.BeastEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.EnumMap;
import java.util.Map;

/** Les monstres de l'œuvre : un type d'entité et un œuf chacun. */
public final class MkBeasts {
	private static final Map<Beast, EntityType<BeastEntity>> TYPES = new EnumMap<>(Beast.class);
	private static final Map<Beast, Item> EGGS = new EnumMap<>(Beast.class);

	private MkBeasts() {
	}

	public static EntityType<BeastEntity> type(Beast beast) {
		return TYPES.get(beast);
	}

	public static Map<Beast, Item> eggs() {
		return EGGS;
	}

	public static void register() {
		for (Beast b : Beast.values()) {
			ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, Mushoku.id(b.id()));
			EntityType<BeastEntity> type = Registry.register(BuiltInRegistries.ENTITY_TYPE, key,
					EntityType.Builder.<BeastEntity>of(BeastEntity::new, MobCategory.MONSTER)
							.sized(b.width(), b.height()).clientTrackingRange(b == Beast.MANATITE_HYDRA ? 12 : 8)
							.notInPeaceful().build(key));
			BeastEntity.bind(type, b);
			FabricDefaultAttributeRegistry.register(type, BeastEntity.attributes(b));
			// Les bêtes du continent démon rôdent de jour comme de nuit.
			SpawnPlacements.register(type, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
					Monster::checkAnyLightMonsterSpawnRules);
			TYPES.put(b, type);
			ResourceKey<Item> egg = ResourceKey.create(Registries.ITEM, Mushoku.id(b.id() + "_spawn_egg"));
			EGGS.put(b, Registry.register(BuiltInRegistries.ITEM, egg, new SpawnEggItem(new Item.Properties().spawnEgg(type).setId(egg))));
		}
	}
}
