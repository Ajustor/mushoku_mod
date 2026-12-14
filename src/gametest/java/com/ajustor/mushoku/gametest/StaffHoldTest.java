package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.registry.MkItems;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Chaque bâton tenu en main : photographié à la première personne, de face et de dos. */
public class StaffHoldTest implements FabricClientGameTest {
	private static final Item[] STAFFS = { MkItems.APPRENTICE_STAFF, MkItems.WAND, MkItems.MAGE_STAFF, MkItems.SAINT_STAFF,
			MkItems.GRADUATION_WAND, MkItems.RANOA_WAND, MkItems.ROXY_STAFF, MkItems.HEALER_STAFF, MkItems.AQUA_HEARTIA };

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("gamemode creative @a");
			context.waitForScreen(com.ajustor.mushoku.client.screen.RaceScreen.class);
			context.setScreen(() -> null);
			server.runCommand("tp @a 0 -60 0 0 0");
			context.waitTicks(10);
			for (Item staff : STAFFS) {
				String name = BuiltInRegistries.ITEM.getKey(staff).getPath();
				server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().setItemInHand(InteractionHand.MAIN_HAND,
						new ItemStack(staff)));
				context.waitTicks(5);
				for (CameraType camera : CameraType.values()) {
					context.runOnClient(mc -> mc.options.setCameraType(camera));
					context.waitTicks(3);
					context.takeScreenshot("staff_" + name + "_" + camera.name().toLowerCase());
				}
			}
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		}
	}
}
