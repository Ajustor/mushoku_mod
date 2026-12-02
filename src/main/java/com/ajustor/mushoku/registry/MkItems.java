package com.ajustor.mushoku.registry;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.item.SpellBookItem;
import com.ajustor.mushoku.item.StaffItem;
import com.ajustor.mushoku.magic.Spell;
import com.ajustor.mushoku.magic.Spells;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

import java.util.function.Function;

public final class MkItems {
	/** Le manuel de magie : il enseigne les sorts débutants. */
	public static final Item MAGIC_TEXTBOOK = register("magic_textbook", p -> new SpellBookItem(true, p),
			new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
	/** Un parchemin de sort : il enseigne un sort, et se consume. */
	public static final Item SPELL_SCROLL = register("spell_scroll", p -> new SpellBookItem(false, p),
			new Item.Properties().stacksTo(16).rarity(Rarity.RARE));
	/** Un éclat de pierre magique : le mana cristallisé. */
	public static final Item MAGIC_CRYSTAL = register("magic_crystal", Item::new, new Item.Properties());
	public static final Item MAGIC_CRYSTAL_ORE = register("magic_crystal_ore",
			p -> new net.minecraft.world.item.BlockItem(MkBlocks.MAGIC_CRYSTAL_ORE, p), new Item.Properties().useBlockDescriptionPrefix());
	public static final Item DEEPSLATE_MAGIC_CRYSTAL_ORE = register("deepslate_magic_crystal_ore",
			p -> new net.minecraft.world.item.BlockItem(MkBlocks.DEEPSLATE_MAGIC_CRYSTAL_ORE, p),
			new Item.Properties().useBlockDescriptionPrefix());
	public static final Item APPRENTICE_STAFF = register("apprentice_staff",
			p -> new StaffItem(StaffItem.Tier.APPRENTICE, p), new Item.Properties().stacksTo(1));
	public static final Item WAND = register("wand", p -> new StaffItem(StaffItem.Tier.WAND, p),
			new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
	public static final Item MAGE_STAFF = register("mage_staff", p -> new StaffItem(StaffItem.Tier.MAGE, p),
			new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
	public static final Item SAINT_STAFF = register("saint_staff", p -> new StaffItem(StaffItem.Tier.SAINT, p),
			new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));

	public static final ResourceKey<CreativeModeTab> TAB = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
			Mushoku.id("mushoku"));

	private MkItems() {
	}

	private static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Mushoku.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}

	/** Le parchemin qui enseigne ce sort. */
	public static ItemStack scroll(Spell spell) {
		ItemStack stack = new ItemStack(SPELL_SCROLL);
		stack.set(MkComponents.SCROLL_SPELL, spell.id());
		return stack;
	}

	public static void register() {
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, TAB, FabricCreativeModeTab.builder()
				.title(Component.translatable("itemGroup.mushoku.mushoku"))
				.icon(() -> new ItemStack(MAGIC_TEXTBOOK))
				.displayItems((parameters, output) -> {
					output.accept(MAGIC_TEXTBOOK);
					output.accept(MAGIC_CRYSTAL);
					output.accept(MAGIC_CRYSTAL_ORE);
					output.accept(DEEPSLATE_MAGIC_CRYSTAL_ORE);
					output.accept(APPRENTICE_STAFF);
					output.accept(WAND);
					output.accept(MAGE_STAFF);
					output.accept(SAINT_STAFF);
					for (Spell spell : Spells.all()) {
						output.accept(scroll(spell));
					}
				})
				.build());
	}
}
