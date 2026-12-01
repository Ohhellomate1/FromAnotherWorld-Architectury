package com.adeptclaws.thething.registry;

import com.adeptclaws.thething.TheThing;
import com.adeptclaws.thething.assimilation.Infection;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

public final class ModAttachments {
	/** Present on any creature carrying Thing cells. Only the server knows: clients never see it, so it can't be cheated. */
	public static final AttachmentType<Infection> INFECTION = AttachmentRegistry.create(TheThing.id("infection"),
			builder -> builder.persistent(Infection.CODEC));

	public static void init() {
	}

	private ModAttachments() {
	}
}
