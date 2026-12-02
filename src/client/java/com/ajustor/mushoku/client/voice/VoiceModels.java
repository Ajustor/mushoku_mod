package com.ajustor.mushoku.client.voice;

import com.ajustor.mushoku.Mushoku;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Les modèles de reconnaissance vocale, un par langue : les petits modèles Vosk (une quarantaine de
 * Mo), téléchargés une fois dans {@code .minecraft/mushoku/voice/<langue>}, à la première demande du
 * joueur. Rien ne part du jeu : la reconnaissance se fait sur l'ordinateur du joueur.
 */
public final class VoiceModels {
	public enum Lang {
		FR("https://alphacephei.com/vosk/models/vosk-model-small-fr-0.22.zip"),
		EN("https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip");

		private final String url;

		Lang(String url) {
			this.url = url;
		}

		public String code() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	/** Où en est un téléchargement : de 0 à 1, ou −1 s'il a échoué. */
	public static volatile float progress = 0;
	public static volatile Lang downloading;

	private VoiceModels() {
	}

	public static Path directory(Lang lang) {
		return FabricLoader.getInstance().getGameDir().resolve("mushoku").resolve("voice").resolve(lang.code());
	}

	/** Le dossier du modèle prêt à servir (celui qui contient {@code am/} et {@code conf/}), s'il est là. */
	public static Optional<Path> installed(Lang lang) {
		Path root = directory(lang);
		if (!Files.isDirectory(root)) {
			return Optional.empty();
		}
		try (Stream<Path> walk = Files.walk(root, 2)) {
			return walk.filter(p -> Files.isDirectory(p.resolve("am")) && Files.isDirectory(p.resolve("conf"))).findFirst();
		} catch (IOException e) {
			return Optional.empty();
		}
	}

	/** Télécharge et décompresse le modèle de cette langue, en arrière-plan. */
	public static CompletableFuture<Path> download(Lang lang) {
		if (downloading != null) {
			return CompletableFuture.failedFuture(new IllegalStateException("download in progress"));
		}
		downloading = lang;
		progress = 0;
		return CompletableFuture.supplyAsync(() -> {
			Path root = directory(lang);
			Path zip = root.resolveSibling(lang.code() + ".zip.part");
			try {
				Files.createDirectories(root);
				HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
						.connectTimeout(Duration.ofSeconds(20)).build();
				HttpResponse<InputStream> response = client.send(HttpRequest.newBuilder(URI.create(lang.url))
						.header("User-Agent", "Mushoku-Minecraft-Mod").build(), HttpResponse.BodyHandlers.ofInputStream());
				if (response.statusCode() != 200) {
					throw new IOException("HTTP " + response.statusCode());
				}
				long total = response.headers().firstValueAsLong("Content-Length").orElse(-1);
				try (InputStream in = response.body(); var out = Files.newOutputStream(zip)) {
					byte[] buffer = new byte[64 * 1024];
					long read = 0;
					int n;
					while ((n = in.read(buffer)) > 0) {
						out.write(buffer, 0, n);
						read += n;
						if (total > 0) {
							progress = 0.9f * read / total;
						}
					}
				}
				unzip(zip, root);
				Files.deleteIfExists(zip);
				progress = 1;
				return installed(lang).orElseThrow(() -> new IOException("model folder not found in archive"));
			} catch (IOException | InterruptedException e) {
				progress = -1;
				Mushoku.LOG.error("Téléchargement du modèle vocal {} impossible", lang, e);
				try {
					Files.deleteIfExists(zip);
				} catch (IOException ignored) {
				}
				throw new RuntimeException(e);
			} finally {
				downloading = null;
			}
		});
	}

	private static void unzip(Path zip, Path target) throws IOException {
		Path root = target.toAbsolutePath().normalize();
		try (ZipInputStream in = new ZipInputStream(Files.newInputStream(zip))) {
			ZipEntry entry;
			while ((entry = in.getNextEntry()) != null) {
				Path out = root.resolve(entry.getName()).normalize();
				// Une archive ne doit rien écrire hors de son dossier.
				if (!out.startsWith(root)) {
					throw new IOException("bad zip entry: " + entry.getName());
				}
				if (entry.isDirectory()) {
					Files.createDirectories(out);
				} else {
					Files.createDirectories(out.getParent());
					Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
				}
			}
		}
	}

	/** Supprime le modèle d'une langue (pour le retélécharger). */
	public static void delete(Lang lang) throws IOException {
		Path root = directory(lang);
		if (Files.exists(root)) {
			try (Stream<Path> walk = Files.walk(root)) {
				for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
					Files.delete(p);
				}
			}
		}
	}
}
