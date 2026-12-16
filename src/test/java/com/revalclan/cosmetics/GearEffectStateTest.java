package com.revalclan.cosmetics;

import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class GearEffectStateTest {
	private final CosmeticsFixture f = new CosmeticsFixture();
	private final GearEffectState state = new GearEffectState();
	private long now = 1_000_000_000L;
	private int x = 6528;

	private void sample(int move) {
		x += move; now += 50_000_000L;
		when(f.local.getLocalLocation()).thenReturn(new LocalPoint(x, 6528, WorldView.TOPLEVEL));
		EffectAnchor a = new EffectAnchor(f.client, f.local);
		state.prepare(a, 1007, 30955, 0, f.config, now);
		state.cape(GearRenderer.manualCape(a, f.config), f.config, now);
		state.weapon(a, GearRenderer.manualWeapon(a, f.config), WeaponStyle.BLOOD_DRIP, f.config, now);
	}

	@Test public void stationaryPlayersDoNotLeaveCapeWakesButCanDripBlood() {
		for (int i = 0; i < 30; i++) { sample(0); }
		assertTrue(state.wake.isEmpty()); assertFalse(state.particles.isEmpty());
	}

	@Test public void hemEmitsWhileIdleAndBurstsStayPutUntilCleared() {
		when(f.config.fxCapeWake()).thenReturn(false);
		when(f.config.fxCapeParticleRate()).thenReturn(12);
		when(f.config.fxCapeParticleLifetime()).thenReturn(1600);
		for (int i = 0; i < 60; i++) { sample(0); }
		assertTrue(state.wake.isEmpty());
		assertFalse(state.capeBursts.isEmpty());
		assertTrue(state.capeBursts.size() <= GearEffectState.MAX_CAPE_BURSTS);
		GearEffectState.Wake burst = state.capeBursts.getLast();
		double x = burst.hem[0].x;
		sample(15); assertEquals(x, burst.hem[0].x, .001);
		state.cape(null, f.config, now); assertTrue(state.capeBursts.isEmpty());
		sample(0); assertFalse(state.capeBursts.isEmpty());
		state.prepare(new EffectAnchor(f.client, f.local), -1, -1, 0, f.config, now + 1);
		assertTrue(state.capeBursts.isEmpty());
		sample(0); state.clear(); assertTrue(state.capeBursts.isEmpty());
	}

	@Test public void releasedDropsAndWakesStayInSceneAfterMovementAndTurn() {
		for (int i = 0; i < 7; i++) { sample(8); }
		GearEffectState.Particle drop = state.particles.getFirst();
		GearEffectState.Wake wake = state.wake.getLast();
		double releasedX = drop.origin.x, hemX = wake.hem[0].x;
		when(f.local.getCurrentOrientation()).thenReturn(1024);
		for (int i = 0; i < 5; i++) { sample(8); }
		assertEquals(releasedX, drop.at(.3).x, .001); assertEquals(hemX, wake.hem[0].x, .001);
		assertTrue(drop.at(.3).z > drop.origin.z);
		assertEquals(drop.floor, drop.at(100).z, .001);
	}

	@Test public void switchesUnequipsTeleportsAndShutdownClearHistory() {
		for (int i = 0; i < 10; i++) { sample(10); }
		assertFalse(state.wake.isEmpty()); assertFalse(state.particles.isEmpty());
		when(f.config.fxCapeStyle()).thenReturn(CapeStyle.ASH_FALL);
		when(f.config.fxWeaponStyle()).thenReturn(WeaponStyle.SUN_ORB);
		sample(0); assertTrue(state.wake.isEmpty()); assertTrue(state.particles.isEmpty());
		for (int i = 0; i < 10; i++) { sample(10); }
		sample(1000); assertTrue(state.wake.isEmpty()); assertTrue(state.particles.isEmpty());
		for (int i = 0; i < 10; i++) { sample(10); }
		state.prepare(new EffectAnchor(f.client, f.local), -1, -1, 0, f.config, now + 1);
		assertTrue(state.wake.isEmpty()); assertTrue(state.particles.isEmpty());
		for (int i = 0; i < 10; i++) { sample(10); }
		state.clear(); assertTrue(state.wake.isEmpty()); assertTrue(state.particles.isEmpty());
	}

	@Test public void historiesStayBoundedAtMaximumSettingsAndFadeAfterStopping() {
		when(f.config.fxWeaponRate()).thenReturn(12); when(f.config.fxWeaponLifetime()).thenReturn(2000);
		when(f.config.fxCapeLifetime()).thenReturn(1600);
		for (int i = 0; i < 500; i++) { sample(12); }
		assertTrue(state.wake.size() <= GearEffectState.MAX_WAKE);
		assertTrue(state.particles.size() <= GearEffectState.MAX_PARTICLES);
		for (int i = 0; i < 34; i++) { sample(0); }
		assertTrue(state.wake.isEmpty());
	}

	@Test public void longFrameGapDoesNotJoinOldAndNewLocations() {
		for (int i = 0; i < 10; i++) { sample(10); }
		now += 2_000_000_000L; sample(5);
		assertTrue(state.wake.isEmpty()); assertTrue(state.particles.isEmpty());
	}
}
