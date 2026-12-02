package com.ajustor.mushoku.client.config;

import com.ajustor.mushoku.Mushoku;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Les réglages du client : la voix, le micro, la vitesse de récitation au clavier. */
public final class ClientConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("mushoku-client.json");
	private static ClientConfig instance = new ClientConfig();

	/** Dire les incantations au micro. Sinon, on les récite en tenant la touche. */
	public boolean voice = false;
	/** Le nom du micro à utiliser ; vide : celui du système. */
	public String microphone = "";
	/**
	 * La langue du mod (ses textes, les incantations, la voix) : « auto » suit la langue du jeu
	 * (français pour fr_*, anglais sinon), « fr » ou « en » l'imposent sans toucher au reste du jeu.
	 */
	public String language = "auto";
	/** Vitesse de la récitation au clavier : 1 à voix normale. */
	public float reciteSpeed = 1f;
	/** Les secousses de caméra des grands sorts. */
	public boolean cameraShake = true;

	public static ClientConfig get() {
		return instance;
	}

	public static void load() {
		try {
			if (Files.exists(FILE)) {
				ClientConfig read = GSON.fromJson(Files.readString(FILE), ClientConfig.class);
				if (read != null) {
					instance = read;
				}
			}
		} catch (IOException | RuntimeException e) {
			Mushoku.LOG.warn("Réglages illisibles ({}), valeurs par défaut", FILE, e);
		}
		save();
	}

	public static void save() {
		try {
			Files.writeString(FILE, GSON.toJson(instance));
		} catch (IOException e) {
			Mushoku.LOG.warn("Impossible d'écrire {}", FILE, e);
		}
	}
}
