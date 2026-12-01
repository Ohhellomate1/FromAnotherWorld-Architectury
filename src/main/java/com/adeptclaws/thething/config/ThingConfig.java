package com.adeptclaws.thething.config;

import com.adeptclaws.thething.TheThing;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * All tunable numbers for the mod. Saved as config/thething.json, which server owners can edit.
 * Missing values fall back to these defaults, and the file is rewritten so new options appear.
 */
public final class ThingConfig {
	// Infection
	/** Chance that a hit from a Thing leaves cells behind in the victim (0 to 1). */
	public double infectChanceOnHit = 0.30;
	public int mobIncubationMinSeconds = 180;
	public int mobIncubationMaxSeconds = 300;
	public int playerIncubationMinSeconds = 600;
	public int playerIncubationMaxSeconds = 900;

	// Takeover
	public int takeoverSeconds = 6;
	/** Share of the Thing's max health you must deal during a takeover to make it let go. */
	public double takeoverBreakDamageFraction = 0.25;
	public int takeoverCooldownSeconds = 10;

	// Hiding and revealing
	/** A victim counts as alone if no other person (player or villager) is within this many blocks. */
	public int witnessRadius = 16;
	/** How far a copy looks for someone to stalk. */
	public int stalkSearchRadius = 24;
	/** Chance per second that an idle copy starts stalking a lone victim. */
	public double stalkChancePerSecond = 0.02;
	/** Same, for copies of players, who are bolder. */
	public double playerCopyStalkChancePerSecond = 0.05;
	public int stalkMaxSeconds = 150;
	/** A copy reveals when its health drops below this share of its max health. */
	public double revealBelowHealthFraction = 0.5;
	/** A fully infected player is only replaced when no other player is within this many blocks. */
	public int playerAloneRadius = 24;

	// Fighting back
	/** Non-fire damage that would kill a revealed Thing knocks it down for this long instead. */
	public int incapacitatedSeconds = 30;
	public double flamethrowerRange = 6.0;
	public boolean flamethrowerSetsBlocksOnFire = true;

	// Tells
	public boolean dogsSenseThings = true;
	public int dogSenseRadius = 10;

	private static ThingConfig instance = new ThingConfig();

	public static ThingConfig get() {
		return instance;
	}

	public static void load() {
		Gson gson = new GsonBuilder().setPrettyPrinting().create();
		Path path = FabricLoader.getInstance().getConfigDir().resolve(TheThing.MOD_ID + ".json");
		try {
			if (Files.exists(path)) {
				try (Reader reader = Files.newBufferedReader(path)) {
					ThingConfig loaded = gson.fromJson(reader, ThingConfig.class);
					if (loaded != null) {
						instance = loaded;
					}
				}
			}
			try (Writer writer = Files.newBufferedWriter(path)) {
				gson.toJson(instance, writer);
			}
		} catch (IOException | RuntimeException e) {
			TheThing.LOGGER.error("Could not read {}, using defaults", path, e);
		}
	}
}
