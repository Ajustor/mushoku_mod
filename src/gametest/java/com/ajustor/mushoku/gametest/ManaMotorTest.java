package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.compat.create.CreateCompat;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/**
 * Le moteur de mana (compat Create). Sans Create installé, rien à vérifier : la scène ne se joue
 * qu'avec ./gradlew runClientGameTest -PmushokuCreate (voir {@link ManaMotorScene}).
 */
public class ManaMotorTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (CreateCompat.loaded()) {
			ManaMotorScene.run(context);
		}
	}
}
