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
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;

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
			// Les bêtes du continent démon rôdent de jour comme de nuit ; les créatures de fantasy de l'Overworld
			// ne sortent que dans le noir, comme les monstres du jeu.
			SpawnPlacements.register(type, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
					b.biped() ? Monster::checkMonsterSpawnRules : Monster::checkAnyLightMonsterSpawnRules);
			TYPES.put(b, type);
			ResourceKey<Item> egg = ResourceKey.create(Registries.ITEM, Mushoku.id(b.id() + "_spawn_egg"));
			EGGS.put(b, Registry.register(BuiltInRegistries.ITEM, egg, new SpawnEggItem(new Item.Properties().spawnEgg(type).setId(egg))));
		}
		// Le tréant marche la nuit dans les forêts ; l'ogre rôde dans les plaines, les savanes et la taïga. Les
		// gobelins, eux, ne viennent que de leurs camps (world/GoblinCamp).
		BiomeModifications.addSpawn(BiomeSelectors.includeByKey(TREANT_BIOMES), MobCategory.MONSTER, type(Beast.TREANT), 6, 1, 1);
		BiomeModifications.addSpawn(BiomeSelectors.includeByKey(OGRE_BIOMES), MobCategory.MONSTER, type(Beast.OGRE), 4, 1, 1);
	}

	@SuppressWarnings("unchecked")
	public static final ResourceKey<Biome>[] TREANT_BIOMES = new ResourceKey[] {Biomes.FOREST, Biomes.BIRCH_FOREST, Biomes.DARK_FOREST,
			Biomes.OLD_GROWTH_BIRCH_FOREST, Biomes.OLD_GROWTH_PINE_TAIGA, Biomes.OLD_GROWTH_SPRUCE_TAIGA, Biomes.FLOWER_FOREST};
	@SuppressWarnings("unchecked")
	public static final ResourceKey<Biome>[] OGRE_BIOMES = new ResourceKey[] {Biomes.PLAINS, Biomes.SAVANNA, Biomes.SAVANNA_PLATEAU,
			Biomes.TAIGA, Biomes.WINDSWEPT_HILLS, Biomes.MEADOW};
}
