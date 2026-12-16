package com.revalclan.cosmetics;

import net.runelite.api.gameval.SpotanimID;

/** Cache animations rendered by the game itself, independent of our particle overlay. */
public enum NativeEffect {
	OFF(-1),
	FLAMES(SpotanimID.ZAMORAK_FLAME),
	LIGHTNING(SpotanimID.SARADOMIN_LIGHTNING),
	STARS(SpotanimID.STUNNED);

	private final int id;

	NativeEffect(int id) { this.id = id; }
	public int id() { return id; }
}
