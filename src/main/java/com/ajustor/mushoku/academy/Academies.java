package com.ajustor.mushoku.academy;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.guild.GuildHalls;
import com.ajustor.mushoku.mixin.StructureTemplatePoolAccessor;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.ProcessorLists;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;

/**
 * L'académie de magie (tools/academy.py). La grande académie (structure mushoku:magic_academy, en données) se trouve
 * seule, en plaine, en prairie ou en forêt : cinq salles de classe et leurs professeurs, une salle d'étude, et la
 * bibliothèque où sont rangés un tome de chaque sort et tous les traités. Les villages ont leur petite école de magie
 * (mushoku:magic_school/&lt;village&gt;_&lt;école&gt;) : un professeur, et les tomes débutants et intermédiaires de son école.
 */
public final class Academies {
	public static final String[] SCHOOLS = {"fire", "water", "wind", "earth", "healing"};
	/** Le poids de chaque école parmi les maisons d'un village (cinq écoles, une par professeur). */
	public static final int WEIGHT = 1;

	private Academies() {
	}

	public static void register() {
		ServerLifecycleEvents.SERVER_STARTING.register(Academies::addToVillages);
	}

	/** Le modèle de l'école de magie de ce professeur, dans le style de ce village. */
	public static String template(String village, String school) {
		return Mushoku.id("magic_school/" + village + "_" + school).toString();
	}

	private static void addToVillages(MinecraftServer server) {
		Registry<StructureTemplatePool> pools = server.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL);
		Registry<StructureProcessorList> processors = server.registryAccess().lookupOrThrow(Registries.PROCESSOR_LIST);
		for (String village : GuildHalls.VILLAGES) {
			StructureTemplatePool pool = pools.getValue(Identifier.withDefaultNamespace("village/" + village + "/houses"));
			if (pool == null) {
				Mushoku.LOG.warn("Pas de maisons pour le village {} : pas d'école de magie", village);
				continue;
			}
			Holder<StructureProcessorList> list = processors.getOrThrow(village.equals("plains") || village.equals("taiga")
					? ProcessorLists.MOSSIFY_10_PERCENT : ProcessorLists.EMPTY);
			for (String school : SCHOOLS) {
				GuildHalls.add(pool, StructurePoolElement.legacy(template(village, school), list)
						.apply(StructureTemplatePool.Projection.RIGID), WEIGHT);
			}
		}
	}

	/** Le pool contient-il cette école ? (pour les tests) */
	public static boolean contains(StructureTemplatePool pool, String village, String school) {
		String location = template(village, school);
		return ((StructureTemplatePoolAccessor) pool).mushoku$templates().stream().anyMatch(e -> e.toString().contains(location));
	}
}
