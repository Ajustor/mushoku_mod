package com.ajustor.mushoku.character;

import com.ajustor.mushoku.Mushoku;
import com.mojang.serialization.Codec;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Les personnages du roman qui vivent quelque part dans ce monde. Chacun est unique : il n'apparaît
 * naturellement que s'il n'est pas déjà là, et peut revenir après sa mort.
 */
public class CharacterRoster extends SavedData {
	private static final Codec<CharacterRoster> CODEC = Codec.STRING.listOf()
			.xmap(CharacterRoster::new, roster -> List.copyOf(roster.alive));
	private static final SavedDataType<CharacterRoster> TYPE = new SavedDataType<>(Mushoku.id("characters"),
			CharacterRoster::new, CODEC, null);

	private final Set<String> alive = new HashSet<>();

	public CharacterRoster() {
	}

	private CharacterRoster(List<String> alive) {
		this.alive.addAll(alive);
	}

	public static CharacterRoster get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	public boolean isAlive(NovelCharacter c) {
		return alive.contains(c.id());
	}

	public void setAlive(NovelCharacter c, boolean isAlive) {
		if (isAlive ? alive.add(c.id()) : alive.remove(c.id())) {
			setDirty();
		}
	}
}
