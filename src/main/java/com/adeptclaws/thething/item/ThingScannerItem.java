package com.adeptclaws.thething.item;

import net.minecraft.world.item.Item;

/**
 * Debug item. While you hold it, every infected creature and Thing nearby shows a label above
 * its head with its status and what it's doing. Only you see the labels. See {@link ScannerOverlay}.
 */
public class ThingScannerItem extends Item {
	public ThingScannerItem(Properties properties) {
		super(properties);
	}
}
