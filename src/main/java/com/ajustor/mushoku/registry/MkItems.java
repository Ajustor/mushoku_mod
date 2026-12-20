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
	/** Un tome de sort, rangé dans les bibliothèques de l'académie : il enseigne un sort, et reste. */
	public static final Item SPELL_TOME = register("spell_tome", p -> new SpellBookItem(false, false, p),
			new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
	/** Un parchemin vierge : on y transcrit, depuis son grimoire, un sort qu'on maîtrise. */
	public static final Item BLANK_SCROLL = register("blank_scroll", Item::new, new Item.Properties().stacksTo(64));
	/** Un éclat de pierre magique : le mana cristallisé. */
	public static final Item MAGIC_CRYSTAL = register("magic_crystal", com.ajustor.mushoku.item.MagicCrystalItem::new, new Item.Properties());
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
	/** La baguette que le maître offre à l'élève qui a fini son apprentissage. */
	public static final Item GRADUATION_WAND = register("graduation_wand", p -> new StaffItem(StaffItem.Tier.WAND, p),
			new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
	/** La baguette des élèves de l'université de magie de Ranoa. */
	public static final Item RANOA_WAND = register("ranoa_wand", p -> new StaffItem(StaffItem.Tier.WAND, p),
			new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
	/** Le bâton de Roxy, à la tête enroulée en crosse. */
	public static final Item ROXY_STAFF = register("roxy_staff", p -> new StaffItem(StaffItem.Tier.MAGE, p),
			new Item.Properties().stacksTo(1).rarity(Rarity.RARE));
	/** Un bâton de guérisseuse, bois blanc et anneau d'or. */
	public static final Item HEALER_STAFF = register("healer_staff", p -> new StaffItem(StaffItem.Tier.MAGE, p),
			new Item.Properties().stacksTo(1).rarity(Rarity.RARE));
	/** Aqua Heartia, le bâton offert à Rudeus par la famille Boreas. */
	public static final Item AQUA_HEARTIA = register("aqua_heartia", p -> new StaffItem(StaffItem.Tier.RELIC, p),
			new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));

	/** Le tableau de la guilde des aventuriers. */
	/** La craie magique : de quoi relier deux cercles de téléportation, et la base des cercles. */
	public static final Item MAGIC_CHALK = register("magic_chalk", Item::new, new Item.Properties());
	public static final Item AMPLIFICATION_CIRCLE = register("amplification_circle",
			p -> new net.minecraft.world.item.BlockItem(MkBlocks.AMPLIFICATION_CIRCLE, p), new Item.Properties().useBlockDescriptionPrefix());
	public static final Item SEAL_CIRCLE = register("seal_circle",
			p -> new net.minecraft.world.item.BlockItem(MkBlocks.SEAL_CIRCLE, p), new Item.Properties().useBlockDescriptionPrefix());
	public static final Item TELEPORT_CIRCLE = register("teleport_circle",
			p -> new net.minecraft.world.item.BlockItem(MkBlocks.TELEPORT_CIRCLE, p),
			new Item.Properties().useBlockDescriptionPrefix().rarity(Rarity.RARE));

	public static final Item DUNGEON_GATE = register("dungeon_gate",
			p -> new net.minecraft.world.item.BlockItem(MkBlocks.DUNGEON_GATE, p), new Item.Properties().useBlockDescriptionPrefix());
	public static final Item MANA_RESERVE = register("mana_reserve",
			p -> new net.minecraft.world.item.BlockItem(MkBlocks.MANA_RESERVE, p), new Item.Properties().useBlockDescriptionPrefix());

	public static final Item GUILD_BOARD = register("guild_board",
			p -> new net.minecraft.world.item.BlockItem(MkBlocks.GUILD_BOARD, p), new Item.Properties().useBlockDescriptionPrefix());
	public static final Item GOBLIN_TOTEM = register("goblin_totem",
			p -> new net.minecraft.world.item.BlockItem(MkBlocks.GOBLIN_TOTEM, p), new Item.Properties().useBlockDescriptionPrefix());
	/** La carte d'aventurier, remise à l'inscription : au nom du joueur, avec son rang. */
	public static final Item ADVENTURER_CARD = register("adventurer_card", Item::new,
			new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
	/** Les traités de théorie magique, un par sujet. */
	public static final java.util.Map<com.ajustor.mushoku.magic.Theory, Item> THEORY_BOOKS = theoryBooks();

	/** Un billet de traversée vers le continent démon (ou retour). */
	public static final Item SHIP_TICKET = register("ship_ticket", com.ajustor.mushoku.item.ShipTicketItem::new,
			new Item.Properties().stacksTo(16));

	public static final ResourceKey<CreativeModeTab> TAB = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
			Mushoku.id("mushoku"));

	private MkItems() {
	}

	private static java.util.Map<com.ajustor.mushoku.magic.Theory, Item> theoryBooks() {
		java.util.Map<com.ajustor.mushoku.magic.Theory, Item> books = new java.util.EnumMap<>(com.ajustor.mushoku.magic.Theory.class);
		for (com.ajustor.mushoku.magic.Theory theory : com.ajustor.mushoku.magic.Theory.values()) {
			books.put(theory, register("theory_" + theory.id(), p -> new com.ajustor.mushoku.item.TheoryBookItem(theory, p),
					new Item.Properties().stacksTo(1).rarity(theory == com.ajustor.mushoku.magic.Theory.AMPLIFICATION ? Rarity.RARE : Rarity.UNCOMMON)));
		}
		return books;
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

	/** Le tome qui enseigne ce sort. */
	public static ItemStack tome(Spell spell) {
		ItemStack stack = new ItemStack(SPELL_TOME);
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
					output.accept(GRADUATION_WAND);
					output.accept(RANOA_WAND);
					output.accept(ROXY_STAFF);
					output.accept(HEALER_STAFF);
					output.accept(AQUA_HEARTIA);
					output.accept(SHIP_TICKET);
					output.accept(BLANK_SCROLL);
					THEORY_BOOKS.values().forEach(output::accept);
					output.accept(GUILD_BOARD);
					output.accept(GOBLIN_TOTEM);
					output.accept(MAGIC_CHALK);
					output.accept(AMPLIFICATION_CIRCLE);
					output.accept(SEAL_CIRCLE);
					output.accept(TELEPORT_CIRCLE);
					output.accept(MANA_RESERVE);
					for (com.ajustor.mushoku.dungeon.DungeonRank rank : com.ajustor.mushoku.dungeon.DungeonRank.values()) {
						net.minecraft.world.item.ItemStack gate = new net.minecraft.world.item.ItemStack(DUNGEON_GATE);
						gate.set(net.minecraft.core.component.DataComponents.BLOCK_STATE,
								net.minecraft.world.item.component.BlockItemStateProperties.EMPTY
										.with(com.ajustor.mushoku.dungeon.DungeonGateBlock.RANK, rank.ordinal()));
						output.accept(gate);
					}
					if (com.ajustor.mushoku.compat.create.CreateCompat.loaded()) {
						output.accept(com.ajustor.mushoku.compat.create.CreateContent.MANA_MOTOR_ITEM);
					}
					output.accept(ADVENTURER_CARD);
					MkCharacters.eggs().values().forEach(output::accept);
					MkBeasts.eggs().values().forEach(output::accept);
					for (Spell spell : Spells.all()) {
						output.accept(scroll(spell));
					}
					for (Spell spell : Spells.all()) {
						output.accept(tome(spell));
					}
				})
				.build());
	}
}
