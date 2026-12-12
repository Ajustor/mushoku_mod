package com.ajustor.mushoku.magic;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/**
 * Le mana : il revient seul avec le temps, et la réserve grandit à force d'être vidée. C'est
 * l'entraînement de Rudeus enfant : épuiser son mana chaque jour, et le voir grandir. La croissance
 * ralentit à mesure que la réserve s'éloigne de celle de naissance, sans jamais s'arrêter tout à fait.
 */
public final class Mana {
	/** Toutes les combien de ticks le mana revient (et se synchronise). */
	private static final int PERIOD = 10;
	/** Part de la réserve qui revient par seconde. */
	private static final float REGEN_PER_SECOND = 0.02f;
	/** Mana gagné en réserve par point dépensé, au début. */
	private static final float GROWTH = 0.03f;
	/** Sous cette part de la réserve, le mage est épuisé. */
	public static final float EXHAUSTION = 0.05f;
	/** La réserve ne dépasse pas tant de fois celle de naissance. */
	public static final float MAX_GROWTH = 60f;

	private Mana() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % PERIOD != 0) {
				return;
			}
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				MagicData data = MagicState.get(player);
				// Le vent qui porte le mage boit son mana : il ne revient pas pendant le vol.
				if (data.mana() < data.maxMana() && player.isAlive() && !ElementalMovement.windFlying(player)) {
					float regen = data.maxMana() * REGEN_PER_SECOND * data.race().regen() * PERIOD / 20f;
					// Au repos (accroupi, ou couché), le mana revient deux fois plus vite.
					if (player.isCrouching() || player.isSleeping()) {
						regen *= 2;
					}
					MagicState.set(player, data.withMana(data.mana() + Math.max(0.1f, regen)));
				}
			}
		});
	}

	/** Le joueur a-t-il assez de mana pour ce coût ? */
	public static boolean has(ServerPlayer player, float cost) {
		return player.isCreative() || MagicState.get(player).mana() >= cost;
	}

	/**
	 * Dépense du mana : la réserve grandit d'autant, et davantage si le mage se vide presque
	 * entièrement. En dessous de 5 %, le corps proteste (nausée, lenteur).
	 */
	public static void spend(ServerPlayer player, float cost) {
		MagicData data = MagicState.get(player);
		if (player.isCreative()) {
			return;
		}
		float base = data.race().baseMana();
		float ratio = data.maxMana() / base;
		float growth = cost * GROWTH / (1 + (ratio - 1) * 0.35f);
		float left = data.mana() - cost;
		if (left < data.maxMana() * EXHAUSTION) {
			// Se vider fait grandir la réserve plus que tout le reste.
			growth += base * 0.01f;
			player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 120, 0, false, false, true));
			player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 1, false, false, true));
			player.sendOverlayMessage(Component.translatable("mana.mushoku.exhausted"));
		}
		float newMax = Math.min(base * MAX_GROWTH, data.maxMana() + growth);
		MagicState.set(player, data.withMana(left).withMaxMana(newMax));
	}
}
