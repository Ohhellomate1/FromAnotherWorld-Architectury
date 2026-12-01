package com.adeptclaws.thething.registry;

import com.adeptclaws.thething.TheThing;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;

public final class ModTags {
	/** Creatures the Thing can take over. Edit data/thething/tags/entity_type/assimilable.json to change it. */
	public static final TagKey<EntityType<?>> ASSIMILABLE = TagKey.create(Registries.ENTITY_TYPE, TheThing.id("assimilable"));

	private ModTags() {
	}
}
