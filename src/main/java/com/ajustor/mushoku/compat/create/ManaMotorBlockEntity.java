package com.ajustor.mushoku.compat.create;

import com.ajustor.mushoku.block.ManaReserveBlockEntity;
import com.ajustor.mushoku.magic.Element;
import com.ajustor.mushoku.magic.ElementalMovement;
import com.ajustor.mushoku.magic.MagicData;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.machine.ManaMotorRules;
import com.zurrtum.create.api.behaviour.BlockEntityBehaviour;
import com.zurrtum.create.content.kinetics.base.GeneratingKineticBlockEntity;
import com.zurrtum.create.foundation.blockEntity.behaviour.scrollValue.ServerKineticScrollValueBehaviour;
import com.zurrtum.create.foundation.blockEntity.behaviour.scrollValue.ServerScrollValueBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.List;
import java.util.UUID;

/**
 * Le moteur de mana en marche : chaque seconde, il prend son prix au mage qui s'y est lié (double si le
 * mage est loin ou dans une autre dimension), sinon à une réserve de mana posée contre lui. Sans mana, il
 * s'arrête ; il ne repart qu'avec un peu d'avance, pour ne pas caler et repartir sans cesse.
 */
public class ManaMotorBlockEntity extends GeneratingKineticBlockEntity {
	/** D'où vient le mana en ce moment. */
	public enum Source {
		NONE, MAGE, MAGE_FAR, RESERVE
	}

	public ServerScrollValueBehaviour generatedSpeed;
	private UUID owner;
	private String ownerName = "";
	private Element school;
	private boolean running;
	private Source source = Source.NONE;
	private float cost;
	private int timer;

	public ManaMotorBlockEntity(BlockPos pos, BlockState state) {
		super(CreateContent.MANA_MOTOR_ENTITY, pos, state);
	}

	@Override
	public void addBehaviours(List<BlockEntityBehaviour<?>> behaviours) {
		super.addBehaviours(behaviours);
		generatedSpeed = new ServerKineticScrollValueBehaviour(this);
		generatedSpeed.between(-ManaMotorRules.MAX_SPEED, ManaMotorRules.MAX_SPEED);
		generatedSpeed.setValue(ManaMotorRules.DEFAULT_SPEED);
		generatedSpeed.withCallback(i -> {
			// Le prix change avec la vitesse : on le recalcule tout de suite.
			timer = ManaMotorRules.PERIOD;
			if (running) {
				updateGeneratedRotation();
			}
		});
		behaviours.add(generatedSpeed);
	}

	@Override
	public void initialize() {
		super.initialize();
		if (!hasSource() || getGeneratedSpeed() > getTheoreticalSpeed()) {
			updateGeneratedRotation();
		}
	}

	public UUID owner() {
		return owner;
	}

	public String ownerName() {
		return ownerName;
	}

	public Element school() {
		return school;
	}

	public boolean running() {
		return running;
	}

	public Source source() {
		return source;
	}

	public float cost() {
		return cost;
	}

	public int speedSetting() {
		return generatedSpeed == null ? 0 : generatedSpeed.getValue();
	}

	@Override
	public float getGeneratedSpeed() {
		if (!running || school == null || !getBlockState().is(CreateContent.MANA_MOTOR)) {
			return 0;
		}
		return convertToDirection(speedSetting(), getBlockState().getValue(ManaMotorBlock.FACING));
	}

	@Override
	public float calculateAddedStressCapacity() {
		float capacity = ManaMotorRules.capacityPerRpm(school);
		lastCapacityProvided = capacity;
		return capacity;
	}

	/** Le mage s'y lie, pour l'école qu'il a choisie (une qu'il maîtrise). */
	public void bind(ServerPlayer player, Element element) {
		if (!ManaMotorRules.school(element) || player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(worldPosition)) > 64) {
			return;
		}
		if (owner != null && !owner.equals(player.getUUID()) && !player.isCreative()) {
			player.sendOverlayMessage(Component.translatable("block.mushoku.mana_motor.taken", ownerName));
			return;
		}
		if (!player.isCreative() && ElementalMovement.masteredRank(MagicState.get(player), element) == null) {
			player.sendOverlayMessage(Component.translatable("block.mushoku.mana_motor.not_mastered", element.displayName()));
			return;
		}
		owner = player.getUUID();
		ownerName = player.getGameProfile().name();
		boolean changed = school != element;
		school = element;
		timer = ManaMotorRules.PERIOD;
		if (changed && running) {
			// La capacité change avec l'école : le réseau doit le savoir.
			updateGeneratedRotation();
		}
		setChanged();
		sendData();
		player.sendOverlayMessage(Component.translatable("block.mushoku.mana_motor.bound", element.displayName()));
	}

	@Override
	public void tick() {
		super.tick();
		if (level == null || level.isClientSide()) {
			return;
		}
		if (++timer >= ManaMotorRules.PERIOD) {
			timer = 0;
			pay();
		}
	}

	/** Une seconde de marche : qui paie, combien, et le moteur tourne-t-il encore ? */
	private void pay() {
		boolean wasRunning = running;
		Source was = source;
		float wasCost = cost;
		int speed = speedSetting();
		if (owner == null || school == null || speed == 0) {
			running = false;
			source = Source.NONE;
			cost = 0;
		} else {
			ServerPlayer mage = level.getServer().getPlayerList().getPlayer(owner);
			boolean far = mage == null || mage.level() != level
					|| mage.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(worldPosition)) > ManaMotorRules.REACH * ManaMotorRules.REACH;
			float mageCost = ManaMotorRules.manaPerSecond(school, speed, far);
			float reserveCost = ManaMotorRules.manaPerSecond(school, speed, false);
			MagicData data = mage == null ? null : MagicState.get(mage);
			ManaReserveBlockEntity reserve;
			if (data != null && data.mana() >= needed(mageCost)) {
				// Le mana passe au moteur tel quel : pas d'épuisement qui entraîne, ce n'est pas un sort.
				MagicState.set(mage, data.withMana(data.mana() - mageCost));
				running = true;
				source = far ? Source.MAGE_FAR : Source.MAGE;
				cost = mageCost;
			} else if ((reserve = reserve(needed(reserveCost))) != null) {
				reserve.draw(reserveCost);
				running = true;
				source = Source.RESERVE;
				cost = reserveCost;
			} else {
				running = false;
				source = Source.NONE;
				cost = 0;
			}
		}
		if (wasRunning != running) {
			updateGeneratedRotation();
		} else if (was != source || wasCost != cost) {
			sendData();
		}
		if (wasRunning != running || was != source) {
			setChanged();
		}
	}

	/** Ce qu'il faut avoir pour payer : le prix d'une seconde, et de l'avance pour repartir. */
	private float needed(float price) {
		return running ? price : Math.max(price, ManaMotorRules.RESTART_MANA);
	}

	/** Une réserve de mana posée contre le moteur (sauf du côté de l'arbre), qui a de quoi payer. */
	private ManaReserveBlockEntity reserve(float needed) {
		Direction shaft = getBlockState().getValue(ManaMotorBlock.FACING);
		for (Direction side : Direction.values()) {
			if (side != shaft && level.getBlockEntity(worldPosition.relative(side)) instanceof ManaReserveBlockEntity reserve
					&& reserve.mana() >= needed) {
				return reserve;
			}
		}
		return null;
	}

	/** L'état du moteur en une ligne (clic droit). */
	public Component status() {
		if (owner == null || school == null) {
			return Component.translatable("block.mushoku.mana_motor.unbound");
		}
		return switch (source) {
			case MAGE -> Component.translatable("block.mushoku.mana_motor.status.mage", school.displayName(), ownerName, format(cost));
			case MAGE_FAR -> Component.translatable("block.mushoku.mana_motor.status.far", school.displayName(), ownerName, format(cost));
			case RESERVE -> Component.translatable("block.mushoku.mana_motor.status.reserve", school.displayName(), format(cost));
			case NONE -> Component.translatable(speedSetting() == 0 ? "block.mushoku.mana_motor.status.idle"
					: "block.mushoku.mana_motor.status.stalled", school.displayName(), ownerName);
		};
	}

	private static String format(float value) {
		return String.format(java.util.Locale.ROOT, "%.1f", value);
	}

	@Override
	protected void write(ValueOutput output, boolean clientPacket) {
		super.write(output, clientPacket);
		output.storeNullable("owner", UUIDUtil.CODEC, owner);
		output.putString("owner_name", ownerName);
		output.storeNullable("school", Element.CODEC, school);
		output.putBoolean("running", running);
		output.putInt("source", source.ordinal());
		output.putFloat("cost", cost);
	}

	@Override
	protected void read(ValueInput input, boolean clientPacket) {
		super.read(input, clientPacket);
		owner = input.read("owner", UUIDUtil.CODEC).orElse(null);
		ownerName = input.getStringOr("owner_name", "");
		school = input.read("school", Element.CODEC).orElse(null);
		running = input.getBooleanOr("running", false);
		int s = input.getIntOr("source", 0);
		source = Source.values()[Math.clamp(s, 0, Source.values().length - 1)];
		cost = input.getFloatOr("cost", 0f);
	}
}
