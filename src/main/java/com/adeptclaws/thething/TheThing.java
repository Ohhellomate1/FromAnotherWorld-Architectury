package com.adeptclaws.thething;

import com.adeptclaws.thething.assimilation.AssimilationEvents;
import com.adeptclaws.thething.burstout.BurstOut;
import com.adeptclaws.thething.command.ThingCommand;
import com.adeptclaws.thething.config.ThingConfig;
import com.adeptclaws.thething.item.ScannerOverlay;
import com.adeptclaws.thething.registry.ModAttachments;
import com.adeptclaws.thething.registry.ModEntities;
import com.adeptclaws.thething.registry.ModItems;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TheThing implements ModInitializer {
	public static final String MOD_ID = "thething";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		ThingConfig.load();
		ModAttachments.init();
		ModEntities.init();
		ModItems.init();
		AssimilationEvents.init();
		BurstOut.init();
		ThingCommand.init();
		ScannerOverlay.init();
		LOGGER.info("The Thing is loaded. Trust no one.");
	}
}
