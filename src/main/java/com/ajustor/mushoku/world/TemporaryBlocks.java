package com.ajustor.mushoku.world;

import com.ajustor.mushoku.magic.SpellVisuals;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Les blocs qu'un sort fait apparaître pour un temps (un mur de terre, un bourbier) : à l'échéance,
 * chacun redevient ce qu'il était, s'il n'a pas changé entre-temps. Au départ du serveur, tout est
 * remis en place.
 */
public final class TemporaryBlocks {
	private static final Map<Key, Entry> BLOCKS = new HashMap<>();

	private record Key(ServerLevel level, BlockPos pos) {
	}

	private record Entry(BlockState original, BlockState placed, long expires) {
	}

	private TemporaryBlocks() {
	}

	/**
	 * Pose {@code state} pour {@code ticks} ticks. Ne remplace que l'air et ce qui se remplace (herbe,
	 * fleurs, neige), ou les blocs que {@code replace} accepte.
	 */
	public static boolean place(ServerLevel level, BlockPos pos, BlockState state, int ticks, boolean onlyReplaceable) {
		BlockState current = level.getBlockState(pos);
		Key key = new Key(level, pos.immutable());
		Entry existing = BLOCKS.get(key);
		BlockState original = existing != null ? existing.original() : current;
		if (existing == null) {
			if (current.hasBlockEntity() || current.getDestroySpeed(level, pos) < 0) {
				return false;
			}
			if (onlyReplaceable && !current.canBeReplaced()) {
				return false;
			}
		}
		level.setBlock(pos, state, Block.UPDATE_ALL);
		BLOCKS.put(key, new Entry(original, state, level.getGameTime() + ticks));
		return true;
	}

	/** Change l'échéance d'un bloc posé : il redeviendra ce qu'il était dans {@code ticks} ticks. */
	public static void expireIn(ServerLevel level, BlockPos pos, int ticks) {
		BLOCKS.computeIfPresent(new Key(level, pos), (k, e) -> new Entry(e.original(), e.placed(), level.getGameTime() + ticks));
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			Iterator<Map.Entry<Key, Entry>> it = BLOCKS.entrySet().iterator();
			while (it.hasNext()) {
				Map.Entry<Key, Entry> e = it.next();
				ServerLevel level = e.getKey().level();
				if (level.getGameTime() >= e.getValue().expires()) {
					restore(level, e.getKey().pos(), e.getValue(), true);
					it.remove();
				}
			}
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			BLOCKS.forEach((key, entry) -> restore(key.level(), key.pos(), entry, false));
			BLOCKS.clear();
		});
	}

	private static void restore(ServerLevel level, BlockPos pos, Entry entry, boolean particles) {
		if (!level.isLoaded(pos) || level.getBlockState(pos) != entry.placed()) {
			return;
		}
		level.setBlock(pos, entry.original(), Block.UPDATE_ALL);
		if (particles) {
			level.sendParticles(SpellVisuals.shard(entry.placed()), pos.getX() + 0.5,
					pos.getY() + 0.5, pos.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0.05);
		}
	}
}
