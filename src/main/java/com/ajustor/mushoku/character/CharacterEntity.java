package com.ajustor.mushoku.character;

import com.ajustor.mushoku.entity.SpellProjectile;
import com.ajustor.mushoku.magic.Element;
import com.ajustor.mushoku.magic.Fx;
import com.ajustor.mushoku.magic.MagicData;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.magic.Spell;
import com.ajustor.mushoku.magic.SpellForm;
import com.ajustor.mushoku.particle.MkParticles;
import com.ajustor.mushoku.world.BlockFx;
import com.ajustor.mushoku.registry.MkItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.BossEvent;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import com.ajustor.mushoku.magic.DemonEye;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Un personnage du roman. Il parle quand on lui parle ; un maître enseigne son programme de sorts ; un
 * compagnon se recrute en s'accroupissant, suit le joueur, défend ce qu'il attaque et ce qui l'attaque.
 * Les mages se battent à distance avec leurs vrais sorts, les guerriers au corps à corps. Un boss (Orsted,
 * Badigadi, Perugius) est neutre jusqu'à ce qu'on le frappe ; il a sa barre de vie, et passe à moitié de sa vie
 * dans une seconde phase, plus rapide et plus forte, où il lance aussi des sorts.
 */
public class CharacterEntity extends PathfinderMob implements RangedAttackMob, Merchant {
	private static final Map<EntityType<?>, NovelCharacter> BY_TYPE = new HashMap<>();
	/** Le temps qui reste à la pose d'incantation : le client lève les bras tant qu'il est positif. */
	private static final EntityDataAccessor<Integer> CASTING = SynchedEntityData.defineId(CharacterEntity.class, EntityDataSerializers.INT);
	/** Le compagnon reste-t-il sur place ? */
	private static final EntityDataAccessor<Boolean> WAITING = SynchedEntityData.defineId(CharacterEntity.class, EntityDataSerializers.BOOLEAN);
	/** L'avancement du mage dans son programme de sorts : les maîtres enseignent un sort après l'autre. */
	private static final float MASTERY_TO_ADVANCE = 20f;
	/** Les élèves qui ont déjà reçu leur baguette de fin d'apprentissage. */
	private final Set<UUID> graduates = new HashSet<>();
	/** La distance à laquelle on voit la barre de vie d'un boss. */
	private static final double BOSS_BAR_RANGE = 32;

	private UUID owner;
	/** Le lien avec celui qui l'a recruté (0 à {@link #MAX_BOND}) : il grandit en voyageant et en combattant ensemble. */
	private int bond;
	public static final int MAX_BOND = 100;
	/** Une minute de voyage côte à côte : un point de lien. */
	private static final int BOND_TICKS = 1200;
	/** Un ennemi vaincu ensemble : deux points. */
	private static final int BOND_PER_KILL = 2;
	private static final double BOND_RANGE = 24;
	/** Une discussion par jour avec son maître : deux points. */
	private static final int BOND_PER_TALK = 2;
	/** Un cadeau : deux points, cinq pour celui qu'il préfère ; trois cadeaux par jour au plus. */
	private static final int BOND_PER_GIFT = 2;
	private static final int BOND_PER_FAVORITE = 5;
	private static final int GIFTS_PER_DAY = 3;
	/** Le jour de la dernière discussion, celui des derniers cadeaux, et combien ce jour-là. */
	private long talkDay = -1;
	private long giftDay = -1;
	private int giftsToday;
	/** Sa maison : le lit où il rentre dormir la nuit quand on l'a laissé attendre (null sans maison). */
	private GlobalPos home;
	/** Au-delà, il ne rentre pas : on l'a laissé attendre trop loin de chez lui. */
	private static final double HOME_RANGE = 96;
	/** Créé avec les autres buts (appelés par le constructeur de Mob, avant les champs). */
	private GoHomeGoal goHome;
	private int spellIndex;
	/** La barre de vie d'un boss (null pour les autres). */
	private ServerBossEvent bossBar;
	/** Le boss est-il passé dans sa seconde phase ? */
	private boolean enraged;
	private int spellCooldown;
	/** Le joueur qui commerce avec lui en ce moment, et ce qu'il vend (créé au premier échange). */
	private Player tradingPlayer;
	private MerchantOffers offers;
	/** Le dernier jour où ses stocks ont été refaits. */
	private long restockDay = -1;
	/** Badigadi, immortel, s'est-il déjà relevé une fois ? */
	private boolean revived;
	/** Inscrit dans le registre des personnages du monde ? */
	private boolean rostered;

	public CharacterEntity(EntityType<? extends CharacterEntity> type, Level level) {
		super(type, level);
		NovelCharacter c = character();
		if (c == null || c.unique()) {
			setPersistenceRequired();
		}
		if (c != null && c.is(NovelCharacter.Role.BOSS)) {
			bossBar = new ServerBossEvent(UUID.randomUUID(), getDisplayName(), c.bossColor(), BossEvent.BossBarOverlay.NOTCHED_10);
			xpReward = 250;
		}
	}

	public static void bind(EntityType<?> type, NovelCharacter character) {
		BY_TYPE.put(type, character);
	}

	public NovelCharacter character() {
		return BY_TYPE.get(getType());
	}

	public static AttributeSupplier.Builder attributes(NovelCharacter c) {
		return Mob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, c.health())
				.add(Attributes.ATTACK_DAMAGE, c.attack())
				.add(Attributes.MOVEMENT_SPEED, c.style() == NovelCharacter.Style.WARRIOR ? 0.33 : 0.3)
				.add(Attributes.FOLLOW_RANGE, 32)
				.add(Attributes.ARMOR, c.is(NovelCharacter.Role.BOSS) ? 12 : c.style() == NovelCharacter.Style.WARRIOR ? 6 : 2)
				.add(Attributes.KNOCKBACK_RESISTANCE, c.is(NovelCharacter.Role.BOSS) ? 0.8 : 0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(CASTING, 0);
		builder.define(WAITING, false);
	}

	@Override
	protected void registerGoals() {
		NovelCharacter c = character();
		goalSelector.addGoal(0, new FloatGoal(this));
		goHome = new GoHomeGoal();
		goalSelector.addGoal(1, goHome);
		if (c == null || c.style() == NovelCharacter.Style.MAGE) {
			goalSelector.addGoal(2, new RangedAttackGoal(this, 1.0, 30, 50, 14f));
		} else {
			goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2, true));
		}
		goalSelector.addGoal(3, new FollowOwnerGoal());
		goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.7) {
			@Override
			public boolean canUse() {
				return !hasOwner() && super.canUse();
			}
		});
		goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8f));
		goalSelector.addGoal(7, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new DefendOwnerGoal());
		targetSelector.addGoal(2, new HurtByTargetGoal(this, Player.class) {
			@Override
			public boolean canUse() {
				// Un compagnon ne se retourne pas contre son maître s'il le touche par mégarde.
				return super.canUse() && !(getLastHurtByMob() instanceof Player p && p.getUUID().equals(owner));
			}
		});
		if (c != null && c.is(NovelCharacter.Role.MONSTER)) {
			targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Player.class, true));
		}
		if (c == null || c.is(NovelCharacter.Role.COMPANION) || c.is(NovelCharacter.Role.BOSS) || c.is(NovelCharacter.Role.MASTER)) {
			// Les simples habitants (Norn, Kishirika...) ne vont pas chercher les monstres.
			targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Mob.class, true, (target, level) -> target instanceof Enemy
					&& !(target instanceof net.minecraft.world.entity.monster.Vex vex && vex.getOwner() == this)));
		}
	}

	// ---- Parler, enseigner, recruter ---------------------------------------------------------

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND) {
			return InteractionResult.PASS;
		}
		// Les objets de Hearthborn (bouquet, bague...) parlent d'eux-mêmes : on ne répond pas à leur place.
		if (com.ajustor.mushoku.compat.hearthborn.HearthbornCompat.isHearthbornItem(player.getItemInHand(hand))
				&& character().is(NovelCharacter.Role.COMPANION)) {
			return InteractionResult.PASS;
		}
		if (!(player instanceof ServerPlayer sp)) {
			return InteractionResult.SUCCESS;
		}
		NovelCharacter c = character();
		if (c.is(NovelCharacter.Role.MONSTER)) {
			return InteractionResult.PASS;
		}
		getLookControl().setLookAt(player);
		// Les quêtes racontées d'abord : rendre une étape prend le clic ; proposer ou rappeler une quête
		// n'est qu'une réplique, et le personnage enseigne ou commerce ensuite comme d'habitude.
		boolean spoke = false;
		if (!player.isShiftKeyDown()) {
			if (isSleeping()) {
				sp.sendOverlayMessage(Component.translatable("companion.mushoku.asleep", getDisplayName()));
				return InteractionResult.SUCCESS;
			}
			if (com.ajustor.mushoku.story.StoryQuests.turnIn(sp, this, c)) {
				return InteractionResult.SUCCESS;
			}
			if (isOwnedBy(sp)) {
				ItemStack held = player.getItemInHand(hand);
				if (Gifts.giftable(c, held)) {
					receiveGift(sp, c, held);
					return InteractionResult.SUCCESS;
				}
				chat(sp);
			}
			spoke = com.ajustor.mushoku.story.StoryQuests.talk(sp, this, c);
		}
		if (player.isShiftKeyDown() && c.is(NovelCharacter.Role.COMPANION)) {
			companion(sp, c);
		} else if (player.isShiftKeyDown() && c == NovelCharacter.KISHIRIKA) {
			giveDemonEye(sp);
		} else if (!c.swords().isEmpty() && com.ajustor.mushoku.sword.SwordArts.holdsSword(player) && teachSword(sp, c)) {
			return InteractionResult.SUCCESS;
		} else if (c.is(NovelCharacter.Role.MASTER) && teach(sp, c)) {
			return InteractionResult.SUCCESS;
		} else if (c == NovelCharacter.GUILD_RECEPTIONIST && getTarget() == null) {
			// La réceptionniste tient le registre de la guilde : inscription, puis les quêtes du jour.
			if (!spoke) {
				say(sp, c.key("line." + random.nextInt(NovelCharacter.LINES)));
			}
			com.ajustor.mushoku.guild.Guild.open(sp);
		} else if (c.is(NovelCharacter.Role.VILLAGER) && getTarget() == null && tradingPlayer == null && !getOffers().isEmpty()) {
			if (!spoke) {
				say(sp, c.key("line." + random.nextInt(NovelCharacter.LINES)));
			}
			setTradingPlayer(player);
			openTradingScreen(player, getDisplayName(), 0);
		} else if (!spoke) {
			say(sp, c.key("line." + random.nextInt(NovelCharacter.LINES)));
		}
		return InteractionResult.SUCCESS;
	}

	private void companion(ServerPlayer player, NovelCharacter c) {
		if (owner == null) {
			owner = player.getUUID();
			bond = 0;
			entityData.set(WAITING, false);
			com.ajustor.mushoku.compat.hearthborn.HearthbornCompat.recruited(this);
			say(player, c.key("recruit"));
			level().playSound(null, blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.6f, 1.4f);
		} else if (owner.equals(player.getUUID())) {
			boolean wait = !entityData.get(WAITING);
			entityData.set(WAITING, wait);
			getNavigation().stop();
			say(player, c.key(wait ? "wait" : "follow"));
			player.sendOverlayMessage(Component.translatable("companion.mushoku.bond", getDisplayName(), bond, MAX_BOND));
		} else {
			say(player, c.key("taken"));
		}
	}

	/** Une discussion avec son maître : le lien grandit, une fois par jour. */
	private void chat(ServerPlayer player) {
		long day = level().getOverworldClockTime() / 24000;
		if (talkDay != day) {
			talkDay = day;
			addBond(BOND_PER_TALK);
			player.sendOverlayMessage(Component.translatable("companion.mushoku.talked", getDisplayName(), bond, MAX_BOND));
		}
	}

	/** Un cadeau de son maître : le lien grandit, davantage pour celui qu'il préfère ; trois par jour. */
	private void receiveGift(ServerPlayer player, NovelCharacter c, ItemStack gift) {
		long day = level().getOverworldClockTime() / 24000;
		if (giftDay != day) {
			giftDay = day;
			giftsToday = 0;
		}
		if (giftsToday >= GIFTS_PER_DAY) {
			say(player, "companion.mushoku.gift.enough");
			return;
		}
		giftsToday++;
		boolean loved = Gifts.favorite(c, gift);
		gift.consume(1, player);
		addBond(loved ? BOND_PER_FAVORITE : BOND_PER_GIFT);
		say(player, loved ? "companion.mushoku.gift.loved" : "companion.mushoku.gift.liked");
		player.sendOverlayMessage(Component.translatable("companion.mushoku.bond", getDisplayName(), bond, MAX_BOND));
		if (level() instanceof ServerLevel level) {
			level.sendParticles(ParticleTypes.HEART, getX(), getEyeY() + 0.4, getZ(), loved ? 5 : 2, 0.3, 0.2, 0.3, 0);
			level.playSound(null, blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.7f, loved ? 1.3f : 1f);
		}
	}

	/** Kishirika offre l'œil démoniaque de prévoyance, comme à Rudeus dans le roman : une fois, pour toujours. */
	private void giveDemonEye(ServerPlayer player) {
		if (DemonEye.has(player)) {
			say(player, character().key("eye_wait"));
			return;
		}
		DemonEye.give(player);
		say(player, character().key("eye"));
		startCasting(30);
		if (level() instanceof ServerLevel level) {
			level.sendParticles(MkParticles.glow(0x8A5CFF, 0.3f, 20), true, true, player.getX(), player.getEyeY(), player.getZ(),
					30, 0.3, 0.3, 0.3, 0.05);
			level.playSound(null, player.blockPosition(), SoundEvents.ENDER_EYE_LAUNCH, SoundSource.NEUTRAL, 1f, 0.7f);
		}
	}

	// ---- Commercer ---------------------------------------------------------------------------

	@Override
	public void setTradingPlayer(Player player) {
		tradingPlayer = player;
		if (player != null) {
			getNavigation().stop();
		}
	}

	@Override
	public Player getTradingPlayer() {
		return tradingPlayer;
	}

	@Override
	public MerchantOffers getOffers() {
		if (offers == null) {
			offers = CharacterTrades.create(character(), getRandom());
		}
		return offers;
	}

	@Override
	public void overrideOffers(MerchantOffers offers) {
		this.offers = offers;
	}

	@Override
	public void notifyTrade(MerchantOffer offer) {
		offer.increaseUses();
		if (offer.shouldRewardExp() && level() instanceof ServerLevel level) {
			ExperienceOrb.award(level, position().add(0, 0.5, 0), offer.getXp());
		}
	}

	@Override
	public void notifyTradeUpdated(ItemStack stack) {
	}

	@Override
	public int getVillagerXp() {
		return 0;
	}

	@Override
	public void overrideXp(int xp) {
	}

	@Override
	public boolean showProgressBar() {
		return false;
	}

	@Override
	public SoundEvent getNotifyTradeSound() {
		return SoundEvents.VILLAGER_YES;
	}

	@Override
	public boolean isClientSide() {
		return level().isClientSide();
	}

	@Override
	public boolean stillValid(Player player) {
		return tradingPlayer == player && isAlive() && distanceToSqr(player) < 64;
	}

	/** Chaque jour, les stocks sont refaits. */
	private void restock() {
		long day = level().getOverworldClockTime() / 24000;
		if (offers != null && day != restockDay) {
			restockDay = day;
			offers.forEach(MerchantOffer::resetUses);
		}
	}

	/** Le maître enseigne le prochain sort du programme, si l'élève maîtrise assez le précédent. */
	private boolean teach(ServerPlayer player, NovelCharacter c) {
		MagicData data = MagicState.get(player);
		Spell previous = null;
		for (Spell spell : c.curriculum()) {
			if (data.spell(spell.id()).isEmpty()) {
				if (previous != null && data.mastery(previous.id()) < MASTERY_TO_ADVANCE) {
					say(player, Component.translatable(c.key("practice"), Component.translatable("spell.mushoku." + previous.id())));
					return true;
				}
				MagicState.set(player, data.learn(spell.id()));
				say(player, Component.translatable(c.key("teach"), Component.translatable("spell.mushoku." + spell.id())));
				com.ajustor.mushoku.registry.MkAdvancements.award(player, "student");
				// Le maître donne aussi la théorie : l'introduction, puis le traité de l'école du sort.
				gift(player, com.ajustor.mushoku.magic.Theory.INTRODUCTION);
				gift(player, com.ajustor.mushoku.magic.Theory.of(spell.element()));
				if (spell.element().attack()) {
					gift(player, com.ajustor.mushoku.magic.Theory.FORMS);
				}
				level().playSound(null, blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.NEUTRAL, 1f, 1.2f);
				startCasting(30);
				return true;
			}
			previous = spell;
		}
		// Programme fini : comme Roxy avec Rudeus, le maître offre une baguette à son élève, une seule fois.
		if (previous != null && data.mastery(previous.id()) >= MASTERY_TO_ADVANCE && graduates.add(player.getUUID())) {
			say(player, c.key("graduate"));
			com.ajustor.mushoku.registry.MkAdvancements.award(player, "graduate");
			gift(player, com.ajustor.mushoku.magic.Theory.AMPLIFICATION);
			// Zenith, guérisseuse, offre son bâton de soin ; les professeurs, la baguette de l'université de Ranoa ;
			// les autres maîtres, la baguette de fin d'apprentissage.
			net.minecraft.world.item.Item gift = c == NovelCharacter.ZENITH ? MkItems.HEALER_STAFF
					: c.professor() ? MkItems.RANOA_WAND : MkItems.GRADUATION_WAND;
			if (!player.getInventory().add(new ItemStack(gift))) {
				spawnAtLocation((ServerLevel) level(), new ItemStack(gift));
			}
			level().playSound(null, blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 1f, 1f);
			return true;
		}
		return false;
	}

	/**
	 * Le maître d'épée enseigne la technique suivante de son programme à qui vient l'épée à la main. Une
	 * technique avancée demande d'avoir assez pratiqué la technique de base de son style.
	 */
	private boolean teachSword(ServerPlayer player, NovelCharacter c) {
		com.ajustor.mushoku.sword.SwordData data = com.ajustor.mushoku.sword.SwordArts.get(player);
		java.util.List<com.ajustor.mushoku.sword.Technique> left = com.ajustor.mushoku.sword.SwordArts.remaining(data, c.swords());
		if (left.isEmpty()) {
			say(player, Component.translatable("sword.mushoku.master.done"));
			return true;
		}
		for (com.ajustor.mushoku.sword.Technique t : left) {
			if (com.ajustor.mushoku.sword.SwordArts.missingPrerequisite(data, t).isEmpty()) {
				com.ajustor.mushoku.sword.SwordArts.set(player, data.learn(t));
				com.ajustor.mushoku.registry.MkAdvancements.award(player, "swordsman");
				say(player, Component.translatable("sword.mushoku.master.teach", t.displayName(), t.style().displayName()));
				level().playSound(null, blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.NEUTRAL, 1f, 1f);
				return true;
			}
		}
		com.ajustor.mushoku.sword.Technique base = left.getFirst().prerequisite().orElse(left.getFirst());
		say(player, Component.translatable("sword.mushoku.master.practice", base.displayName()));
		return true;
	}

	/** Offre un traité à l'élève, s'il ne l'a ni étudié ni sur lui. */
	private void gift(ServerPlayer player, com.ajustor.mushoku.magic.Theory theory) {
		net.minecraft.world.item.Item book = MkItems.THEORY_BOOKS.get(theory);
		if (com.ajustor.mushoku.magic.Theory.known(player).contains(theory.id()) || player.getInventory().countItem(book) > 0) {
			return;
		}
		say(player, Component.translatable("theory.mushoku.gift", theory.title()));
		if (!player.getInventory().add(new ItemStack(book))) {
			spawnAtLocation((ServerLevel) level(), new ItemStack(book));
		}
	}

	private void say(ServerPlayer player, String key) {
		say(player, Component.translatable(key));
	}

	private void say(ServerPlayer player, Component line) {
		player.sendSystemMessage(Component.translatable("character.mushoku.says", getDisplayName(), line));
	}

	/** Le lien avec son maître, de 0 à {@link #MAX_BOND} (0 sans maître). */
	public int bond() {
		return owner == null ? 0 : bond;
	}

	public void addBond(int amount) {
		bond = Math.clamp(bond + amount, 0, MAX_BOND);
	}

	/** Son maître est là, à portée : le voyage et les combats comptent. */
	private boolean withOwner() {
		return owner().filter(p -> p.isAlive() && p.distanceToSqr(this) < BOND_RANGE * BOND_RANGE).isPresent();
	}

	@Override
	public boolean killedEntity(ServerLevel level, LivingEntity entity, net.minecraft.world.damagesource.DamageSource source) {
		if (entity instanceof net.minecraft.world.entity.monster.Enemy && withOwner()) {
			addBond(BOND_PER_KILL);
		}
		return super.killedEntity(level, entity, source);
	}

	public boolean hasOwner() {
		return owner != null;
	}

	public boolean isOwnedBy(Player player) {
		return owner != null && owner.equals(player.getUUID());
	}

	/** Sa maison : le lit où il dort. */
	public Optional<GlobalPos> home() {
		return Optional.ofNullable(home);
	}

	public void setHome(GlobalPos home) {
		this.home = home;
		if (home == null && isSleeping()) {
			stopSleeping();
		}
	}

	public Optional<Player> owner() {
		return owner == null ? Optional.empty() : Optional.ofNullable(level().getPlayerByUUID(owner));
	}

	@Override
	public boolean shouldShowName() {
		return character().unique() || hasCustomName();
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		// Seules les brutes disparaissent loin des joueurs, comme les monstres.
		return character().is(NovelCharacter.Role.MONSTER) && owner == null;
	}

	// ---- Combattre ---------------------------------------------------------------------------

	@Override
	public void performRangedAttack(LivingEntity target, float power) {
		NovelCharacter c = character();
		if (c.combatSpells().isEmpty() || !(level() instanceof ServerLevel level)) {
			return;
		}
		Spell spell = c.combatSpells().get(spellIndex++ % c.combatSpells().size());
		Element element = spell.element();
		boolean lance = spell.form() == SpellForm.LANCE;
		float strength = spell.power() * 1.5f;
		SpellProjectile shot = new SpellProjectile(level, this, element, spell.form(), strength, (float) c.attack() + spell.power() * 2.5f);
		Vec3 to = target.getBoundingBox().getCenter().subtract(shot.position());
		shot.shoot(to.x, to.y + to.horizontalDistance() * 0.05, to.z, lance ? 2.6f : 1.6f, 2f);
		level.addFreshEntity(shot);
		BlockFx.body(level, shot, element, lance, strength, shot.getDeltaMovement());
		if (element == Element.FIRE && !lance) {
			Fx.fireball(level, shot, 0.6);
		} else if (element == Element.WIND) {
			Fx.blade(level, shot, 1.2, 0xE8F4FF);
		}
		startCasting(12);
		level.sendParticles(MkParticles.glow(element.color(), 0.25f, 14), true, true, getX(), getEyeY(), getZ(), 12, 0.4, 0.4, 0.4, 0.05);
		level.playSound(null, blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 0.8f, 1.4f);
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, net.minecraft.world.entity.Entity target) {
		return super.doHurtTarget(level, target);
	}

	// ---- Les boss ----------------------------------------------------------------------------

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (tradingPlayer != null) {
			if (!stillValid(tradingPlayer) || !(tradingPlayer.containerMenu instanceof MerchantMenu)) {
				setTradingPlayer(null);
			} else {
				getNavigation().stop();
				getLookControl().setLookAt(tradingPlayer);
			}
		}
		if (tickCount % 200 == 0) {
			restock();
		}
		// Rechargé endormi, ou réveillé par le jour : il se lève.
		if (isSleeping() && (goHome == null || !goHome.wanted())) {
			stopSleeping();
		}
		if (bossBar == null) {
			return;
		}
		bossBar.setProgress(getHealth() / getMaxHealth());
		if (tickCount % 10 == 0) {
			// La barre ne s'affiche qu'aux joueurs proches, ou à celui qu'il combat.
			for (ServerPlayer p : level.players()) {
				boolean near = p.distanceToSqr(this) < BOSS_BAR_RANGE * BOSS_BAR_RANGE || p == getTarget();
				if (near && hasLineOfSight(p) || near && bossBar.getPlayers().contains(p)) {
					bossBar.addPlayer(p);
				} else {
					bossBar.removePlayer(p);
				}
			}
		}
		LivingEntity target = getTarget();
		if (target == null) {
			// Sans adversaire, il reprend des forces : on ne l'use pas en revenant plus tard.
			if (tickCount % 10 == 0 && getHealth() < getMaxHealth()) {
				heal(1);
			}
			return;
		}
		if (!enraged && getHealth() <= getMaxHealth() / 2) {
			enrage(level);
		}
		NovelCharacter c = character();
		CharacterPowers.bossTick(this, level, c, target);
		// Un guerrier boss lance aussi des sorts sur une cible éloignée, plus souvent dans sa seconde phase.
		if (c.style() == NovelCharacter.Style.WARRIOR && !c.combatSpells().isEmpty() && --spellCooldown <= 0
				&& distanceToSqr(target) > 36 && hasLineOfSight(target)) {
			performRangedAttack(target, 1);
			spellCooldown = enraged ? 50 : 100;
		}
	}

	/** La seconde phase : il le dit, une onde de choc repousse tout le monde, il devient plus rapide et plus fort. */
	private void enrage(ServerLevel level) {
		enraged = true;
		NovelCharacter c = character();
		bossBar.setColor(BossEvent.BossBarColor.RED);
		bossBar.setDarkenScreen(true);
		addEffect(new MobEffectInstance(MobEffects.SPEED, Integer.MAX_VALUE, 1));
		addEffect(new MobEffectInstance(MobEffects.STRENGTH, Integer.MAX_VALUE, 1));
		addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 100, 4));
		startCasting(30);
		for (ServerPlayer p : bossBar.getPlayers()) {
			say(p, c.key("rage"));
		}
		for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(6), e -> e != this)) {
			Vec3 push = near.position().subtract(position()).normalize().scale(1.6);
			near.push(push.x, 0.6, push.z);
			near.needsSync = true;
		}
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY() + 1, getZ(), 1, 0, 0, 0, 0);
		level.sendParticles(MkParticles.glow(0xFFE0A0, 0.4f, 30), true, true, getX(), getY() + 1, getZ(), 80, 1.5, 1, 1.5, 0.3);
		level.playSound(null, blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 1.5f, 1.2f);
		Fx.shockwave(level, position(), 7, 0xFFE8B0, 20);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (!revived && bossBar != null && character() == NovelCharacter.BADIGADI && amount >= getHealth()
				&& !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			// Badigadi est immortel : la première fois qu'on l'abat, il se relève en riant.
			revived = true;
			CharacterPowers.revive(this, level);
			shout("revive");
			return false;
		}
		return super.hurtServer(level, source, amount);
	}

	/** Le boss parle à tous ceux qui voient sa barre de vie. */
	void shout(String key) {
		if (bossBar != null) {
			for (ServerPlayer p : bossBar.getPlayers()) {
				say(p, character().key(key));
			}
		}
	}

	boolean isEnraged() {
		return enraged;
	}

	@Override
	public void stopSeenByPlayer(ServerPlayer player) {
		super.stopSeenByPlayer(player);
		if (bossBar != null) {
			bossBar.removePlayer(player);
		}
	}

	@Override
	public void die(DamageSource source) {
		if (character().unique() && level() instanceof ServerLevel level) {
			CharacterRoster.get(level.getServer()).setAlive(character(), false);
		}
		if (tradingPlayer != null) {
			if (tradingPlayer instanceof ServerPlayer sp) {
				sp.closeContainer();
			}
			setTradingPlayer(null);
		}
		if (bossBar != null && level() instanceof ServerLevel) {
			for (ServerPlayer p : bossBar.getPlayers()) {
				say(p, character().key("defeat"));
			}
		}
		super.die(source);
	}

	/** La pose d'incantation (ou d'attaque) que le client joue pendant {@code ticks}. */
	public void startCasting(int ticks) {
		entityData.set(CASTING, ticks);
	}

	/** Combien de ticks de pose d'incantation il reste (lu par le client pour l'animation). */
	public int castingTicks() {
		return entityData.get(CASTING);
	}

	@Override
	public void aiStep() {
		super.aiStep();
		int casting = entityData.get(CASTING);
		if (casting > 0 && !level().isClientSide()) {
			entityData.set(CASTING, casting - 1);
		}
	}

	// ---- Équipement et sauvegarde ------------------------------------------------------------

	/** Son arme (bâton, épée, lance), s'il en a une. */
	public void equip() {
		NovelCharacter c = character();
		Item weapon = c.weapon();
		if (weapon == null) {
			return;
		}
		setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weapon));
		setDropChance(EquipmentSlot.MAINHAND, 0);
	}

	@Override
	public void tick() {
		super.tick();
		if (!rostered && isAlive() && character().unique() && level() instanceof ServerLevel level) {
			rostered = true;
			CharacterRoster.get(level.getServer()).setAlive(character(), true);
		}
		if (!level().isClientSide() && getMainHandItem().isEmpty() && character().weapon() != null) {
			equip();
		}
		// Le personnel de la guilde reste dans son hall : la réceptionniste derrière son comptoir.
		if (!level().isClientSide() && !hasHome() && character().guildStaff()) {
			setHomeTo(blockPosition(), character() == NovelCharacter.GUILD_RECEPTIONIST ? 1 : 4);
		}
		// Les professeurs restent devant leur classe.
		if (!level().isClientSide() && !hasHome() && character().professor()) {
			setHomeTo(blockPosition(), 2);
		}
		if (owner != null && !level().isClientSide() && tickCount % BOND_TICKS == 0 && !entityData.get(WAITING) && withOwner()) {
			addBond(1);
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.storeNullable("Owner", UUIDUtil.CODEC, owner);
		output.putBoolean("Waiting", entityData.get(WAITING));
		output.putInt("Bond", bond);
		output.storeNullable("Home", GlobalPos.CODEC, home);
		output.putLong("TalkDay", talkDay);
		output.putLong("GiftDay", giftDay);
		output.putInt("GiftsToday", giftsToday);
		output.putBoolean("Enraged", enraged);
		output.putBoolean("Revived", revived);
		output.putLong("RestockDay", restockDay);
		output.storeNullable("Offers", MerchantOffers.CODEC, offers);
		output.store("Graduates", UUIDUtil.CODEC.listOf(), List.copyOf(graduates));
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		owner = input.read("Owner", UUIDUtil.CODEC).orElse(null);
		entityData.set(WAITING, input.getBooleanOr("Waiting", false));
		bond = input.getIntOr("Bond", 0);
		home = input.read("Home", GlobalPos.CODEC).orElse(null);
		talkDay = input.getLongOr("TalkDay", -1);
		giftDay = input.getLongOr("GiftDay", -1);
		giftsToday = input.getIntOr("GiftsToday", 0);
		enraged = input.getBooleanOr("Enraged", false);
		revived = input.getBooleanOr("Revived", false);
		restockDay = input.getLongOr("RestockDay", -1);
		offers = input.read("Offers", MerchantOffers.CODEC).orElse(null);
		graduates.clear();
		input.read("Graduates", UUIDUtil.CODEC.listOf()).ifPresent(graduates::addAll);
		if (bossBar != null) {
			bossBar.setName(getDisplayName());
			if (enraged) {
				bossBar.setColor(BossEvent.BossBarColor.RED);
			}
		}
	}

	// ---- Les buts du compagnon ---------------------------------------------------------------

	/** Suivre le joueur, et le rejoindre d'un coup s'il s'est trop éloigné. */
	private final class FollowOwnerGoal extends Goal {
		private Player target;

		FollowOwnerGoal() {
			setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			if (entityData.get(WAITING) || getTarget() != null) {
				return false;
			}
			target = owner().orElse(null);
			return target != null && !target.isSpectator() && distanceToSqr(target) > 36;
		}

		@Override
		public boolean canContinueToUse() {
			return target != null && !getNavigation().isDone() && distanceToSqr(target) > 9 && !entityData.get(WAITING);
		}

		@Override
		public void tick() {
			getLookControl().setLookAt(target, 10, getMaxHeadXRot());
			if (distanceToSqr(target) > 400) {
				// Trop loin : il rejoint son compagnon d'un bond, comme on rattrape son groupe.
				Vec3 behind = target.position().subtract(target.getLookAngle().multiply(2, 0, 2));
				teleportTo(behind.x, target.getY(), behind.z);
				getNavigation().stop();
			} else {
				getNavigation().moveTo(target, 1.1);
			}
		}
	}

	/**
	 * Rentrer dormir : la nuit, un compagnon qu'on a laissé attendre (ou dont le maître n'est pas là) retourne à son
	 * lit et s'y couche. Le jour, un ennemi, ou son maître qui le rappelle le réveillent.
	 */
	private final class GoHomeGoal extends Goal {
		private int trip;

		GoHomeGoal() {
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
		}

		boolean wanted() {
			if (home == null || owner == null || getTarget() != null || !level().dimension().equals(home.dimension())
					|| !level().isDarkOutside()) {
				return false;
			}
			return (entityData.get(WAITING) || owner().isEmpty()) && home.pos().distToCenterSqr(position()) < HOME_RANGE * HOME_RANGE;
		}

		@Override
		public boolean canUse() {
			return wanted();
		}

		@Override
		public boolean canContinueToUse() {
			return wanted();
		}

		@Override
		public void start() {
			trip = 0;
		}

		@Override
		public void stop() {
			if (isSleeping()) {
				stopSleeping();
			}
			getNavigation().stop();
		}

		@Override
		public void tick() {
			if (isSleeping()) {
				return;
			}
			BlockPos bed = home.pos();
			BlockState state = level().getBlockState(bed);
			if (!(state.getBlock() instanceof BedBlock)) {
				// Son lit a disparu : il n'a plus de maison.
				owner().ifPresent(p -> p.sendOverlayMessage(Component.translatable("companion.mushoku.home.lost", getDisplayName())));
				home = null;
				return;
			}
			if (distanceToSqr(Vec3.atBottomCenterOf(bed)) < 4) {
				getNavigation().stop();
				if (!state.getValue(BedBlock.OCCUPIED)) {
					startSleeping(bed);
				}
				return;
			}
			if (trip++ % 20 == 0) {
				getNavigation().moveTo(bed.getX() + 0.5, bed.getY(), bed.getZ() + 0.5, 1.0);
			}
			if (trip > 600) {
				// Coincé en route depuis trente secondes : il finit par trouver le chemin.
				teleportTo(bed.getX() + 0.5, bed.getY() + 0.6, bed.getZ() + 0.5);
				getNavigation().stop();
			}
		}
	}

	/** Attaquer ce qui blesse le joueur, et ce que le joueur attaque. */
	private final class DefendOwnerGoal extends TargetGoal {
		private LivingEntity chosen;

		DefendOwnerGoal() {
			super(CharacterEntity.this, false);
			setFlags(EnumSet.of(Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			Player p = owner().orElse(null);
			if (p == null) {
				return false;
			}
			LivingEntity attacker = p.getLastHurtByMob();
			LivingEntity attacked = p.getLastHurtMob();
			chosen = attacker != null && attacker.isAlive() && attacker != CharacterEntity.this ? attacker
					: attacked != null && attacked.isAlive() && attacked != CharacterEntity.this ? attacked : null;
			return chosen != null && !(chosen instanceof CharacterEntity other && p.getUUID().equals(other.owner));
		}

		@Override
		public void start() {
			mob.setTarget(chosen);
			super.start();
		}
	}
}
