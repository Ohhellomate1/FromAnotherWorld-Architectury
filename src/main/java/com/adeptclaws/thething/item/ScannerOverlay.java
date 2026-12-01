package com.adeptclaws.thething.item;

import com.adeptclaws.thething.assimilation.Assimilation;
import com.adeptclaws.thething.assimilation.AssimilationEvents;
import com.adeptclaws.thething.assimilation.Infection;
import com.adeptclaws.thething.entity.PlayerCopyEntity;
import com.adeptclaws.thething.entity.ThingEntity;
import com.adeptclaws.thething.registry.ModItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Shows scanner labels by sending each scanner holder their own private copy of the creature's
 * name tag. Nobody else sees them, and the real names come back when the scanner is put away.
 */
public final class ScannerOverlay {
	// Every entity's name tag lives in these two slots of its synced data (vanilla layout).
	private static final EntityDataAccessor<Optional<Component>> CUSTOM_NAME = new EntityDataAccessor<>(2, EntityDataSerializers.OPTIONAL_COMPONENT);
	private static final EntityDataAccessor<Boolean> CUSTOM_NAME_VISIBLE = new EntityDataAccessor<>(3, EntityDataSerializers.BOOLEAN);
	private static final double RANGE = 48;

	private static final Map<UUID, Set<Integer>> SHOWN = new HashMap<>();

	private ScannerOverlay() {
	}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(ScannerOverlay::tick);
	}

	private static void tick(MinecraftServer server) {
		if (server.getTickCount() % 10 != 0) {
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			boolean holding = player.getMainHandItem().is(ModItems.THING_SCANNER) || player.getOffhandItem().is(ModItems.THING_SCANNER);
			Set<Integer> before = SHOWN.getOrDefault(player.getUUID(), Set.of());
			Set<Integer> now = new HashSet<>();
			if (holding) {
				List<LivingEntity> nearby = player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(RANGE),
						e -> e != player && Assimilation.isThing(e));
				for (LivingEntity entity : nearby) {
					Component label = label(entity);
					if (label != null) {
						send(player, entity, Optional.of(label), true);
						now.add(entity.getId());
					}
				}
			}
			for (int id : before) {
				if (!now.contains(id)) {
					Entity entity = player.level().getEntity(id);
					if (entity != null) {
						send(player, entity, Optional.ofNullable(entity.getCustomName()), entity.isCustomNameVisible());
					}
				}
			}
			if (now.isEmpty()) {
				SHOWN.remove(player.getUUID());
			} else {
				SHOWN.put(player.getUUID(), now);
			}
		}
	}

	private static void send(ServerPlayer player, Entity entity, Optional<Component> name, boolean visible) {
		player.connection.send(new ClientboundSetEntityDataPacket(entity.getId(), List.of(
				SynchedEntityData.DataValue.create(CUSTOM_NAME, name),
				SynchedEntityData.DataValue.create(CUSTOM_NAME_VISIBLE, visible))));
	}

	private static String time(int ticks) {
		int seconds = Math.max(0, ticks / 20);
		return seconds / 60 + ":" + String.format("%02d", seconds % 60);
	}

	private static String nameOf(@Nullable Entity entity) {
		return entity == null ? "?" : entity.getDisplayName().getString();
	}

	private static @Nullable Component label(LivingEntity entity) {
		if (entity instanceof ThingEntity thing) {
			MutableComponent text = Component.literal("✦ Thing · ").withStyle(ChatFormatting.DARK_RED);
			if (thing.isIncapacitated()) {
				return text.append("collapsed, up in " + time(thing.getIncapacitatedTicks()));
			}
			if (thing.isHolding()) {
				return text.append("taking over " + nameOf(thing.getGrabbed()) + " (" + (thing.getGrabTicks() / 20 + 1) + "s)");
			}
			if (thing.getTarget() != null) {
				return text.append("hunting " + nameOf(thing.getTarget()));
			}
			return text.append("roaming");
		}
		Infection infection = Assimilation.infection(entity);
		if (infection == null) {
			return null;
		}
		return switch (infection.stage()) {
			case INCUBATING -> Component.literal("⚠ Infected · turns in " + time(infection.ticksLeft())).withStyle(ChatFormatting.YELLOW);
			case REPLACING -> Component.literal("⚠ Being replaced").withStyle(ChatFormatting.GOLD);
			case IMITATION -> {
				String who = entity instanceof PlayerCopyEntity copy ? "Copy of " + copy.getProfile().name().orElse("player") : "Copy";
				LivingEntity prey = entity instanceof Mob mob ? AssimilationEvents.stalkTarget(mob) : null;
				yield Component.literal("◆ " + who + " · " + (prey != null ? "stalking " + nameOf(prey) : "blending in"))
						.withStyle(ChatFormatting.RED);
			}
		};
	}
}
