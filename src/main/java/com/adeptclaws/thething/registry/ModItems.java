package com.adeptclaws.thething.registry;

import com.adeptclaws.thething.TheThing;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import com.adeptclaws.thething.item.BlowtorchItem;
import com.adeptclaws.thething.item.CattleProdItem;
import com.adeptclaws.thething.item.ThingScannerItem;
import com.adeptclaws.thething.item.ThingToolItem;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SpawnEggItem;

public final class ModItems {
	public static final Item THING_SPAWN_EGG = register("thing_spawn_egg",
			new SpawnEggItem(properties("thing_spawn_egg").spawnEgg(ModEntities.THING)));

	/** Flamethrower made from an antique brass blowtorch. Durability is the fuel tank. */
	public static final Item BLOWTORCH = register("blowtorch", new BlowtorchItem(properties("blowtorch").durability(600)));
	public static final Item CATTLE_PROD = register("cattle_prod", new CattleProdItem(properties("cattle_prod").durability(250)));
	/** Debug: shows what every infected creature and Thing nearby is doing. */
	public static final Item THING_SCANNER = register("thing_scanner", new ThingScannerItem(properties("thing_scanner").stacksTo(1).rarity(Rarity.EPIC)));
	/** Debug: infect, make a copy, force a burst-out, or cure. */
	public static final Item THING_TOOL = register("thing_tool", new ThingToolItem(properties("thing_tool").stacksTo(1).rarity(Rarity.EPIC)));

	private static Item.Properties properties(String name) {
		return new Item.Properties().setId(ResourceKey.create(Registries.ITEM, TheThing.id(name)));
	}

	private static Item register(String name, Item item) {
		return Registry.register(BuiltInRegistries.ITEM, TheThing.id(name), item);
	}

	public static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(output -> output.accept(THING_SPAWN_EGG));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(output -> {
			output.accept(BLOWTORCH);
			output.accept(CATTLE_PROD);
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> {
			output.accept(THING_SCANNER);
			output.accept(THING_TOOL);
		});
	}

	private ModItems() {
	}
}
