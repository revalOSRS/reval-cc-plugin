package com.revalclan.session;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.revalclan.util.ClanMembership;
import com.revalclan.util.WebhookService;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.EnumSet;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public class SessionTrackerTest {
	private final SessionStore store = mock(SessionStore.class);
	private final Client client = mock(Client.class);
	private final ClientThread clientThread = mock(ClientThread.class);
	private final WebhookService webhooks = mock(WebhookService.class);
	private final ClanMembership membership = mock(ClanMembership.class);
	private final Queue<Runnable> tasks = new ArrayDeque<>();
	private final CompletableFuture<List<SessionStore.PersistedSession>> read = new CompletableFuture<>();
	private final SessionTracker tracker = new SessionTracker(client, clientThread, new Gson(), webhooks, store, membership);

	@Before public void setUp() {
		when(client.getWorldType()).thenReturn(EnumSet.noneOf(WorldType.class));
		when(store.readAll()).thenReturn(read);
		when(webhooks.sendDataAsync(anyMap())).thenReturn(new CompletableFuture<>());
		doAnswer(invocation -> tasks.add(invocation.getArgument(0))).when(clientThread).invokeLater(any(Runnable.class));
	}

	@Test public void aHopDoesNotCancelLoginRecovery() {
		tracker.startSession();
		tracker.recoverPersistedSessions(123);
		tracker.cutForHop();
		read.complete(List.of(previous()));
		drain();
		verify(webhooks).sendDataAsync(argThat(payload -> "SESSION_SUMMARY".equals(payload.get("eventType"))));
	}

	@Test public void shutdownCancelsRecoveryEvenIfItIsAlreadyQueuedOnTheClientThread() {
		tracker.recoverPersistedSessions(123);
		read.complete(List.of(previous()));
		tracker.shutDown();
		drain();
		verifyNoInteractions(webhooks);
	}

	@Test public void aFailedSummaryCanBeRecoveredAgain() {
		CompletableFuture<JsonObject> delivery = new CompletableFuture<>();
		when(webhooks.sendDataAsync(anyMap())).thenReturn(delivery);
		read.complete(List.of(previous()));
		tracker.recoverPersistedSessions(0);
		drain();
		delivery.completeExceptionally(new IOException("offline"));
		drain();
		tracker.recoverPersistedSessions(0);
		drain();
		verify(webhooks, times(2)).sendDataAsync(anyMap());
		verify(store, never()).delete(anyString());
	}

	@Test public void onlyDefinitiveAcknowledgementsDeleteTheLocalCopy() {
		JsonObject response = new JsonObject();
		response.addProperty("sessionStored", "duplicate");
		tracker.confirmDelivered("acked", response);
		drain();
		verify(store).delete("acked");
	}

	@Test public void heartbeatAndLaterPersistenceUseTheCurrentPlayerName() {
		Player player = mock(Player.class);
		when(client.getLocalPlayer()).thenReturn(player);
		when(player.getName()).thenReturn("Before rename");
		when(membership.isMember()).thenReturn(true);
		tracker.startSession();
		when(player.getName()).thenReturn("After rename");

		for (int tick = 0; tick < 1000; tick++) tracker.onGameTick();
		verify(webhooks).sendDataAsync(argThat(payload ->
			"SESSION_HEARTBEAT".equals(payload.get("eventType"))
				&& "After rename".equals(payload.get("username"))));
		tracker.finalizeSession();
		org.mockito.ArgumentCaptor<SessionStore.PersistedSession> saved =
			org.mockito.ArgumentCaptor.forClass(SessionStore.PersistedSession.class);
		verify(store, atLeastOnce()).write(saved.capture());
		assertEquals("After rename", saved.getValue().username);
	}

	@Test public void failedHeartbeatDoesNotTriggerChangeFetches() {
		when(membership.isMember()).thenReturn(true);
		when(webhooks.sendDataAsync(anyMap())).thenReturn(CompletableFuture.failedFuture(new IOException("offline")));
		Consumer<JsonObject> changes = mock(Consumer.class);
		tracker.setOnHeartbeatResponse(changes);
		tracker.startSession();

		for (int tick = 0; tick < 1000; tick++) tracker.onGameTick();
		drain();
		verify(webhooks).sendDataAsync(anyMap());
		verifyNoInteractions(changes);
	}

	@Test public void aQueuedHeartbeatReplyCannotRefreshTheNextLogin() {
		when(membership.isMember()).thenReturn(true);
		CompletableFuture<JsonObject> delivery = new CompletableFuture<>();
		when(webhooks.sendDataAsync(anyMap())).thenReturn(delivery);
		Consumer<JsonObject> changes = mock(Consumer.class);
		tracker.setOnHeartbeatResponse(changes);
		tracker.startSession();
		for (int tick = 0; tick < 1000; tick++) tracker.onGameTick();
		delivery.complete(new JsonObject());
		tracker.reset();
		tracker.startSession();

		drain();
		verifyNoInteractions(changes);
	}

	@Test public void leavingAnotherWorldTypeStartsFromTheNewWorldsStats() {
		when(client.getWorldType()).thenReturn(EnumSet.of(WorldType.MEMBERS, WorldType.PVP_ARENA));
		stats(273_742);
		tracker.startSession();
		tracker.cutForHop();

		when(client.getWorldType()).thenReturn(EnumSet.of(WorldType.MEMBERS));
		tracker.startSession(); // still holding the arena's stats
		stats(14_252_713);
		tracker.onStatChanged();
		tracker.onGameTick();

		assertEquals(14_252_713, startXp(tracker.finalizeSession()));
	}

	@Test public void aHopBetweenRegularWorldsKeepsTheLoginSnapshot() {
		when(client.getWorldType()).thenReturn(EnumSet.of(WorldType.MEMBERS));
		stats(1_000_000);
		tracker.startSession();
		tracker.cutForHop();

		tracker.startSession();
		stats(1_000_500);
		tracker.onStatChanged();
		tracker.onGameTick();

		assertEquals(1_000_000, startXp(tracker.finalizeSession()));
	}

	@Test public void aCounterThatArrivesLateDoesNotCountItsLifetimeAsSessionGain() {
		stats(1_000_000);
		tracker.startSession();
		when(client.getVarpValue(VarPlayerID.TRACKING_MONSTERS_KILLED)).thenReturn(5_000);
		tracker.onGameTick(); // logs chopped still 0
		when(client.getVarpValue(VarPlayerID.TRACKING_LOGS_CHOPPED)).thenReturn(48_000);
		when(client.getVarbitValue(VarbitID.TRACKING_HIGHEST_HIT)).thenReturn(87);
		tracker.onGameTick();

		java.util.Map<String, Object> summary = tracker.finalizeSession();
		assertEquals(48_000, counter(summary, "countersStart", "logsChopped"));
		assertEquals(48_000, counter(summary, "countersEnd", "logsChopped"));
		assertEquals(87, counter(summary, "countersEnd", "highestHit"));
	}

	@Test public void aCounterFirstMovedAfterSettlingCountsAsSessionGain() {
		stats(1_000_000);
		tracker.startSession();
		when(client.getVarpValue(VarPlayerID.TRACKING_MONSTERS_KILLED)).thenReturn(5_000);
		for (int tick = 0; tick < 10; tick++) tracker.onGameTick();
		when(client.getVarpValue(VarPlayerID.TRACKING_PLAYERS_KILLED)).thenReturn(1);
		tracker.onGameTick();

		java.util.Map<String, Object> summary = tracker.finalizeSession();
		assertEquals(0, counter(summary, "countersStart", "playersKilled"));
		assertEquals(1, counter(summary, "countersEnd", "playersKilled"));
	}

	@Test public void aHeartbeatRightAfterAHopCarriesNoUnsettledCounterStart() {
		when(membership.isMember()).thenReturn(true);
		stats(1_000_000);
		tracker.startSession();
		for (int tick = 0; tick < 999; tick++) tracker.onGameTick();
		tracker.cutForHop();
		tracker.startSession();
		when(client.getVarpValue(VarPlayerID.TRACKING_MONSTERS_KILLED)).thenReturn(5_000);
		tracker.onGameTick(); // heartbeat due on this tick; logs chopped still 0

		verify(webhooks).sendDataAsync(argThat(payload ->
			"SESSION_HEARTBEAT".equals(payload.get("eventType"))
				&& !((java.util.Map<?, ?>) payload.get("sessionSummary")).containsKey("countersStart")));
	}

	@Test public void killsStopAddingNewNamesAtTheCap() {
		stats(1_000_000);
		tracker.startSession();
		for (int i = 0; i < 600; i++) tracker.addKill("Npc " + i);
		tracker.addKill("Npc 0");

		java.util.Map<String, Object> summary = tracker.finalizeSession();
		java.util.Map<?, ?> kills = (java.util.Map<?, ?>) summary.get("kills");
		assertEquals(500, kills.size());
		assertEquals(2, kills.get("Npc 0"));
	}

	@SuppressWarnings("unchecked")
	private static int counter(java.util.Map<String, Object> summary, String side, String key) {
		return ((java.util.Map<String, Integer>) summary.get(side)).get(key);
	}

	private void stats(int attackXp) {
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.getSkillExperience(any(Skill.class))).thenReturn(0);
		when(client.getSkillExperience(Skill.ATTACK)).thenReturn(attackXp);
		when(client.getOverallExperience()).thenReturn((long) attackXp);
	}

	@SuppressWarnings("unchecked")
	private static int startXp(java.util.Map<String, Object> summary) {
		java.util.Map<String, Object> snapshot = (java.util.Map<String, Object>) summary.get("startSnapshot");
		java.util.Map<String, java.util.Map<String, Object>> skills = (java.util.Map<String, java.util.Map<String, Object>>) snapshot.get("skills");
		return (Integer) skills.get("attack").get("xp");
	}

	private SessionStore.PersistedSession previous() {
		SessionStore.PersistedSession session = SessionStoreTest.session("previous");
		session.member = true;
		return session;
	}
	private void drain() { while (!tasks.isEmpty()) tasks.remove().run(); }
}
