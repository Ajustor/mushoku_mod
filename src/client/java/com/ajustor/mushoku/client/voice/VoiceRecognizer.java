package com.ajustor.mushoku.client.voice;

import com.ajustor.mushoku.Mushoku;
import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import org.vosk.LibVosk;
import org.vosk.LogLevel;
import org.vosk.Model;
import org.vosk.Recognizer;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.TargetDataLine;
import com.sun.jna.Native;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Écoute le micro et transcrit, hors ligne, avec Vosk. On n'écoute que pendant qu'on incante (la
 * touche tenue) : le reste du temps, le micro est fermé.
 * <p>
 * La reconnaissance est restreinte aux mots de l'incantation attendue (une « grammaire ») : elle ne
 * cherche pas à comprendre n'importe quelle phrase, seulement à suivre celle-là, ce qui la rend
 * bien plus juste, même avec un petit modèle et un micro moyen.
 */
public final class VoiceRecognizer {
	private static final float RATE = 16000f;
	private static final AudioFormat FORMAT = new AudioFormat(RATE, 16, 1, true, false);

	private static Model model;
	private static VoiceModels.Lang modelLang;
	/** La langue dont le modèle se charge en ce moment, en arrière-plan (null sinon). */
	private static VoiceModels.Lang loading;
	private static Thread thread;
	private static volatile boolean listening;
	/** Tout ce qui a été entendu depuis le début de l'écoute. */
	private static volatile String heard = "";
	/** Le volume du micro, de 0 à 1, pour la jauge à l'écran. */
	private static volatile float level;
	private static volatile String error;
	/** Quand ce qu'on entend a changé pour la dernière fois (System.nanoTime). */
	private static volatile long lastChange;

	private VoiceRecognizer() {
	}

	/** Le modèle de cette langue est-il chargé ? Sinon, il commence à se charger en arrière-plan. */
	public static synchronized boolean ready(VoiceModels.Lang lang) {
		if (model != null && modelLang == lang) {
			return true;
		}
		preload(lang);
		return false;
	}

	/** Le modèle de cette langue est-il en train de se charger ? */
	public static synchronized boolean loading(VoiceModels.Lang lang) {
		return loading == lang;
	}

	/**
	 * Charge le modèle de cette langue sur un fil à part : la bibliothèque de Vosk et ses quelques dizaines de Mo de
	 * modèle prennent plusieurs secondes, qui gelaient le jeu au premier sort. Sans effet s'il est déjà chargé, en
	 * cours de chargement, ou pas téléchargé.
	 */
	public static synchronized void preload(VoiceModels.Lang lang) {
		if (model != null && modelLang == lang || loading == lang) {
			return;
		}
		Path path = VoiceModels.installed(lang).orElse(null);
		if (path == null) {
			return;
		}
		loading = lang;
		Thread loader = new Thread(() -> {
			Model loaded = null;
			try {
				LibVosk.setLogLevel(LogLevel.WARNINGS);
				loaded = new Model(toNative(path.toString()));
			} catch (IOException | RuntimeException | UnsatisfiedLinkError e) {
				error = e.getMessage();
				Mushoku.LOG.error("Modèle vocal {} illisible", path, e);
			}
			synchronized (VoiceRecognizer.class) {
				if (loading == lang) {
					loading = null;
				}
				if (loaded != null) {
					// L'ancien modèle n'est fermé que s'il ne sert plus à une écoute en cours.
					if (model != null && !listening) {
						model.close();
					}
					model = loaded;
					modelLang = lang;
				}
			}
		}, "Mushoku voice model");
		loader.setDaemon(true);
		loader.start();
	}

	/** Commence à écouter, pour une incantation faite de ces mots. */
	public static synchronized boolean start(VoiceModels.Lang lang, Collection<String> words, String microphone) {
		stop();
		if (!ready(lang)) {
			return false;
		}
		TargetDataLine line;
		try {
			line = openLine(microphone);
		} catch (LineUnavailableException | IllegalArgumentException e) {
			error = e.getMessage();
			Mushoku.LOG.warn("Micro indisponible", e);
			return false;
		}
		Recognizer recognizer;
		try {
			recognizer = new Recognizer(model, RATE, toNative(grammar(words)));
		} catch (RuntimeException e) {
			line.close();
			error = e.getMessage();
			return false;
		}
		heard = "";
		lastChange = System.nanoTime();
		level = 0;
		error = null;
		listening = true;
		thread = new Thread(() -> listen(line, recognizer), "Mushoku voice");
		thread.setDaemon(true);
		thread.start();
		return true;
	}

	public static synchronized void stop() {
		listening = false;
		if (thread != null) {
			try {
				thread.join(500);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			thread = null;
		}
	}

	public static String heard() {
		return heard;
	}

	/** Depuis combien de millisecondes on n'a rien entendu de nouveau. */
	public static long quietMillis() {
		return (System.nanoTime() - lastChange) / 1_000_000;
	}

	public static float level() {
		return level;
	}

	public static String error() {
		return error;
	}

	public static boolean listening() {
		return listening;
	}

	private static void listen(TargetDataLine line, Recognizer recognizer) {
		byte[] buffer = new byte[4096];
		StringBuilder finals = new StringBuilder();
		try (recognizer; line) {
			line.start();
			while (listening) {
				int n = line.read(buffer, 0, buffer.length);
				if (n <= 0) {
					continue;
				}
				level = rms(buffer, n);
				String now;
				if (recognizer.acceptWaveForm(buffer, n)) {
					finals.append(' ').append(text(fromNative(recognizer.getResult()), "text"));
					now = finals.toString().trim();
				} else {
					now = (finals + " " + text(fromNative(recognizer.getPartialResult()), "partial")).trim();
				}
				if (!now.equals(heard)) {
					heard = now;
					lastChange = System.nanoTime();
				}
			}
			line.stop();
		} catch (RuntimeException e) {
			error = e.getMessage();
			Mushoku.LOG.warn("Écoute interrompue", e);
		} finally {
			listening = false;
			level = 0;
		}
	}

	/**
	 * Vosk lit et écrit de l'UTF-8, mais JNA convertit les chaînes avec l'encodage par défaut du
	 * système (Windows-1252 sous un Windows français) : sans ce détour, chaque mot accentué arrivait
	 * déformé et Vosk l'ignorait (« lumière », « éclatante », « cœur »…). On fabrique donc une chaîne
	 * dont l'encodage par JNA redonne exactement les octets UTF-8 voulus, et l'inverse au retour.
	 */
	static String toNative(String text) {
		Charset charset = nativeCharset();
		return charset.equals(StandardCharsets.UTF_8) ? text : new String(text.getBytes(StandardCharsets.UTF_8), charset);
	}

	static String fromNative(String text) {
		Charset charset = nativeCharset();
		return charset.equals(StandardCharsets.UTF_8) || text == null ? text
				: new String(text.getBytes(charset), StandardCharsets.UTF_8);
	}

	private static Charset nativeCharset() {
		try {
			return Charset.forName(Native.getDefaultStringEncoding());
		} catch (RuntimeException e) {
			return StandardCharsets.UTF_8;
		}
	}

	private static TargetDataLine openLine(String microphone) throws LineUnavailableException {
		DataLine.Info info = new DataLine.Info(TargetDataLine.class, FORMAT);
		TargetDataLine line = null;
		if (microphone != null && !microphone.isBlank()) {
			for (Mixer.Info mixer : AudioSystem.getMixerInfo()) {
				Mixer m = AudioSystem.getMixer(mixer);
				if (mixer.getName().equals(microphone) && m.isLineSupported(info)) {
					line = (TargetDataLine) m.getLine(info);
					break;
				}
			}
		}
		if (line == null) {
			line = (TargetDataLine) AudioSystem.getLine(info);
		}
		line.open(FORMAT, 8192);
		return line;
	}

	/** Les micros de l'ordinateur, par leur nom. */
	public static List<String> microphones() {
		List<String> names = new ArrayList<>();
		DataLine.Info info = new DataLine.Info(TargetDataLine.class, FORMAT);
		for (Mixer.Info mixer : AudioSystem.getMixerInfo()) {
			if (AudioSystem.getMixer(mixer).isLineSupported(info)) {
				names.add(mixer.getName());
			}
		}
		return names;
	}

	/**
	 * Les mots qu'on peut entendre : chaque mot seul (on peut les enchaîner), la phrase entière, et
	 * « [unk] » pour tout le reste (toux, bruit, mots hors sujet).
	 */
	static String grammar(Collection<String> words) {
		Set<String> entries = new LinkedHashSet<>(words);
		entries.add(String.join(" ", words));
		entries.add("[unk]");
		JsonArray array = new JsonArray();
		entries.forEach(array::add);
		return array.toString();
	}

	private static String text(String json, String field) {
		try {
			var element = JsonParser.parseString(json).getAsJsonObject().get(field);
			String text = element == null ? "" : element.getAsString();
			return text.replace("[unk]", "").trim();
		} catch (RuntimeException e) {
			return "";
		}
	}

	private static float rms(byte[] buffer, int n) {
		double sum = 0;
		for (int i = 0; i + 1 < n; i += 2) {
			int sample = (short) ((buffer[i + 1] << 8) | (buffer[i] & 0xFF));
			sum += (double) sample * sample;
		}
		double rms = Math.sqrt(sum / Math.max(1, n / 2)) / 32768.0;
		return (float) Math.min(1, rms * 6);
	}
}
