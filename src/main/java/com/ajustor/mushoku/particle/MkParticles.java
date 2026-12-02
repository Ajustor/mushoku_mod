package com.ajustor.mushoku.particle;

import com.ajustor.mushoku.Mushoku;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;

/**
 * Les particules de la magie, qui remplacent toutes celles du jeu de base : des lueurs qui s'additionnent
 * comme de la vraie lumière, des étincelles, des braises, des runes, des anneaux, une fumée, des éclats
 * de matière, et l'éclair blanc des grands impacts. Chacune a sa texture, sa couleur et sa vie propres.
 */
public final class MkParticles {
	/** Une lueur douce, la brique de base des cercles et des traînées. */
	public static final ParticleType<MagicParticleOptions> GLOW = register("glow");
	/** Une étincelle vive et brève. */
	public static final ParticleType<MagicParticleOptions> SPARK = register("spark");
	/** Une braise qui monte en vacillant, du blanc au rouge puis au noir. */
	public static final ParticleType<MagicParticleOptions> EMBER = register("ember");
	/** Une volute de fumée qui enfle et s'assombrit. */
	public static final ParticleType<MagicParticleOptions> SMOKE = register("smoke");
	/** Un glyphe magique qui flotte et s'éteint. */
	public static final ParticleType<MagicParticleOptions> RUNE = register("rune");
	/** Un anneau à plat qui s'élargit : les ondes de choc. */
	public static final ParticleType<MagicParticleOptions> RING = register("ring");
	/** Un éclat de matière (pierre, glace) qui retombe. */
	public static final ParticleType<MagicParticleOptions> SHARD = register("shard");
	/** Une giclée de liquide épais (boue, eau) qui retombe : opaque, éclairée comme le monde. */
	public static final ParticleType<MagicParticleOptions> SPLASH = register("splash");
	/** Une ride à la surface d'un liquide, qui s'élargit et s'efface. */
	public static final ParticleType<MagicParticleOptions> RIPPLE = register("ripple");
	/** Un éclair aveuglant, en étoile : le cœur d'un impact. */
	public static final ParticleType<MagicParticleOptions> FLARE = register("flare");

	private MkParticles() {
	}

	private static ParticleType<MagicParticleOptions> register(String name) {
		return Registry.register(BuiltInRegistries.PARTICLE_TYPE, Mushoku.id(name),
				FabricParticleTypes.complex(true, MagicParticleOptions::codec, MagicParticleOptions::streamCodec));
	}

	public static void register() {
		// Le chargement de la classe enregistre les types.
	}

	// ---- Fabriques -------------------------------------------------------------------------------

	public static MagicParticleOptions glow(int rgb, float size, int life) {
		return new MagicParticleOptions(GLOW, rgb, size, life, 0);
	}

	public static MagicParticleOptions glow(int rgb, float size, int life, float gravity) {
		return new MagicParticleOptions(GLOW, rgb, size, life, gravity);
	}

	public static MagicParticleOptions spark(int rgb, float size, int life) {
		return new MagicParticleOptions(SPARK, rgb, size, life, 0);
	}

	public static MagicParticleOptions spark(int rgb, float size, int life, float gravity) {
		return new MagicParticleOptions(SPARK, rgb, size, life, gravity);
	}

	public static MagicParticleOptions ember(int rgb, float size, int life) {
		return new MagicParticleOptions(EMBER, rgb, size, life, -0.01f);
	}

	public static MagicParticleOptions smoke(int rgb, float size, int life) {
		return new MagicParticleOptions(SMOKE, rgb, size, life, -0.004f);
	}

	public static MagicParticleOptions rune(int rgb, float size, int life) {
		return new MagicParticleOptions(RUNE, rgb, size, life, -0.004f);
	}

	public static MagicParticleOptions ring(int rgb, float size, int life) {
		return new MagicParticleOptions(RING, rgb, size, life, 0);
	}

	public static MagicParticleOptions shard(int rgb, float size, int life) {
		return new MagicParticleOptions(SHARD, rgb, size, life, 0.04f);
	}

	public static MagicParticleOptions splash(int rgb, float size, int life) {
		return new MagicParticleOptions(SPLASH, rgb, size, life, 0.06f);
	}

	public static MagicParticleOptions ripple(int rgb, float size, int life) {
		return new MagicParticleOptions(RIPPLE, rgb, size, life, 0);
	}

	public static MagicParticleOptions flare(int rgb, float size, int life) {
		return new MagicParticleOptions(FLARE, rgb, size, life, 0);
	}
}
