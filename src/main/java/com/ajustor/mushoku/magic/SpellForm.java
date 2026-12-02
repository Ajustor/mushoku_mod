package com.ajustor.mushoku.magic;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/** La forme que prend un sort : c'est elle, avec l'école, qui dit ce qu'il fait dans le monde. */
public enum SpellForm implements StringRepresentable {
	/** Une boule lancée droit devant (Water Ball, Fireball). */
	BALL(1.0f, true),
	/** Un trait rapide qui perce (Stone Cannon, lance de glace). */
	LANCE(1.5f, true),
	/** Un mur dressé devant le mage (Earth Wall). */
	WALL(1.6f, true),
	/** Une pluie ou un déluge sur la zone visée (Waterfall). */
	RAIN(2.0f, true),
	/** Une explosion autour du mage ou du point visé (Exodus Flame). */
	BURST(2.2f, true),
	/** Un bourbier qui englue (Quagmire). */
	MIRE(1.8f, false),
	/** Un orage sur la zone visée (Cumulonimbus). */
	STORM(6.0f, false),
	/** La foudre sur la cible (Lightning). */
	BOLT(4.0f, false),
	/** Soigne le mage, ou la créature qu'il regarde. */
	HEAL(1.0f, true),
	/** Protège le mage. */
	SHIELD(1.2f, true),
	/** Purifie poisons et maux. */
	CLEANSE(0.8f, true);

	public static final Codec<SpellForm> CODEC = StringRepresentable.fromEnum(SpellForm::values);

	private final float costFactor;
	private final boolean craftable;

	SpellForm(float costFactor, boolean craftable) {
		this.costFactor = costFactor;
		this.craftable = craftable;
	}

	/** Le coût en mana d'un sort de cette forme, relatif à une boule. */
	public float costFactor() {
		return costFactor;
	}

	/** Un sort créé de toutes pièces peut-il prendre cette forme ? */
	public boolean craftable() {
		return craftable;
	}

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}
}
