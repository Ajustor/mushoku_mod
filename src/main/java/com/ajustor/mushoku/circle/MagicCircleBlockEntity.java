package com.ajustor.mushoku.circle;

import com.ajustor.mushoku.magic.CustomSpell;
import com.ajustor.mushoku.magic.Spell;
import com.ajustor.mushoku.magic.Spells;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Ce qu'un cercle retient : le sort scellé (un sort du roman par son id, ou un sort créé tout entier, car
 * l'id d'un sort créé n'a de sens que pour son auteur), la puissance à laquelle il a été lancé, et, pour
 * un cercle de téléportation, son jumeau. Le client en reçoit assez pour dessiner le cercle allumé ou non.
 */
public class MagicCircleBlockEntity extends BlockEntity {
	private String spellId = "";
	private CustomSpell custom;
	private float power;
	private String sealedBy = "";
	private GlobalPos link;
	/** Un cercle à sens unique (piège de donjon) : il mène à un cercle qui ne le connaît pas. */
	private boolean oneWay;

	/** Depuis combien de ticks chaque joueur se tient au centre (téléportation). */
	final Map<UUID, Integer> standing = new HashMap<>();
	/** Les joueurs qui viennent d'arriver : le cercle ne les renvoie pas avant qu'ils en soient sortis. */
	final Set<UUID> arrived = new HashSet<>();

	public MagicCircleBlockEntity(BlockPos pos, BlockState state) {
		super(MagicCircles.BLOCK_ENTITY, pos, state);
	}

	public CircleType type() {
		return getBlockState().getBlock() instanceof MagicCircleBlock block ? block.type() : CircleType.AMPLIFICATION;
	}

	// ---- Le sort scellé -------------------------------------------------------------------------

	public boolean sealed() {
		return !spellId.isEmpty() || custom != null;
	}

	public Optional<Spell> spell() {
		if (custom != null) {
			return Optional.of(custom.toSpell());
		}
		return spellId.isEmpty() ? Optional.empty() : Spells.get(spellId);
	}

	public float power() {
		return power;
	}

	public String sealedBy() {
		return sealedBy;
	}

	void seal(Spell spell, CustomSpell customSpell, float power, String by) {
		this.spellId = customSpell == null ? spell.id() : "";
		this.custom = customSpell;
		this.power = power;
		this.sealedBy = by;
		changed();
	}

	void unseal() {
		spellId = "";
		custom = null;
		power = 0;
		sealedBy = "";
		changed();
	}

	// ---- Le jumeau ------------------------------------------------------------------------------

	public Optional<GlobalPos> link() {
		return Optional.ofNullable(link);
	}

	void link(GlobalPos to) {
		this.link = to;
		this.oneWay = false;
		changed();
	}

	public boolean oneWay() {
		return oneWay;
	}

	void linkOneWay(GlobalPos to) {
		this.link = to;
		this.oneWay = true;
		changed();
	}

	private void changed() {
		setChanged();
		if (level != null) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	/** Quand le cercle est effacé, son jumeau perd son lien. */
	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		if (link != null && level instanceof net.minecraft.server.level.ServerLevel server) {
			MagicCircles.unlinkPartner(server, link);
		}
	}

	// ---- Sauvegarde et envoi au client ----------------------------------------------------------

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putString("spell", spellId);
		output.storeNullable("custom", CustomSpell.CODEC, custom);
		output.putFloat("power", power);
		output.putString("sealed_by", sealedBy);
		output.storeNullable("link", GlobalPos.CODEC, link);
		output.putBoolean("one_way", oneWay);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		spellId = input.getStringOr("spell", "");
		custom = input.read("custom", CustomSpell.CODEC).orElse(null);
		power = input.getFloatOr("power", 0);
		sealedBy = input.getStringOr("sealed_by", "");
		link = input.read("link", GlobalPos.CODEC).orElse(null);
		oneWay = input.getBooleanOr("one_way", false);
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		return saveCustomOnly(registries);
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}
