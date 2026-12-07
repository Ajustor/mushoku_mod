package com.ajustor.mushoku.client.monster;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.client.character.CharacterModels;
import com.ajustor.mushoku.monster.Beast;
import com.google.gson.JsonObject;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.LayerDefinition;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Les modèles des monstres, exportés par tools/monsters.py (assets/mushoku/monster_models/&lt;id&gt;.json). */
public final class MonsterModels {
	private static final Map<Beast, JsonObject> JSON = new EnumMap<>(Beast.class);

	private MonsterModels() {
	}

	private static synchronized JsonObject json(Beast b) {
		return JSON.computeIfAbsent(b, k -> CharacterModels.read("/assets/mushoku/monster_models/" + k.id() + ".json"));
	}

	public static ModelLayerLocation layer(Beast b) {
		return new ModelLayerLocation(Mushoku.id(b.id()), "main");
	}

	public static LayerDefinition create(Beast b) {
		return CharacterModels.create(json(b));
	}

	public static List<CharacterModels.Bone> bones(Beast b) {
		return CharacterModels.bones(json(b));
	}
}
