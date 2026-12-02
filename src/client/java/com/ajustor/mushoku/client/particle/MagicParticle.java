package com.ajustor.mushoku.client.particle;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.particle.MagicParticleOptions;
import com.ajustor.mushoku.particle.MkParticles;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.fabricmc.fabric.api.client.particle.v1.FabricSpriteSet;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/**
 * Le rendu des particules magiques. Les lueurs, étincelles, braises, runes, anneaux et éclairs sont
 * dessinés en mélange additif : là où elles se croisent, la lumière s'ajoute et blanchit, comme dans
 * un vrai effet de lumière ; elles brillent dans le noir. La fumée et les éclats, eux, sont opaques
 * et éclairés comme le reste du monde.
 */
public class MagicParticle extends SingleQuadParticle {
	/** Le pipeline des lueurs : mélange additif, sans écrire la profondeur (elles ne se masquent pas entre elles). */
	public static final RenderPipeline GLOW_PIPELINE = RenderPipelines.register(
			RenderPipeline.builder(RenderPipelines.PARTICLE_SNIPPET)
					.withLocation(Mushoku.id("pipeline/glow_particle"))
					.withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
					.withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false))
					.withCull(false)
					.build());
	public static final Layer GLOW_LAYER = new Layer(true, Layer.TRANSLUCENT.textureAtlasLocation(), GLOW_PIPELINE,
			Layer.TRANSLUCENT.oitPipelineSet());

	private static final Quaternionf FLAT = new Quaternionf().rotationX(-Mth.HALF_PI);

	private final Kind kind;
	private final float baseSize;
	private final float r, g, b;
	private final float spin;

	enum Kind {
		GLOW, SPARK, EMBER, SMOKE, RUNE, RING, SHARD, FLARE, SPLASH, RIPPLE
	}

	protected MagicParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd,
			MagicParticleOptions options, Kind kind, FabricSpriteSet sprites) {
		super(level, x, y, z, sprites.get(level.getRandom()));
		this.kind = kind;
		this.xd = xd;
		this.yd = yd;
		this.zd = zd;
		this.lifetime = Math.max(1, options.life() + random.nextInt(Math.max(1, options.life() / 4 + 1)));
		this.gravity = options.gravity();
		this.friction = switch (kind) {
			case SPARK -> 0.9f;
			case SMOKE, RUNE -> 0.94f;
			case SHARD -> 0.98f;
			default -> 0.92f;
		};
		this.hasPhysics = kind == Kind.SHARD || kind == Kind.SPLASH;
		this.baseSize = options.size() * (0.85f + random.nextFloat() * 0.3f);
		this.quadSize = baseSize;
		int c = options.color();
		this.r = (c >> 16 & 255) / 255f;
		this.g = (c >> 8 & 255) / 255f;
		this.b = (c & 255) / 255f;
		this.roll = random.nextFloat() * Mth.TWO_PI;
		this.oRoll = roll;
		this.spin = (random.nextFloat() - 0.5f) * (kind == Kind.SMOKE || kind == Kind.RUNE ? 0.12f : 0.3f);
		setColor(r, g, b);
		update();
	}

	@Override
	public void tick() {
		super.tick();
		oRoll = roll;
		roll += spin;
		if (kind == Kind.EMBER) {
			// Les braises vacillent en montant.
			xd += (random.nextFloat() - 0.5f) * 0.01f;
			zd += (random.nextFloat() - 0.5f) * 0.01f;
		}
		update();
	}

	/**
	 * La vie d'une particule : sa taille, sa couleur et son éclat suivent l'âge. Les lueurs s'éteignent en
	 * s'assombrissant (en mélange additif, le noir n'ajoute rien) plutôt qu'en devenant transparentes, ce
	 * qui garde leurs bords doux jusqu'au bout.
	 */
	private void update() {
		float t = Math.min(1f, (float) age / lifetime);
		float fade;
		float white = 0;
		float cr = r, cg = g, cb = b;
		switch (kind) {
			case GLOW -> {
				quadSize = baseSize * (t < 0.15f ? 0.4f + t / 0.15f * 0.6f : 1f - (t - 0.15f) * 0.7f);
				fade = 1f - t * t;
				white = Math.max(0, 0.45f - t);
			}
			case SPARK -> {
				quadSize = baseSize * (1f - t * 0.6f);
				fade = 1f - t;
				white = Math.max(0, 0.7f - t * 1.2f);
			}
			case EMBER -> {
				quadSize = baseSize * (1f - t * 0.5f);
				fade = t > 0.7f ? (1f - t) / 0.3f : 1f;
				// Du blanc jaune à la couleur, puis vers le sombre.
				float heat = Math.max(0, 1f - t * 2.5f);
				cr = lerp(r, 1f, heat);
				cg = lerp(g, 0.95f, heat);
				cb = lerp(b, 0.7f, heat);
			}
			case SMOKE -> {
				quadSize = baseSize * (0.5f + t * 1.4f);
				float dark = 1f - t * 0.45f;
				setColor(r * dark, g * dark, b * dark);
				setAlpha(0.7f * (t < 0.1f ? 0.3f + t / 0.1f * 0.7f : 1f - (t - 0.1f) / 0.9f * 0.85f));
				return;
			}
			case RUNE -> {
				quadSize = baseSize * (t < 0.2f ? 0.2f + t / 0.2f * 0.8f : 1f);
				fade = t < 0.6f ? 1f : (1f - t) / 0.4f;
				white = Math.max(0, 0.3f - t);
			}
			case RING -> {
				quadSize = baseSize * (0.1f + (1 - (1 - t) * (1 - t)) * 0.9f);
				fade = 1f - t;
			}
			case SPLASH -> {
				quadSize = baseSize * (t < 0.15f ? 0.5f + t / 0.15f * 0.5f : t > 0.75f ? 0.3f + (1f - t) / 0.25f * 0.7f : 1f);
				setColor(r, g, b);
				setAlpha(1f);
				return;
			}
			case RIPPLE -> {
				quadSize = baseSize * (0.15f + (1 - (1 - t) * (1 - t)) * 0.85f);
				setColor(r, g, b);
				setAlpha(0.85f * (1f - t));
				return;
			}
			case SHARD -> {
				quadSize = baseSize * (t > 0.8f ? 0.2f + (1f - t) / 0.2f * 0.8f : 1f);
				setColor(r, g, b);
				setAlpha(1f);
				return;
			}
			default -> {
				quadSize = baseSize * (0.3f + (1 - (1 - t) * (1 - t) * (1 - t)) * 0.9f);
				fade = (1f - t) * (1f - t);
				white = Math.max(0, 0.8f - t * 1.5f);
			}
		}
		setColor(lerp(cr, 1f, white) * fade, lerp(cg, 1f, white) * fade, lerp(cb, 1f, white) * fade);
		setAlpha(1f);
	}

	private static float lerp(float a, float b, float t) {
		return a + (b - a) * Math.min(1, t);
	}

	/** Les particules de matière (fumée, éclats, giclées, rides) : opaques et éclairées comme le monde. */
	private boolean lit() {
		return kind == Kind.SMOKE || kind == Kind.SHARD || kind == Kind.SPLASH || kind == Kind.RIPPLE;
	}

	@Override
	protected Layer getLayer() {
		return lit() ? Layer.TRANSLUCENT : GLOW_LAYER;
	}

	@Override
	protected int getLightCoords(float partialTick) {
		return lit() ? super.getLightCoords(partialTick) : 0xF000F0;
	}

	@Override
	public void extract(QuadParticleRenderState state, Camera camera, float partialTick) {
		if (kind == Kind.RING || kind == Kind.RIPPLE) {
			// Les anneaux restent à plat sur le sol, quel que soit le regard.
			extractRotatedQuad(state, camera, new Quaternionf(FLAT).rotateZ(Mth.lerp(partialTick, oRoll, roll)),
					partialTick);
			return;
		}
		super.extract(state, camera, partialTick);
	}

	// ---- Enregistrement ----------------------------------------------------------------------------

	public static void register() {
		provider(MkParticles.GLOW, Kind.GLOW);
		provider(MkParticles.SPARK, Kind.SPARK);
		provider(MkParticles.EMBER, Kind.EMBER);
		provider(MkParticles.SMOKE, Kind.SMOKE);
		provider(MkParticles.RUNE, Kind.RUNE);
		provider(MkParticles.RING, Kind.RING);
		provider(MkParticles.SHARD, Kind.SHARD);
		provider(MkParticles.FLARE, Kind.FLARE);
		provider(MkParticles.SPLASH, Kind.SPLASH);
		provider(MkParticles.RIPPLE, Kind.RIPPLE);
	}

	private static void provider(ParticleType<MagicParticleOptions> type, Kind kind) {
		ParticleProviderRegistry.getInstance().register(type, (FabricSpriteSet sprites) ->
				(ParticleProvider<MagicParticleOptions>) (options, level, x, y, z, xd, yd, zd, random) ->
						new MagicParticle(level, x, y, z, xd, yd, zd, options, kind, sprites));
	}
}
