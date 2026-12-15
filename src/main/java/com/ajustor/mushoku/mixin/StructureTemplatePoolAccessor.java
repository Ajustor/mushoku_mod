package com.ajustor.mushoku.mixin;

import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** Les pièces d'un pool de structures : on y ajoute le hall de la guilde aux maisons des villages. */
@Mixin(StructureTemplatePool.class)
public interface StructureTemplatePoolAccessor {
	@Accessor("rawTemplates")
	List<Pair<StructurePoolElement, Integer>> mushoku$rawTemplates();

	@Mutable
	@Accessor("rawTemplates")
	void mushoku$setRawTemplates(List<Pair<StructurePoolElement, Integer>> templates);

	@Accessor("templates")
	ObjectArrayList<StructurePoolElement> mushoku$templates();
}
