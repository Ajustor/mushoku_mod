package com.ajustor.mushoku.guild;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.mixin.StructureTemplatePoolAccessor;
import com.mojang.datafixers.util.Pair;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.ProcessorLists;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;

import java.util.ArrayList;
import java.util.List;

/**
 * Le hall de la guilde des aventuriers (structure mushoku:guild_hall/&lt;village&gt;, tools/guild_hall.py) : un comptoir et
 * sa réceptionniste, le tableau des quêtes, des tables où attendent des aventuriers. Il s'ajoute aux maisons des cinq
 * villages de Minecraft, dans le style de chacun ; on le trouve aussi, seul, dans les mêmes biomes (structures
 * mushoku:guild_hall_&lt;village&gt;, en données).
 */
public final class GuildHalls {
	public static final String[] VILLAGES = {"plains", "desert", "savanna", "snowy", "taiga"};
	/** Le poids du hall parmi les maisons d'un village (les maisons de Minecraft en totalisent 70 à 90). */
	public static final int WEIGHT = 3;

	private GuildHalls() {
	}

	public static void register() {
		ServerLifecycleEvents.SERVER_STARTING.register(GuildHalls::addToVillages);
	}

	/** Le modèle du hall dans le style de ce village. */
	public static String template(String village) {
		return Mushoku.id("guild_hall/" + village).toString();
	}

	private static void addToVillages(MinecraftServer server) {
		Registry<StructureTemplatePool> pools = server.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL);
		Registry<StructureProcessorList> processors = server.registryAccess().lookupOrThrow(Registries.PROCESSOR_LIST);
		for (String village : VILLAGES) {
			StructureTemplatePool pool = pools.getValue(Identifier.withDefaultNamespace("village/" + village + "/houses"));
			if (pool == null) {
				Mushoku.LOG.warn("Pas de maisons pour le village {} : pas de hall de guilde", village);
				continue;
			}
			// Les villages de plaine et de taïga se couvrent de mousse, comme leurs maisons.
			ResourceKey<StructureProcessorList> key = village.equals("plains") || village.equals("taiga")
					? ProcessorLists.MOSSIFY_10_PERCENT : ProcessorLists.EMPTY;
			Holder<StructureProcessorList> list = processors.getOrThrow(key);
			add(pool, StructurePoolElement.legacy(template(village), list).apply(StructureTemplatePool.Projection.RIGID));
		}
	}

	/** Ajoute une pièce au pool, avec le poids du hall, une seule fois. */
	public static void add(StructureTemplatePool pool, StructurePoolElement element) {
		add(pool, element, WEIGHT);
	}

	/** Ajoute une pièce au pool, avec ce poids, une seule fois. */
	public static void add(StructureTemplatePool pool, StructurePoolElement element, int weight) {
		StructureTemplatePoolAccessor access = (StructureTemplatePoolAccessor) pool;
		String name = element.toString();
		if (access.mushoku$rawTemplates().stream().anyMatch(p -> p.getFirst().toString().equals(name))) {
			return;
		}
		List<Pair<StructurePoolElement, Integer>> raw = new ArrayList<>(access.mushoku$rawTemplates());
		raw.add(Pair.of(element, weight));
		access.mushoku$setRawTemplates(raw);
		for (int i = 0; i < weight; i++) {
			access.mushoku$templates().add(element);
		}
	}

	/** Le pool contient-il le hall ? (pour les tests) */
	public static boolean contains(StructureTemplatePool pool, String village) {
		String location = template(village);
		return ((StructureTemplatePoolAccessor) pool).mushoku$templates().stream().anyMatch(e -> e.toString().contains(location));
	}
}
