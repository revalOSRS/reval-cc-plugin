package com.revalclan.cosmetics;

import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.WorldView;
import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class FootstepTrailTest {
	private final CosmeticsFixture f = new CosmeticsFixture();
	private final FootstepTrail trail = new FootstepTrail();
	private final long start = 1_000_000_000L;

	@Test
	public void spacingDoesNotDependOnSamplingFrequencyOrMovementSpeed() {
		List<LocalPoint> fine = walk(8);
		trail.clear();
		List<LocalPoint> coarse = walk(80);
		assertEquals(fine, coarse);
		assertEquals(10, fine.size());
		assertEquals(6528 + 48, fine.get(0).getX());
		assertEquals(6528 + 480, fine.get(9).getX());
	}

	private List<LocalPoint> walk(int increment) {
		move(6528, 6528, start);
		for (int distance = increment; distance <= 480; distance += increment) {
			move(6528 + distance, 6528, start + distance * 1_000_000L);
		}
		List<LocalPoint> result = new ArrayList<>();
		trail.marks.forEach(mark -> result.add(mark.location));
		return result;
	}

	@Test
	public void marksRetainLandingDirectionWhenPlayerTurnsAndStandstillCreatesNone() {
		move(6528, 6528, start);
		move(6576, 6528, start + 100_000_000L);
		FootstepTrail.Mark east = trail.marks.peekFirst();
		move(6576, 6576, start + 200_000_000L);
		FootstepTrail.Mark north = trail.marks.peekLast();
		assertEquals(1, east.dx, .0001);
		assertEquals(0, east.dy, .0001);
		assertEquals(0, north.dx, .0001);
		assertEquals(1, north.dy, .0001);
		assertEquals(0, east.step % 2);
		assertEquals(1, north.step % 2);
		when(f.local.getCurrentOrientation()).thenReturn(1024);
		move(6576, 6576, start + 300_000_000L);
		assertEquals(2, trail.marks.size());
		assertEquals(1, east.dx, .0001);
	}

	@Test
	public void lifetimeCapAndTeleportPlaneOrWorldTransitionsCannotLeaveStrayMarks() {
		when(f.config.fxTrailSpacing()).thenReturn(12);
		when(f.config.fxTrailLifetime()).thenReturn(5000);
		move(6528, 6528, start);
		for (int i = 1; i <= 120; i++) { move(6528 + i * 12, 6528, start + i * 20_000_000L); }
		assertEquals(FootstepTrail.MAX_MARKS, trail.marks.size());
		move(10000, 6528, start + 2_500_000_000L);
		assertTrue(trail.marks.isEmpty());
		move(10048, 6528, start + 2_600_000_000L);
		assertFalse(trail.marks.isEmpty());
		when(f.local.getWorldLocation()).thenReturn(new WorldPoint(3200, 3200, 1));
		move(10060, 6528, start + 2_700_000_000L);
		assertTrue(trail.marks.isEmpty());
		move(10108, 6528, start + 2_800_000_000L);
		when(f.local.getLocalLocation()).thenReturn(new LocalPoint(10108, 6528, 9));
		trail.sample(f.client, f.local, start + 2_900_000_000L, f.config);
		assertTrue(trail.marks.isEmpty());
	}

	@Test
	public void stopsEmittingWhenMovementFilterExcludesPlayerButOldMarksFadeNormally() {
		when(f.config.fxTrailMovement()).thenReturn(TrailMovement.RUN_ONLY);
		move(6528, 6528, start);
		move(6576, 6528, start + 100_000_000L);
		assertTrue(trail.marks.isEmpty());
		when(f.local.getPoseAnimation()).thenReturn(7);
		move(6624, 6528, start + 200_000_000L);
		assertEquals(1, trail.marks.size());
		when(f.local.getPoseAnimation()).thenReturn(1);
		move(6672, 6528, start + 300_000_000L);
		assertEquals(1, trail.marks.size());
		when(f.config.fxTrailLifetime()).thenReturn(300);
		move(6672, 6528, start + 510_000_000L);
		assertTrue(trail.marks.isEmpty());
	}

	private void move(int x, int y, long now) {
		when(f.local.getLocalLocation()).thenReturn(new LocalPoint(x, y, WorldView.TOPLEVEL));
		trail.sample(f.client, f.local, now, f.config);
	}
}
