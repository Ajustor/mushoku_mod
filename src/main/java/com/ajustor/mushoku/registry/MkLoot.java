package com.ajustor.mushoku.registry;

import com.ajustor.mushoku.magic.Spell;
import com.ajustor.mushoku.magic.SpellRank;
import com.ajustor.mushoku.magic.Spells;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.EmptyLootItem;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.SetComponentsFunction;

import java.util.Map;

/**
 * Les parchemins se trouvent dans les coffres du monde : les donjons et les temples pour les sorts
 * modestes, la bibliothèque des forts et les manoirs pour les plus grands. Le manuel de magie, lui,
 * se trouve dans les temples des villages.
 */
public final class MkLoot {
	/** Pour chaque coffre : le rang le plus haut qu'on peut y trouver, et la chance d'un parchemin. */
	private static final Map<ResourceKey<LootTable>, Chest> CHESTS = Map.of(
			BuiltInLootTables.SIMPLE_DUNGEON, new Chest(SpellRank.INTERMEDIATE, 0.35f),
			BuiltInLootTables.ABANDONED_MINESHAFT, new Chest(SpellRank.INTERMEDIATE, 0.2f),
			BuiltInLootTables.DESERT_PYRAMID, new Chest(SpellRank.ADVANCED, 0.35f),
			BuiltInLootTables.JUNGLE_TEMPLE, new Chest(SpellRank.ADVANCED, 0.4f),
			BuiltInLootTables.STRONGHOLD_LIBRARY, new Chest(SpellRank.SAINT, 0.7f),
			BuiltInLootTables.WOODLAND_MANSION, new Chest(SpellRank.KING, 0.6f),
			BuiltInLootTables.VILLAGE_TEMPLE, new Chest(SpellRank.INTERMEDIATE, 0.3f));

	private record Chest(SpellRank maxRank, float chance) {
	}

	private MkLoot() {
	}

	public static void register() {
		LootTableEvents.MODIFY.register((key, table, source, registries) -> {
			Chest chest = CHESTS.get(key);
			if (chest == null || !source.isBuiltin()) {
				return;
			}
			LootPool.Builder pool = LootPool.lootPool();
			int total = 0;
			for (Spell spell : Spells.all()) {
				if (spell.rank().atLeast(chest.maxRank()) && spell.rank() != chest.maxRank()) {
					continue;
				}
				// Plus un sort est haut, plus il est rare.
				int weight = 1 << Math.max(0, 6 - spell.rank().ordinal() * 2);
				total += weight;
				pool.add(LootItem.lootTableItem(MkItems.SPELL_SCROLL).setWeight(weight)
						.apply(SetComponentsFunction.setComponent(MkComponents.SCROLL_SPELL, spell.id())));
			}
			if (key == BuiltInLootTables.VILLAGE_TEMPLE) {
				pool.add(LootItem.lootTableItem(MkItems.MAGIC_TEXTBOOK).setWeight(total / 2));
				total += total / 2;
			}
			int empty = Math.round(total * (1 - chest.chance()) / chest.chance());
			pool.add(EmptyLootItem.emptyItem().setWeight(empty));
			table.withPool(pool);
			// Aqua Heartia, très rarement, au fond des bibliothèques et des manoirs.
			if (key == BuiltInLootTables.STRONGHOLD_LIBRARY || key == BuiltInLootTables.WOODLAND_MANSION) {
				table.withPool(LootPool.lootPool()
						.add(LootItem.lootTableItem(MkItems.AQUA_HEARTIA).setWeight(1))
						.add(EmptyLootItem.emptyItem().setWeight(19)));
			}
		});
	}
}
