package com.adeptclaws.thething.assimilation;

/** Why a hidden Thing dropped its disguise. Step 3 (burst-out) will use this to decide what to grow. */
public enum RevealReason {
	/** Alone with a victim: it wants to feed. */
	AMBUSH,
	/** Burned: desperate and dangerous. */
	FIRE,
	/** Badly hurt: fights for its life. */
	HURT,
	/** A dog went for it. */
	DOG,
	/** Forced by a command. */
	COMMAND
}
