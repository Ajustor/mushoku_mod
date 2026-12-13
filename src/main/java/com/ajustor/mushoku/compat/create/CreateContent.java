package com.ajustor.mushoku.compat.create;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.magic.Element;
import com.ajustor.mushoku.machine.ManaMotorRules;
import com.zurrtum.create.api.stress.BlockStressValues;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import java.util.Set;

/** Le moteur de mana et ce qui va avec, enregistrés seulement quand Create est là. */
public final class CreateContent {
	private CreateContent() {
	}

	public static ManaMotorBlock MANA_MOTOR;
	public static Item MANA_MOTOR_ITEM;
	public static BlockEntityType<ManaMotorBlockEntity> MANA_MOTOR_ENTITY;

	/** Le mage lie un moteur à lui, pour l'école choisie. */
	public record BindMotor(BlockPos pos, String school) implements CustomPacketPayload {
		public static final Type<BindMotor> TYPE = new Type<>(Mushoku.id("bind_mana_motor"));
		public static final StreamCodec<RegistryFriendlyByteBuf, BindMotor> CODEC = StreamCodec.composite(
				BlockPos.STREAM_CODEC, BindMotor::pos, ByteBufCodecs.STRING_UTF8, BindMotor::school, BindMotor::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	static void register() {
		ResourceKey<net.minecraft.world.level.block.Block> key = ResourceKey.create(Registries.BLOCK, Mushoku.id("mana_motor"));
		MANA_MOTOR = Registry.register(BuiltInRegistries.BLOCK, key, new ManaMotorBlock(BlockBehaviour.Properties.of()
				.mapColor(MapColor.COLOR_LIGHT_BLUE).strength(2f).sound(SoundType.METAL).noOcclusion()
				.lightLevel(state -> 4).setId(key)));
		ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Mushoku.id("mana_motor"));
		MANA_MOTOR_ITEM = Registry.register(BuiltInRegistries.ITEM, itemKey,
				new BlockItem(MANA_MOTOR, new Item.Properties().useBlockDescriptionPrefix().setId(itemKey)));
		MANA_MOTOR_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Mushoku.id("mana_motor"),
				new BlockEntityType<>(ManaMotorBlockEntity::new, Set.of(MANA_MOTOR)));
		// Pour les infobulles de Create : jusqu'à 256 tr/min, et moins s'il le faut.
		BlockStressValues.setGeneratorSpeed(MANA_MOTOR, ManaMotorRules.MAX_SPEED, true);
		BlockStressValues.CAPACITIES.register(MANA_MOTOR, () -> ManaMotorRules.capacityPerRpm(Element.FIRE));

		PayloadTypeRegistry.serverboundPlay().register(BindMotor.TYPE, BindMotor.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(BindMotor.TYPE, (payload, context) -> {
			Element school = java.util.Arrays.stream(Element.values()).filter(e -> e.getSerializedName().equals(payload.school()))
					.findFirst().orElse(null);
			if (context.player().level().getBlockEntity(payload.pos()) instanceof ManaMotorBlockEntity motor) {
				motor.bind(context.player(), school);
			}
		});
	}
}
