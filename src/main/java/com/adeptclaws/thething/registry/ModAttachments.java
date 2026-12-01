package com.adeptclaws.thething.registry;

import com.adeptclaws.thething.TheThing;
import com.adeptclaws.thething.assimilation.Infection;
import com.adeptclaws.thething.burstout.Growths;
import com.adeptclaws.thething.burstout.HostBody;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

public final class ModAttachments {
	/** Present on any creature carrying Thing cells. Only the server knows: clients never see it, so it can't be cheated. */
	public static final AttachmentType<Infection> INFECTION = AttachmentRegistry.create(TheThing.id("infection"),
			builder -> builder.persistent(Infection.CODEC));

	/** The body a revealed Thing burst out of and keeps wearing. Sent to every client so they can draw it. */
	public static final AttachmentType<HostBody> HOST_BODY = AttachmentRegistry.create(TheThing.id("host_body"),
			builder -> builder.persistent(HostBody.CODEC).syncWith(HostBody.STREAM_CODEC, AttachmentSyncPredicate.all()));

	/** The parts a revealed Thing has grown. Sent to every client so they can draw them. */
	public static final AttachmentType<Growths> GROWTHS = AttachmentRegistry.create(TheThing.id("growths"),
			builder -> builder.persistent(Growths.CODEC).syncWith(Growths.STREAM_CODEC, AttachmentSyncPredicate.all()));

	public static void init() {
	}

	private ModAttachments() {
	}
}
