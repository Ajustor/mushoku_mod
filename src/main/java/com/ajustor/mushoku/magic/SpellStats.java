package com.ajustor.mushoku.magic;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Les chiffres de base des sorts créés : les effets ({@link SpellEffects}, {@link Charging}) s'en
 * servent, et la fiche de l'écran de création les montre. Ce sont des valeurs « de base » : un bâton,
 * la maîtrise ou la charge d'un projectile les font grandir.
 */
public final class SpellStats {
	private SpellStats() {
	}

	// ---- Formules -----------------------------------------------------------------------------

	/** Dégâts d'une boule ou d'une lance. La lance de terre est un obus (le Canon de pierre) : elle frappe plus fort. */
	public static float projectileDamage(Element element, SpellForm form, int power) {
		float base = 4 + 2.5f * power;
		if (form != SpellForm.LANCE) {
			return base;
		}
		return base * (element == Element.EARTH ? 1.8f : 1.6f);
	}

	/** Dégâts d'un mur de feu, à chaque contact. */
	public static float wallDamage(int power) {
		return 1.5f + power;
	}

	/** Dégâts d'une pluie (ou d'une tornade), à chaque coup. */
	public static float rainDamage(int power) {
		return 1.5f + power;
	}

	public static double rainRadius(int power) {
		return 2.5 + power;
	}

	public static int rainTicks(int power) {
		return 40 + power * 30;
	}

	/** Dégâts d'une explosion. */
	public static float burstDamage(int power) {
		return 3 + power * 3;
	}

	public static double burstRadius(int power) {
		return 3 + power * 1.5;
	}

	/** À partir de cette puissance, l'explosion naît là où le mage regarde, et non autour de lui. */
	public static boolean burstAtTarget(int power) {
		return power >= 3;
	}

	public static int wallHalfWidth(int power) {
		return 1 + power;
	}

	public static int wallHeight(int power) {
		return 2 + power;
	}

	public static int wallTicks(int power) {
		return 200 + power * 100;
	}

	/** Points de vie rendus par un soin. */
	public static float healAmount(int power) {
		return 4 * power;
	}

	/** Secondes de régénération après le soin (0 : aucune). */
	public static int healRegenSeconds(int power) {
		return power >= 2 ? 3 * power : 0;
	}

	/** Niveau (amplificateur) de l'absorption que donne un bouclier. */
	public static int shieldAmplifier(int power) {
		return power * 2 - 1;
	}

	/** Points de vie que le bouclier absorbe : 4 par niveau d'absorption. */
	public static int shieldAbsorption(int power) {
		return 4 * (shieldAmplifier(power) + 1);
	}

	public static int shieldTicks(int power) {
		return 600 + power * 300;
	}

	// ---- La fiche -----------------------------------------------------------------------------

	/** Ce que fait un sort, en un mot : c'est le badge de la fiche. */
	public enum Effect {
		DAMAGE(0xFFB03024),
		HEAL(0xFF2E7D3A),
		PROTECTION(0xFF5A5290),
		PURIFICATION(0xFF7A3E9A),
		CONTROL(0xFF2E6A8A);

		private final int color;

		Effect(int color) {
			this.color = color;
		}

		/** Couleur ARGB du badge. */
		public int color() {
			return color;
		}

		public Component displayName() {
			return Component.translatable("sheet.mushoku.effect." + name().toLowerCase(java.util.Locale.ROOT));
		}
	}

	/**
	 * La fiche d'un sort : son effet, le chiffre qui compte ({@code value}, ou {@code NaN} s'il n'y en a pas)
	 * et ce qu'il mesure, la cible, et quelques précisions.
	 */
	public record Sheet(Effect effect, float value, Component valueLabel, Component target, List<Component> details) {
	}

	private static Component t(String key, Object... args) {
		return Component.translatable("sheet.mushoku." + key, args);
	}

	private static String num(double value) {
		double rounded = Math.round(value * 10) / 10.0;
		return rounded == Math.rint(rounded) ? Long.toString(Math.round(rounded)) : Double.toString(rounded);
	}

	private static String seconds(int ticks) {
		return num(ticks / 20.0);
	}

	/**
	 * La fiche d'un sort combiné : celle de l'école principale, avec ce que la seconde ajoute (la foudre
	 * et la vapeur frappent plus fort ; toutes laissent leur effet).
	 */
	public static Sheet sheet(Element element, SpellForm form, int power, Element secondary) {
		Sheet base = sheet(element, form, power);
		Fusion fusion = Fusion.of(element, secondary);
		if (fusion == null || !IncantationParser.FUSION_FORMS.contains(form)) {
			return base;
		}
		List<Component> details = new ArrayList<>();
		details.add(Component.translatable("sheet.mushoku.detail.fusion", fusion.displayName().copy().withColor(fusion.color()),
				fusion.description()));
		details.addAll(base.details());
		float value = Float.isNaN(base.value()) ? base.value() : base.value() * (1 + fusion.bonusFactor());
		return new Sheet(base.effect(), value, base.valueLabel(), base.target(), details);
	}

	public static Sheet sheet(Element element, SpellForm form, int power) {
		List<Component> details = new ArrayList<>();
		return switch (form) {
			case BALL, LANCE -> {
				float damage = projectileDamage(element, form, power);
				details.add(t("detail.hearts", num(damage / 2)));
				details.add(t("detail.charge"));
				yield new Sheet(Effect.DAMAGE, damage, t("value.impact"),
						t(form == SpellForm.LANCE ? "target.ahead_pierce" : "target.ahead"), details);
			}
			case WALL -> {
				int width = wallHalfWidth(power) * 2 + 1;
				int height = wallHeight(power);
				String lasts = seconds(wallTicks(power));
				if (element == Element.FIRE) {
					details.add(t("detail.burns", 5));
					details.add(t("detail.wall_size", width, height, lasts));
					yield new Sheet(Effect.DAMAGE, wallDamage(power), t("value.per_contact"), t("target.front"), details);
				}
				if (element == Element.WIND) {
					details.add(t("detail.wall_size", width, height, seconds(wallTicks(power) / 2)));
					yield new Sheet(Effect.CONTROL, Float.NaN, t("value.pushes"), t("target.front"), details);
				}
				details.add(t("detail.wall_size", width, height, lasts));
				yield new Sheet(Effect.PROTECTION, Float.NaN, t("value.blocks"), t("target.front"), details);
			}
			case RAIN -> {
				details.add(t(element == Element.WIND ? "detail.tornado" : "detail.area", num(rainRadius(power)),
						seconds(rainTicks(power))));
				yield new Sheet(Effect.DAMAGE, rainDamage(power), t("value.per_hit"), t("target.aimed"), details);
			}
			case BURST -> {
				float damage = burstDamage(power);
				details.add(t("detail.hearts", num(damage / 2)));
				details.add(t("detail.radius", num(burstRadius(power))));
				yield new Sheet(Effect.DAMAGE, damage, t("value.burst"),
						t(burstAtTarget(power) ? "target.aimed" : "target.around"), details);
			}
			case HEAL -> {
				if (healRegenSeconds(power) > 0) {
					details.add(t("detail.regen", healRegenSeconds(power)));
				}
				details.add(t("detail.never_hurts"));
				yield new Sheet(Effect.HEAL, healAmount(power), t("value.healed"), t("target.looked_or_self"), details);
			}
			case SHIELD -> {
				details.add(t("detail.duration", seconds(shieldTicks(power))));
				if (power >= 2) {
					details.add(t("detail.resistance"));
				}
				yield new Sheet(Effect.PROTECTION, shieldAbsorption(power), t("value.absorbed"), t("target.self"), details);
			}
			case CLEANSE -> {
				details.add(t("detail.not_a_poison"));
				if (power >= 2) {
					details.add(t("detail.regen", 3));
				}
				yield new Sheet(Effect.PURIFICATION, Float.NaN, t("value.cleansed"), t("target.looked_or_self"), details);
			}
			// Les formes des sorts du roman, qu'on ne crée pas soi-même.
			case MIRE, STORM, BOLT -> new Sheet(form == SpellForm.MIRE ? Effect.CONTROL : Effect.DAMAGE, Float.NaN,
					t("value.special"), t("target.aimed"), details);
		};
	}

	/** Le nombre affiché sur la fiche : une décimale au plus. */
	public static String format(float value) {
		return num(value);
	}
}
