package com.ajustor.mushoku.world;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.WeatherData;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Le temps qu'un sort impose au ciel : le Cumulonimbus fait gronder l'orage, les grandes eaux font
 * tomber la pluie, les grandes flammes chassent les nuages. Quand plus aucun sort ne tient le ciel,
 * le temps d'avant revient.
 */
public final class MagicWeather {
	public enum Kind {
		CLEAR,
		RAIN,
		THUNDER
	}

	private record Saved(boolean raining, boolean thundering, int rainTime, int thunderTime, int clearTime) {
	}

	private static final class Hold {
		final ServerLevel level;
		final Saved saved;
		Kind kind;
		long until;

		Hold(ServerLevel level, Saved saved) {
			this.level = level;
			this.saved = saved;
		}
	}

	private static final Map<WeatherData, Hold> HOLDS = new IdentityHashMap<>();

	private MagicWeather() {
	}

	/** Impose {@code kind} au ciel pendant au moins {@code ticks} ticks (à rappeler pour prolonger). */
	public static void hold(ServerLevel level, Kind kind, int ticks) {
		if (!level.dimensionType().hasSkyLight()) {
			return;
		}
		WeatherData data = level.getWeatherData();
		Hold hold = HOLDS.computeIfAbsent(data, d -> new Hold(level, new Saved(d.isRaining(), d.isThundering(),
				d.getRainTime(), d.getThunderTime(), d.getClearWeatherTime())));
		// L'orage l'emporte sur la pluie, la pluie sur le ciel clair, tant que le plus fort dure.
		if (hold.kind == null || kind.ordinal() >= hold.kind.ordinal() || level.getGameTime() >= hold.until) {
			hold.kind = kind;
		}
		hold.until = Math.max(hold.until, level.getGameTime() + ticks);
		apply(data, hold.kind);
	}

	private static void apply(WeatherData data, Kind kind) {
		data.setRaining(kind != Kind.CLEAR);
		data.setThundering(kind == Kind.THUNDER);
		data.setRainTime(kind == Kind.CLEAR ? 6000 : 200);
		data.setThunderTime(kind == Kind.THUNDER ? 200 : 6000);
		data.setClearWeatherTime(kind == Kind.CLEAR ? 200 : 0);
		data.setDirty();
	}

	private static void restore(WeatherData data, Saved saved) {
		data.setRaining(saved.raining());
		data.setThundering(saved.thundering());
		data.setRainTime(saved.rainTime());
		data.setThunderTime(saved.thunderTime());
		data.setClearWeatherTime(saved.clearTime());
		data.setDirty();
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> HOLDS.entrySet().removeIf(entry -> {
			Hold hold = entry.getValue();
			if (hold.level.getGameTime() >= hold.until) {
				restore(entry.getKey(), hold.saved);
				return true;
			}
			apply(entry.getKey(), hold.kind);
			return false;
		}));
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			HOLDS.forEach((data, hold) -> restore(data, hold.saved));
			HOLDS.clear();
		});
	}
}
