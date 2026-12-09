package com.revalclan;

import com.revalclan.combat.KillTracker;
import com.revalclan.session.SessionTracker;
import com.revalclan.notifiers.DeathNotifier;
import com.revalclan.notifiers.DetailedKillNotifier;
import com.revalclan.notifiers.DiaryNotifier;
import com.revalclan.notifiers.LevelNotifier;
import com.revalclan.notifiers.LootNotifier;
import com.revalclan.util.ClanMembership;
import com.revalclan.util.RaidPartyTracker;
import net.runelite.api.GameState;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.GameStateChanged;
import java.util.concurrent.CompletableFuture;
import net.runelite.client.events.ClientShutdown;
import okhttp3.OkHttpClient;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

@RunWith(MockitoJUnitRunner.class)
public class RevalClanPluginTest {
	@Mock private SessionTracker sessions;
	@Mock private DiaryNotifier diaryNotifier;
	@Mock private LevelNotifier levelNotifier;
	@Mock private RaidPartyTracker raidPartyTracker;
	@Mock private KillTracker killTracker;
	@Mock private LootNotifier lootNotifier;
	@Mock private DeathNotifier deathNotifier;
	@Mock private DetailedKillNotifier detailedKillNotifier;
	@Mock private ClanMembership clanMembership;
	@Mock private net.runelite.client.callback.ClientThread clientThread;
	@InjectMocks private RevalClanPlugin plugin;

	@Test public void gracefulExitRegistersThePersistenceBarrier() {
		CompletableFuture<Void> flushed = new CompletableFuture<>();
		when(sessions.flush()).thenReturn(flushed);
		ClientShutdown event = new ClientShutdown();
		plugin.onClientShutdown(event);
		assertTrue(event.getTasks().contains(flushed));
	}

	@Test public void closingTheClientSendsHeldLootAndWaitsForIt() {
		when(sessions.flush()).thenReturn(CompletableFuture.completedFuture(null));
		doAnswer(call -> { ((Runnable) call.getArgument(0)).run(); return null; }).when(clientThread).invoke(any(Runnable.class));
		CompletableFuture<com.google.gson.JsonObject> delivery = new CompletableFuture<>();
		when(lootNotifier.flushPending()).thenReturn(java.util.List.of(delivery));
		ClientShutdown event = new ClientShutdown();
		plugin.onClientShutdown(event);
		assertEquals(2, event.getTasks().size());
		CompletableFuture<?> heldLoot = (CompletableFuture<?>) new java.util.ArrayList<>(event.getTasks()).get(1);
		assertFalse("Waits for the held loot's delivery", heldLoot.isDone());
		delivery.complete(null);
		assertTrue(heldLoot.isDone());
	}

	@Test public void pluginHttpPolicySharesRuneLiteResources() {
		OkHttpClient shared = new OkHttpClient();
		OkHttpClient derived = plugin.provideHttpClient(shared);
		assertSame(shared.dispatcher(), derived.dispatcher());
		assertSame(shared.connectionPool(), derived.connectionPool());
		assertEquals(30_000, derived.callTimeoutMillis());
	}

	@Test public void hoppingClearsLevelBaselinesBeforeNewWorldStatsArrive() {
		GameStateChanged event = new GameStateChanged();
		event.setGameState(GameState.HOPPING);
		plugin.onGameStateChanged(event);
		verify(levelNotifier).reset();
	}

	@Test public void archivePracticeKillsCountNowhereWhileOrdinaryKillsCountEverywhere() {
		ActorDeath death = new ActorDeath(null);
		KillTracker.KillData kill = mock(KillTracker.KillData.class);
		when(killTracker.onActorDeath(death)).thenReturn(kill);
		when(clanMembership.isMember()).thenReturn(true);
		when(raidPartyTracker.isArchivePractice()).thenReturn(true);
		plugin.onActorDeath(death);
		verify(sessions, never()).addKill(any());
		verify(detailedKillNotifier, never()).onKill(any());
		when(raidPartyTracker.isArchivePractice()).thenReturn(false);
		plugin.onActorDeath(death);
		verify(sessions).addKill(any());
		verify(detailedKillNotifier).onKill(kill);
	}
}
