package com.ajustor.mushoku.registry;

import com.ajustor.mushoku.Mushoku;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.material.MapColor;

import java.util.function.Function;

/**
 * Le minerai de cristal magique : du mana cristallisé dans la roche, qui luit faiblement dans le noir.
 * Il se trouve dans tout l'Overworld, plus souvent en profondeur (dans la deepslate), et se mine à la
 * pioche de fer.
 */
public final class MkBlocks {
	public static final Block MAGIC_CRYSTAL_ORE = register("magic_crystal_ore",
			p -> new DropExperienceBlock(UniformInt.of(2, 5), p),
			BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(3f, 3f).requiresCorrectToolForDrops()
					.lightLevel(state -> 4));
	public static final Block DEEPSLATE_MAGIC_CRYSTAL_ORE = register("deepslate_magic_crystal_ore",
			p -> new DropExperienceBlock(UniformInt.of(3, 7), p),
			BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(4.5f, 3f).requiresCorrectToolForDrops()
					.sound(SoundType.DEEPSLATE).lightLevel(state -> 5));

	/** La boue sans fond du Bourbier : on s'y enfonce jusqu'à la taille. Elle n'existe que le temps du sort. */
	public static final Block QUAGMIRE = register("quagmire", com.ajustor.mushoku.block.QuagmireBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).noCollision().noOcclusion().strength(0.6f).sound(SoundType.MUD)
					.noLootTable().isSuffocating((state, level, pos) -> false));

	/** Le tableau de la guilde des aventuriers : on s'y inscrit et on y prend ses quêtes. */
	public static final Block GUILD_BOARD = register("guild_board", com.ajustor.mushoku.block.GuildBoardBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2f).sound(SoundType.WOOD).noOcclusion().ignitedByLava());

	/** Le totem du camp gobelin : tant qu'il est debout, de nouveaux gobelins arrivent. */
	public static final Block GOBLIN_TOTEM = register("goblin_totem", com.ajustor.mushoku.block.GoblinTotemBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BROWN).strength(2.5f).sound(SoundType.WOOD).noOcclusion().randomTicks()
					.ignitedByLava());

	/** Les cercles magiques tracés à la craie (voir {@link com.ajustor.mushoku.circle.CircleType}). */
	public static final Block AMPLIFICATION_CIRCLE = circle(com.ajustor.mushoku.circle.CircleType.AMPLIFICATION);
	public static final Block SEAL_CIRCLE = circle(com.ajustor.mushoku.circle.CircleType.SEAL);
	public static final Block TELEPORT_CIRCLE = circle(com.ajustor.mushoku.circle.CircleType.TELEPORT);

	/** Le portail ancien : il ouvre un donjon (voir {@link com.ajustor.mushoku.dungeon.Dungeons}). Il ne se casse pas. */
	public static final Block DUNGEON_GATE = register("dungeon_gate", com.ajustor.mushoku.dungeon.DungeonGateBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(-1f, 3600000f).noLootTable().sound(SoundType.DEEPSLATE_BRICKS)
					.lightLevel(state -> 7));

	/** La réserve de mana : un cristal où l'on verse son mana pour les machines (voir le moteur de mana, compat Create). */
	public static final Block MANA_RESERVE = register("mana_reserve", com.ajustor.mushoku.block.ManaReserveBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).strength(1.5f).sound(SoundType.AMETHYST)
					.noOcclusion().lightLevel(state -> 3 + state.getValue(com.ajustor.mushoku.block.ManaReserveBlock.FILL) * 3));
	public static final net.minecraft.world.level.block.entity.BlockEntityType<com.ajustor.mushoku.block.ManaReserveBlockEntity> MANA_RESERVE_ENTITY =
			Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Mushoku.id("mana_reserve"),
					new net.minecraft.world.level.block.entity.BlockEntityType<>(com.ajustor.mushoku.block.ManaReserveBlockEntity::new,
							java.util.Set.of(MANA_RESERVE)));

	public static final ResourceKey<PlacedFeature> ORE_PLACED = ResourceKey.create(Registries.PLACED_FEATURE,
			Mushoku.id("ore_magic_crystal"));
	public static final ResourceKey<PlacedFeature> ORE_DEEP_PLACED = ResourceKey.create(Registries.PLACED_FEATURE,
			Mushoku.id("ore_magic_crystal_deep"));

	private MkBlocks() {
	}

	private static Block circle(com.ajustor.mushoku.circle.CircleType type) {
		return register(type.id(), p -> new com.ajustor.mushoku.circle.MagicCircleBlock(type, p),
				BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).noCollision().noOcclusion().strength(0.4f)
						.sound(SoundType.CALCITE).lightLevel(state -> 5)
						.pushReaction(net.minecraft.world.level.material.PushReaction.POPPED));
	}

	private static Block register(String name, Function<BlockBehaviour.Properties, Block> factory,
			BlockBehaviour.Properties properties) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, Mushoku.id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties.setId(key)));
	}

	public static void register() {
		// Deux couches : des veines éparses partout sous la surface, d'autres plus riches tout en bas.
		BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.UNDERGROUND_ORES,
				ORE_PLACED);
		BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.UNDERGROUND_ORES,
				ORE_DEEP_PLACED);
	}
}
