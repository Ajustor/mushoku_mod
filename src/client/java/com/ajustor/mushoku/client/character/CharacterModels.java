package com.ajustor.mushoku.client.character;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.character.NovelCharacter;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Charge les modèles Blockbench exportés par tools/characters.py
 * (assets/mushoku/character_models/&lt;id&gt;.json) en couches de modèle du jeu.
 */
public final class CharacterModels {
	/** Un os du modèle : son nom et le chemin de ses parents depuis la racine, lui compris. */
	public record Bone(String name, List<String> path) {
	}

	private static final Map<NovelCharacter, List<Bone>> BONES = new EnumMap<>(NovelCharacter.class);

	private CharacterModels() {
	}

	public static ModelLayerLocation layer(NovelCharacter c) {
		return new ModelLayerLocation(Mushoku.id(c.id()), "main");
	}

	/** Les os du modèle, dans l'ordre du fichier (les parents avant leurs enfants). */
	public static synchronized List<Bone> bones(NovelCharacter c) {
		return BONES.computeIfAbsent(c, k -> bones(read(k)));
	}

	/** Les os d'un modèle lu, dans l'ordre du fichier. */
	public static List<Bone> bones(JsonObject json) {
		{
			List<Bone> bones = new ArrayList<>();
			Map<String, List<String>> paths = new HashMap<>();
			for (JsonElement e : json.getAsJsonArray("bones")) {
				JsonObject bone = e.getAsJsonObject();
				String name = bone.get("name").getAsString();
				List<String> path = new ArrayList<>();
				String parent = parent(bone);
				if (parent != null) {
					path.addAll(paths.get(parent));
				}
				path.add(name);
				paths.put(name, path);
				bones.add(new Bone(name, List.copyOf(path)));
			}
			return List.copyOf(bones);
		}
	}

	public static LayerDefinition create(NovelCharacter c) {
		return create(read(c));
	}

	/** La couche de modèle du jeu d'un modèle lu. */
	public static LayerDefinition create(JsonObject json) {
		MeshDefinition mesh = new MeshDefinition();
		Map<String, PartDefinition> parts = new HashMap<>();
		for (JsonElement e : json.getAsJsonArray("bones")) {
			JsonObject bone = e.getAsJsonObject();
			String name = bone.get("name").getAsString();
			String parentName = parent(bone);
			PartDefinition parent = parentName != null ? parts.get(parentName) : mesh.getRoot();
			CubeListBuilder cubes = CubeListBuilder.create();
			if (bone.has("cubes")) {
				for (JsonElement ce : bone.getAsJsonArray("cubes")) {
					JsonObject cube = ce.getAsJsonObject();
					float[] uv = floats(cube, "uv");
					float[] origin = floats(cube, "origin");
					float[] size = floats(cube, "size");
					float inflate = cube.has("inflate") ? cube.get("inflate").getAsFloat() : 0;
					boolean mirror = cube.has("mirror") && cube.get("mirror").getAsBoolean();
					cubes.texOffs((int) uv[0], (int) uv[1]).mirror(mirror)
							.addBox(origin[0], origin[1], origin[2], size[0], size[1], size[2], new CubeDeformation(inflate));
				}
			}
			float[] pivot = floats(bone, "pivot");
			float[] rot = bone.has("rotation") ? floats(bone, "rotation") : new float[3];
			parts.put(name, parent.addOrReplaceChild(name, cubes,
					PartPose.offsetAndRotation(pivot[0], pivot[1], pivot[2], rot[0], rot[1], rot[2])));
		}
		JsonArray texture = json.getAsJsonArray("texture");
		return LayerDefinition.create(mesh, texture.get(0).getAsInt(), texture.get(1).getAsInt());
	}

	private static String parent(JsonObject bone) {
		return bone.has("parent") && !bone.get("parent").isJsonNull() ? bone.get("parent").getAsString() : null;
	}

	private static float[] floats(JsonObject object, String key) {
		JsonArray array = object.getAsJsonArray(key);
		float[] values = new float[array.size()];
		for (int i = 0; i < values.length; i++) {
			values[i] = array.get(i).getAsFloat();
		}
		return values;
	}

	private static JsonObject read(NovelCharacter c) {
		return read("/assets/mushoku/character_models/" + c.id() + ".json");
	}

	/** Lit un modèle exporté (ressource du mod). */
	public static JsonObject read(String path) {
		try (InputStream in = CharacterModels.class.getResourceAsStream(path)) {
			if (in == null) {
				throw new IllegalStateException("Modèle de personnage introuvable : " + path);
			}
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
