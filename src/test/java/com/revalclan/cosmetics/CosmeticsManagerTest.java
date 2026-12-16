package com.revalclan.cosmetics;

import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.NpcDespawned;
import net.runelite.client.events.ConfigChanged;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public class CosmeticsManagerTest {
	private CosmeticsFixture f;

	@Before
	public void setUp() { f = new CosmeticsFixture(); }

	@Test
	public void disabledByDefaultAndDoesNoActorWorkWhileDisabled() {
		boolean enabledByDefault = new com.revalclan.RevalClanConfig() {}.fxEnabled();
		assertFalse(enabledByDefault);
		when(f.config.fxEnabled()).thenReturn(enabledByDefault);
		f.manager.startUp();
		f.manager.onClientTick(new ClientTick());
		assertEquals(0, f.targetCount());
		verify(f.local, never()).createSpotAnim(anyInt(), anyInt(), anyInt(), anyInt());
	}

	@Test
	public void selectsOnlyNamedNearbyPlayersAndCapsCrowds() {
		StringBuilder names = new StringBuilder();
		for (int i = 0; i < 12; i++) {
			f.player("Guest " + i, 6550 + i * 20);
			names.append("GUEST ").append(i).append(',');
		}
		Player far = f.player("Far away", 10000);
		f.player("Unlisted", 6540);
		when(f.config.fxPlayers()).thenReturn(names + "Far away");
		f.manager.startUp();
		assertEquals(8, f.targetCount());
		assertFalse(f.manager.eligible(far));
		when(f.config.fxPlayers()).thenReturn("  gUeSt 2, guest 2, Far away,,");
		f.manager.onGameTick(new GameTick());
		assertEquals(2, f.targetCount());
	}

	@Test
	public void followerReplacementAndDespawnRemoveNativeEffects() {
		NPC pet = mock(NPC.class);
		f.actor(pet, 6550);
		when(f.client.getFollower()).thenReturn(pet);
		when(f.config.fxPetNative()).thenReturn(NativeEffect.STARS);
		f.manager.startUp();
		f.manager.onClientTick(new ClientTick());
		assertEquals(2, f.targetCount());
		verify(pet).createSpotAnim(ActorEffect.SLOT, NativeEffect.STARS.id(), 0, 0);
		NPC replacement = mock(NPC.class);
		f.actor(replacement, 6550);
		when(f.client.getFollower()).thenReturn(replacement);
		f.manager.onGameTick(new GameTick());
		verify(pet).removeSpotAnim(ActorEffect.SLOT);
		f.manager.onClientTick(new ClientTick());
		f.manager.onNpcDespawned(new NpcDespawned(replacement));
		verify(replacement).removeSpotAnim(ActorEffect.SLOT);
		assertEquals(1, f.targetCount());
	}

	@Test
	public void logoutLoadingAndHoppingClearStateAndLoginCanRebuild() {
		when(f.config.fxPlayerNative()).thenReturn(NativeEffect.FLAMES);
		for (GameState state : new GameState[]{GameState.LOGIN_SCREEN, GameState.LOADING, GameState.HOPPING}) {
			f.manager.startUp();
			f.manager.onClientTick(new ClientTick());
			GameStateChanged event = new GameStateChanged();
			event.setGameState(state);
			f.manager.onGameStateChanged(event);
			assertEquals(0, f.targetCount());
			assertNull(f.local.getSpotAnims().get(ActorEffect.SLOT));
		}
		f.manager.onGameTick(new GameTick());
		assertEquals(1, f.targetCount());
	}

	@Test
	public void disablingAndShuttingDownCleanUpAndPreventReappearance() {
		when(f.config.fxPlayerNative()).thenReturn(NativeEffect.FLAMES);
		f.manager.startUp();
		f.manager.onClientTick(new ClientTick());
		when(f.config.fxEnabled()).thenReturn(false);
		ConfigChanged event = new ConfigChanged();
		event.setGroup("revalclan");
		event.setKey("fxEnabled");
		f.manager.onConfigChanged(event);
		assertEquals(0, f.targetCount());
		assertNull(f.local.getSpotAnims().get(ActorEffect.SLOT));
		when(f.config.fxEnabled()).thenReturn(true);
		f.manager.onConfigChanged(event);
		f.manager.onClientTick(new ClientTick());
		f.manager.shutDown();
		f.manager.onGameTick(new GameTick());
		assertEquals(0, f.targetCount());
		assertNull(f.local.getSpotAnims().get(ActorEffect.SLOT));
	}

	@Test
	public void transformationsAndDeathAreExcluded() {
		f.manager.startUp();
		when(f.local.getPlayerComposition().getTransformedNpcId()).thenReturn(123);
		f.manager.onGameTick(new GameTick());
		assertEquals(0, f.targetCount());
		when(f.local.getPlayerComposition().getTransformedNpcId()).thenReturn(-1);
		when(f.local.isDead()).thenReturn(true);
		f.manager.onGameTick(new GameTick());
		assertEquals(0, f.targetCount());
	}

	@Test
	public void presetUsesThemeShapesButPreservesFineTuning() {
		f.manager.onCommandExecuted(new CommandExecuted("revalfx", new String[]{"druid"}));
		verify(f.configManager).setConfiguration("revalclan", "fxTheme", EffectTheme.DRUID);
		verify(f.configManager).setConfiguration("revalclan", "fxAura", AuraStyle.LEAF_VORTEX);
		verify(f.configManager).setConfiguration("revalclan", "fxTrailStyle", TrailStyle.ROOTS);
		verify(f.configManager, never()).setConfiguration(eq("revalclan"), eq("fxTrailSpacing"), any(Object.class));
		verify(f.configManager, never()).setConfiguration(eq("revalclan"), eq("fxAuraRadius"), any(Object.class));
		verify(f.configManager, never()).setConfiguration(eq("revalclan"), eq("fxTrailColor"), any(Object.class));
	}

	@Test
	public void auraCommandCannotAccidentallyChangeTrailOrTheme() {
		f.manager.onCommandExecuted(new CommandExecuted("revalfx", new String[]{"aura", "rune", "ring"}));
		verify(f.configManager).setConfiguration("revalclan", "fxAura", AuraStyle.RUNE_RING);
		verifyNoMoreInteractions(f.configManager);
	}
}
