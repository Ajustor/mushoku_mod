package com.ajustor.mushoku.character;

import com.ajustor.mushoku.registry.MkItems;
import net.minecraft.core.component.DataComponents;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Ce qu'on peut offrir à un compagnon : à manger, des fleurs, et ce qu'il aime le plus. Le reste (armes, bâtons,
 * livres de sorts...) n'est pas un cadeau : le clic garde son rôle habituel (apprendre, commercer...).
 */
public final class Gifts {
	private Gifts() {
	}

	public static boolean giftable(NovelCharacter c, ItemStack stack) {
		return !stack.isEmpty() && (favorite(c, stack) || stack.has(DataComponents.FOOD) || stack.is(ConventionalItemTags.FLOWERS));
	}

	/** Son cadeau préféré, d'après le roman quand il en dit quelque chose. */
	public static boolean favorite(NovelCharacter c, ItemStack stack) {
		return switch (c) {
			// Paul aime boire : à défaut de vin, l'hydromel.
			case PAUL -> stack.is(Items.HONEY_BOTTLE) || stack.is(Items.COOKED_BEEF);
			case AISHA -> stack.is(Items.CAKE) || stack.is(Items.COOKIE) || stack.is(Items.PUMPKIN_PIE);
			// Roxy l'érudite : des livres, et les cristaux de mana.
			case ROXY -> stack.is(Items.BOOK) || stack.is(MkItems.MAGIC_CRYSTAL);
			// Ghislaine et Éris ne jurent que par la viande.
			case GHISLAINE -> stack.is(Items.COOKED_BEEF) || stack.is(Items.COOKED_MUTTON) || stack.is(Items.COOKED_PORKCHOP);
			case ERIS -> stack.is(Items.COOKED_BEEF) || stack.is(Items.COOKED_PORKCHOP) || stack.is(Items.COOKED_CHICKEN);
			case RUIJERD -> stack.is(Items.BREAD) || stack.is(Items.BAKED_POTATO) || stack.is(Items.COOKED_COD);
			case RUDEUS -> stack.is(Items.BAKED_POTATO) || stack.is(Items.COOKED_CHICKEN);
			case SYLPHIE -> stack.is(ConventionalItemTags.FLOWERS) || stack.is(Items.SWEET_BERRIES);
			default -> false;
		};
	}
}
