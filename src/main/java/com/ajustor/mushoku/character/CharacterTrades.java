package com.ajustor.mushoku.character;

import com.ajustor.mushoku.magic.Spell;
import com.ajustor.mushoku.magic.SpellRank;
import com.ajustor.mushoku.magic.Theory;
import com.ajustor.mushoku.magic.Spells;
import com.ajustor.mushoku.registry.MkItems;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.ItemLike;

import java.util.ArrayList;
import java.util.List;

/**
 * Ce que vendent et achètent les habitants. Chacun reste fidèle à son personnage : Paul vend des armes,
 * Zenith des remèdes, Lilia la cuisine de la maison, Norn des douceurs, Aisha du matériel de mage (et des billets pour le continent démon), les Migurd
 * de quoi vivre et rentrer, et
 * Kishirika, l'impératrice démon, des parchemins de sorts tirés au hasard.
 */
public final class CharacterTrades {
	private static final int STOCK = 8;

	private CharacterTrades() {
	}

	/** Les offres de ce personnage ; vide s'il ne commerce pas. */
	public static MerchantOffers create(NovelCharacter c, RandomSource random) {
		MerchantOffers offers = new MerchantOffers();
		switch (c) {
			case PAUL -> {
				offers.add(sell(3, new ItemStack(Items.IRON_SWORD)));
				offers.add(sell(4, new ItemStack(Items.SHIELD)));
				offers.add(sell(7, new ItemStack(Items.IRON_CHESTPLATE)));
				offers.add(sell(2, new ItemStack(Items.ARROW, 16)));
				offers.add(buy(Items.LEATHER, 8));
			}
			case ZENITH -> {
				offers.add(sell(2, PotionContents.createItemStack(Items.POTION, Potions.HEALING)));
				offers.add(sell(3, PotionContents.createItemStack(Items.POTION, Potions.REGENERATION)));
				offers.add(sell(6, new ItemStack(Items.GOLDEN_APPLE)));
				offers.add(sell(8, MkItems.scroll(Spells.HEALING)));
				offers.add(book(Theory.HEALING, 6));
				offers.add(book(Theory.BARRIER, 6));
				offers.add(book(Theory.DETOX, 6));
				offers.add(buy(Items.SWEET_BERRIES, 16));
			}
			case LILIA -> {
				offers.add(sell(1, new ItemStack(Items.BREAD, 6)));
				offers.add(sell(1, new ItemStack(Items.COOKED_BEEF, 4)));
				offers.add(sell(2, new ItemStack(Items.PUMPKIN_PIE, 3)));
				offers.add(sell(3, new ItemStack(Items.CAKE)));
				offers.add(buy(Items.WHEAT, 20));
			}
			case NORN -> {
				offers.add(sell(1, new ItemStack(Items.COOKIE, 8)));
				offers.add(sell(1, new ItemStack(Items.POPPY, 4)));
				offers.add(sell(1, new ItemStack(Items.CORNFLOWER, 4)));
				offers.add(buy(Items.SUGAR_CANE, 18));
			}
			case AISHA -> {
				offers.add(sell(2, new ItemStack(MkItems.MAGIC_CRYSTAL)));
				offers.add(sell(5, new ItemStack(MkItems.APPRENTICE_STAFF)));
				offers.add(sell(9, new ItemStack(MkItems.RANOA_WAND)));
				offers.add(sell(6, MkItems.scroll(Spells.WATER_BALL)));
				offers.add(sell(6, MkItems.scroll(Spells.STONE_BULLET)));
				offers.add(sell(8, new ItemStack(MkItems.SHIP_TICKET)));
				offers.add(book(Theory.INTRODUCTION, 3));
				offers.add(book(Theory.FORMS, 6));
				offers.add(book(Theory.FIRE, 6));
				offers.add(book(Theory.EARTH, 6));
				offers.add(buy(Items.PAPER, 24));
			}
			case MIGURD -> {
				offers.add(sell(6, new ItemStack(MkItems.SHIP_TICKET)));
				offers.add(sell(1, new ItemStack(Items.BAKED_POTATO, 6)));
				offers.add(sell(3, new ItemStack(MkItems.MAGIC_CRYSTAL, 2)));
				offers.add(sell(7, MkItems.scroll(com.ajustor.mushoku.magic.Spells.WATER_BALL)));
				offers.add(book(Theory.WATER, 5));
				// Le bâton à crosse que portent les mages Migurd, comme Roxy : cher, et un seul par jour.
				offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, 24), java.util.Optional.of(new ItemCost(MkItems.MAGIC_CRYSTAL, 4)),
						new ItemStack(MkItems.ROXY_STAFF), 1, 15, 0.05f));
				offers.add(buy(Items.MUTTON, 10));
			}
			case KISHIRIKA -> {
				// L'impératrice démon a toujours un trésor ancien à brader... trois parchemins tirés au hasard.
				List<Spell> pool = new ArrayList<>(Spells.all().stream()
						.filter(s -> s.rank().ordinal() <= SpellRank.SAINT.ordinal()).toList());
				for (int i = 0; i < 3 && !pool.isEmpty(); i++) {
					Spell spell = pool.remove(random.nextInt(pool.size()));
					int price = 6 + spell.rank().ordinal() * 8;
					offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, Math.min(64, price)),
							java.util.Optional.of(new ItemCost(MkItems.MAGIC_CRYSTAL, 1 + spell.rank().ordinal())),
							MkItems.scroll(spell), 2, 10, 0.05f));
				}
				offers.add(sell(4, new ItemStack(MkItems.MAGIC_CRYSTAL, 3)));
				offers.add(book(Theory.WIND, 6));
				offers.add(book(Theory.AMPLIFICATION, 16));
				offers.add(buy(Items.GOLD_INGOT, 4));
			}
			default -> {
			}
		}
		return offers;
	}

	private static MerchantOffer sell(int emeralds, ItemStack result) {
		return new MerchantOffer(new ItemCost(Items.EMERALD, emeralds), result, STOCK, 2, 0.05f);
	}

	/** Un traité de théorie magique. */
	private static MerchantOffer book(Theory theory, int emeralds) {
		return new MerchantOffer(new ItemCost(Items.EMERALD, emeralds), new ItemStack(MkItems.THEORY_BOOKS.get(theory)), 3, 5, 0.05f);
	}

	private static MerchantOffer buy(ItemLike item, int count) {
		return new MerchantOffer(new ItemCost(item, count), new ItemStack(Items.EMERALD), STOCK * 2, 2, 0.05f);
	}
}
