package com.ajustor.mushoku.monster;

/**
 * Les monstres de l'œuvre. Leur modèle vient de tools/monsters.py ; la taille du rendu (scale) agrandit le
 * modèle sans changer ses proportions.
 *
 * @param pack       taille des meutes à l'apparition (min, max)
 * @param aggressive attaque-t-il à vue ? (sinon, seulement si on le frappe)
 */
public enum Beast {
	/** Le coyote Pax : une meute de canidés de deux mètres, qui déferle par dizaines. */
	PAX_COYOTE("pax_coyote", 1.0f, 0.9f, 1.15f, 14, 3, 0.34, 0, 0, 4, 8, true),
	/** Le loup acide (rang C) : plus de trois mètres, il crache un liquide qui ronge chair et armure. */
	ACID_WOLF("acid_wolf", 1.6f, 1.4f, 1.8f, 34, 6, 0.32, 4, 0, 2, 3, true),
	/** La tortue de roche géante : une carapace de pierre où dorment de petites pierres magiques. */
	ROCK_TURTLE("rock_turtle", 1.5f, 1.4f, 1.5f, 60, 6, 0.14, 14, 1, 1, 2, false),
	/** L'hydre de manatite : ses écailles absorbent la magie, ses têtes repoussent si on ne les cautérise pas. */
	MANATITE_HYDRA("manatite_hydra", 2.4f, 3.6f, 3.0f, 400, 12, 0.22, 12, 1, 1, 1, true);

	private final String id;
	private final float scale;
	private final float width;
	private final float height;
	private final double health;
	private final double damage;
	private final double speed;
	private final double armor;
	private final double knockback;
	private final int packMin;
	private final int packMax;
	private final boolean aggressive;

	Beast(String id, float scale, float width, float height, double health, double damage, double speed, double armor,
			double knockback, int packMin, int packMax, boolean aggressive) {
		this.id = id;
		this.scale = scale;
		this.width = width;
		this.height = height;
		this.health = health;
		this.damage = damage;
		this.speed = speed;
		this.armor = armor;
		this.knockback = knockback;
		this.packMin = packMin;
		this.packMax = packMax;
		this.aggressive = aggressive;
	}

	public String id() {
		return id;
	}

	public float scale() {
		return scale;
	}

	public float width() {
		return width;
	}

	public float height() {
		return height;
	}

	public double health() {
		return health;
	}

	public double damage() {
		return damage;
	}

	public double speed() {
		return speed;
	}

	public double armor() {
		return armor;
	}

	public double knockback() {
		return knockback;
	}

	public int packMin() {
		return packMin;
	}

	public int packMax() {
		return packMax;
	}

	public boolean aggressive() {
		return aggressive;
	}
}
