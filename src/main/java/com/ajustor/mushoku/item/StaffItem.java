package com.ajustor.mushoku.item;

import net.minecraft.world.item.Item;

/**
 * Un bâton de mage : tenu en main, il renforce les sorts et en réduit le coût. La pierre magique
 * enchâssée au bout fait toute la différence.
 */
public class StaffItem extends Item {
	private final Tier tier;

	public StaffItem(Tier tier, Properties properties) {
		super(properties);
		this.tier = tier;
	}

	public Tier tier() {
		return tier;
	}

	public enum Tier {
		NONE(0, 0),
		/** Le bâton d'apprenti : du bois et un éclat de cristal. */
		APPRENTICE(0.1f, 0.05f),
		/** La baguette : légère et discrète, une pierre magique au bout d'une tige d'ébène. */
		WAND(0.15f, 0.1f),
		/** Le bâton de mage, avec une vraie pierre magique. */
		MAGE(0.25f, 0.15f),
		/** Un bâton d'exception, comme Aqua Heartia : une pierre magique rare au cœur d'un bois noble. */
		RELIC(0.35f, 0.2f),
		/** Un bâton de maître, digne d'un mage de rang saint. */
		SAINT(0.45f, 0.25f);

		private final float powerBonus;
		private final float costReduction;

		Tier(float powerBonus, float costReduction) {
			this.powerBonus = powerBonus;
			this.costReduction = costReduction;
		}

		public float powerBonus() {
			return powerBonus;
		}

		public float costReduction() {
			return costReduction;
		}
	}
}
