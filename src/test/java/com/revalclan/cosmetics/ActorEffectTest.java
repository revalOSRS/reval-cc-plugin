package com.revalclan.cosmetics;

import net.runelite.api.Actor;
import net.runelite.api.ActorSpotAnim;
import net.runelite.api.IterableHashTable;
import org.junit.Before;
import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public class ActorEffectTest {
	private Actor actor;
	private Map<Long, ActorSpotAnim> animations;
	private ActorEffect effect;

	@Before
	public void setUp() {
		actor = mock(Actor.class);
		animations = attachAnimations(actor);
		effect = new ActorEffect(actor);
	}

	@Test
	public void loopsOnlyWhenFinishedAndPreservesGameplayEffects() {
		ActorSpotAnim gameplay = mock(ActorSpotAnim.class);
		animations.put(0L, gameplay);
		effect.update(NativeEffect.FLAMES);
		effect.update(NativeEffect.FLAMES);
		verify(actor, times(1)).createSpotAnim(ActorEffect.SLOT, NativeEffect.FLAMES.id(), 0, 0);
		animations.remove((long) ActorEffect.SLOT); // Engine completed the animation.
		effect.update(NativeEffect.FLAMES);
		verify(actor, times(2)).createSpotAnim(ActorEffect.SLOT, NativeEffect.FLAMES.id(), 0, 0);
		effect.clear();
		assertSame(gameplay, animations.get(0L));
		assertEquals(1, animations.size());
		verify(actor, never()).clearSpotAnims();
	}

	@Test
	public void changingOrDisablingEffectRemovesOnlyOwnedAnimation() {
		effect.update(NativeEffect.FLAMES);
		ActorSpotAnim first = animations.get((long) ActorEffect.SLOT);
		effect.update(NativeEffect.STARS);
		assertNotSame(first, animations.get((long) ActorEffect.SLOT));
		verify(actor).createSpotAnim(ActorEffect.SLOT, NativeEffect.STARS.id(), 0, 0);
		effect.update(NativeEffect.OFF);
		assertTrue(animations.isEmpty());
	}

	@Test
	public void doesNotOverwriteOrRemoveSomeoneElsesSlot() {
		ActorSpotAnim other = mock(ActorSpotAnim.class);
		animations.put((long) ActorEffect.SLOT, other);
		effect.update(NativeEffect.FLAMES);
		effect.clear();
		assertSame(other, animations.get((long) ActorEffect.SLOT));
		verify(actor, never()).createSpotAnim(anyInt(), anyInt(), anyInt(), anyInt());
		verify(actor, never()).removeSpotAnim(anyInt());
	}

	@Test
	public void cleanupPreservesReplacementMadeAfterOurEffect() {
		effect.update(NativeEffect.FLAMES);
		ActorSpotAnim other = mock(ActorSpotAnim.class);
		animations.put((long) ActorEffect.SLOT, other);
		effect.clear();
		assertSame(other, animations.get((long) ActorEffect.SLOT));
		verify(actor, never()).removeSpotAnim(anyInt());
	}

	@SuppressWarnings("unchecked")
	static Map<Long, ActorSpotAnim> attachAnimations(Actor actor) {
		Map<Long, ActorSpotAnim> values = new HashMap<>();
		IterableHashTable<ActorSpotAnim> table = mock(IterableHashTable.class);
		when(actor.getSpotAnims()).thenReturn(table);
		when(table.get(anyLong())).thenAnswer(call -> values.get(call.<Long>getArgument(0)));
		doAnswer(call -> {
			values.put((long) call.<Integer>getArgument(0), mock(ActorSpotAnim.class));
			return null;
		}).when(actor).createSpotAnim(anyInt(), anyInt(), anyInt(), anyInt());
		doAnswer(call -> values.remove((long) call.<Integer>getArgument(0))).when(actor).removeSpotAnim(anyInt());
		return values;
	}
}
