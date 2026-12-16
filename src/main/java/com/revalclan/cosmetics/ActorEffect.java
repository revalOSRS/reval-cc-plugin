package com.revalclan.cosmetics;

import net.runelite.api.Actor;
import net.runelite.api.ActorSpotAnim;
import net.runelite.api.IterableHashTable;

/** A private spot-animation slot; never replaces or clears gameplay animations. */
final class ActorEffect {
	static final int SLOT = 0x52455641; // REVA
	private final Actor actor;
	private ActorSpotAnim owned;
	private NativeEffect effect = NativeEffect.OFF;

	ActorEffect(Actor actor) { this.actor = actor; }

	void update(NativeEffect desired) {
		if (desired != effect) {
			clear();
			effect = desired;
		}
		IterableHashTable<ActorSpotAnim> animations = actor.getSpotAnims();
		if (desired == NativeEffect.OFF || animations == null || animations.get(SLOT) != null) {
			return;
		}
		// The engine removes completed animations. Recreate only after completion.
		actor.createSpotAnim(SLOT, desired.id(), 0, 0);
		owned = animations.get(SLOT);
	}

	void clear() {
		IterableHashTable<ActorSpotAnim> animations = actor.getSpotAnims();
		if (owned != null && animations != null && animations.get(SLOT) == owned) {
			actor.removeSpotAnim(SLOT);
		}
		owned = null;
		effect = NativeEffect.OFF;
	}
}
