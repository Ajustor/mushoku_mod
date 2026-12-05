package com.ajustor.mushoku.registry;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.character.CharacterEntity;
import com.ajustor.mushoku.character.NovelCharacter;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;

import java.util.EnumMap;
import java.util.Map;

/** Les personnages du roman : un type d'entité et un œuf d'apparition chacun. */
public final class MkCharacters {
	private static final Map<NovelCharacter, EntityType<CharacterEntity>> TYPES = new EnumMap<>(NovelCharacter.class);
	private static final Map<NovelCharacter, Item> EGGS = new EnumMap<>(NovelCharacter.class);

	private MkCharacters() {
	}

	public static EntityType<CharacterEntity> type(NovelCharacter character) {
		return TYPES.get(character);
	}

	public static Map<NovelCharacter, Item> eggs() {
		return EGGS;
	}

	/** Une brute n'apparaît que dans l'obscurité, et jamais en paix. */
	private static boolean canMonsterSpawn(EntityType<CharacterEntity> type, ServerLevelAccessor level, EntitySpawnReason reason,
			BlockPos pos, RandomSource random) {
		return level.getDifficulty() != Difficulty.PEACEFUL
				&& (EntitySpawnReason.ignoresLightRequirements(reason) || Monster.isDarkEnoughToSpawn(level, pos, random))
				&& Mob.checkMobSpawnRules(type, level, reason, pos, random);
	}

	public static void register() {
		for (NovelCharacter c : NovelCharacter.values()) {
			ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, Mushoku.id(c.id()));
			boolean monster = c.is(NovelCharacter.Role.MONSTER);
			EntityType.Builder<CharacterEntity> builder = EntityType.Builder.<CharacterEntity>of(CharacterEntity::new,
							monster ? MobCategory.MONSTER : c.unique() ? MobCategory.MISC : MobCategory.CREATURE)
					.sized(0.6f * c.scale(), 1.8f * c.scale()).eyeHeight(1.62f * c.scale()).clientTrackingRange(10);
			if (monster) {
				// Les brutes disparaissent en mode paisible, comme les monstres.
				builder = builder.notInPeaceful();
			}
			EntityType<CharacterEntity> type = Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
			CharacterEntity.bind(type, c);
			FabricDefaultAttributeRegistry.register(type, CharacterEntity.attributes(c));
			if (!c.unique()) {
				SpawnPlacements.register(type, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
						c.is(NovelCharacter.Role.MONSTER) ? MkCharacters::canMonsterSpawn : Mob::checkMobSpawnRules);
			}
			TYPES.put(c, type);
			ResourceKey<Item> egg = ResourceKey.create(Registries.ITEM, Mushoku.id(c.id() + "_spawn_egg"));
			EGGS.put(c, Registry.register(BuiltInRegistries.ITEM, egg, new SpawnEggItem(new Item.Properties().spawnEgg(type).setId(egg))));
		}
	}
}
