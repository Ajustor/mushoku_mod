package com.ajustor.mushoku.machine;

import com.ajustor.mushoku.magic.Element;

import java.util.List;

/**
 * Les règles du moteur de mana (compat Create), sans rien de Create : ce qu'il fournit et ce qu'il coûte.
 * Le mage choisit l'école qui l'anime ; plus on règle le moteur vite, plus il consomme.
 */
public final class ManaMotorRules {
	private ManaMotorRules() {
	}

	/** Les écoles qui peuvent animer un moteur : celles d'attaque. */
	public static final List<Element> SCHOOLS = List.of(Element.WIND, Element.WATER, Element.FIRE, Element.EARTH);
	/** La vitesse maximale, comme le moteur créatif de Create. */
	public static final int MAX_SPEED = 256;
	public static final int DEFAULT_SPEED = 16;
	/** Au-delà de cette distance (ou dans une autre dimension), le mage paie double. */
	public static final double REACH = 16;
	/** Le mana par seconde vaut la vitesse divisée par ce nombre, avant le facteur de l'école. */
	public static final float RPM_PER_MANA = 32f;
	/** Un mage à court s'arrête sous le coût d'une seconde ; il ne repart qu'avec ce mana-là de côté. */
	public static final float RESTART_MANA = 15f;
	/** Le moteur paie toutes les secondes. */
	public static final int PERIOD = 20;

	public static boolean school(Element element) {
		return element != null && SCHOOLS.contains(element);
	}

	/** La capacité de contrainte par tour/minute (Create la multiplie par la vitesse). */
	public static float capacityPerRpm(Element element) {
		if (element == null) {
			return 0;
		}
		return switch (element) {
			case WIND -> 8;
			case WATER -> 16;
			case FIRE -> 32;
			case EARTH -> 64;
			default -> 0;
		};
	}

	/** Le vent est léger et économe, la terre lourde et gourmande. */
	public static float costFactor(Element element) {
		if (element == null) {
			return 1;
		}
		return switch (element) {
			case WIND -> 0.5f;
			case WATER -> 0.75f;
			case FIRE -> 1f;
			case EARTH -> 1.5f;
			default -> 1f;
		};
	}

	/** Le mana que coûte une seconde de marche, à cette vitesse, de près ou de loin. */
	public static float manaPerSecond(Element element, int speed, boolean far) {
		if (speed == 0 || !school(element)) {
			return 0;
		}
		return Math.abs(speed) / RPM_PER_MANA * costFactor(element) * (far ? 2 : 1);
	}

	/** La contrainte totale fournie à cette vitesse. */
	public static float capacity(Element element, int speed) {
		return capacityPerRpm(element) * Math.abs(speed);
	}
}
