package com.revalclan.notifiers;

import com.revalclan.collectionlog.GreenlogCounterSnapshot;
import com.revalclan.session.SessionState;
import com.revalclan.util.ClanMembership;
import com.revalclan.util.EventFilterManager;
import com.revalclan.util.WebhookService;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.client.events.NpcLootReceived;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.http.api.loottracker.LootRecordType;
import java.util.Collections;
import net.runelite.api.Player;
import net.runelite.api.ScriptID;
import net.runelite.api.WorldType;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.VarClientID;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@RunWith(MockitoJUnitRunner.Silent.class)
public class PetNotifierTest {
	private static final String FOLLOW = "You have a funny feeling like you're being followed.";
	private static final String BACKPACK = "You feel something weird sneaking into your backpack.";
	private static final String WOULD = "You have a funny feeling like you would have been followed...";

	@Mock private Client client;
	@Mock private ClanMembership membership;
	@Mock private EventFilterManager filters;
	@Mock private GreenlogCounterSnapshot counters;
	@Mock private WebhookService webhooks;
	@Mock private Player localPlayer;
	@InjectMocks private PetNotifier pets;
	private int dropCounter;
	private int clientTick = 1000;
	private final List<Map<String, Object>> sent = new ArrayList<>();

	@Before public void setUp() {
		when(filters.getFilters()).thenReturn(new EventFilterManager.EventFilters());
		doAnswer(invocation -> {
			Map<String, Object> payload = invocation.getArgument(0);
			payload.put("greenlogCounters", dropCounter);
			return null;
		}).when(counters).attachTo(anyMap(), isNull());
		when(membership.isMember()).thenReturn(true);
		when(client.getWorldType()).thenReturn(EnumSet.noneOf(WorldType.class));
		when(client.getLocalPlayer()).thenReturn(localPlayer);
		when(client.getTickCount()).thenAnswer(invocation -> clientTick);
		when(localPlayer.getName()).thenReturn("Alice");
		when(localPlayer.getWorldLocation()).thenReturn(new WorldPoint(0, 0, 0));
		when(webhooks.sendDataAsync(anyMap())).thenAnswer(invocation -> {
			sent.add(new HashMap<>(invocation.<Map<String, Object>>getArgument(0)));
			return new CompletableFuture<>();
		});
	}

	private void ticks(int count) {
		for (int i = 0; i < count; i++) {
			clientTick++;
			pets.onGameTick();
		}
	}

	/** Run long enough for any pending drop to go out. */
	private Map<String, Object> only() {
		ticks(PetNotifier.MAX_TICKS_WAIT + 2);
		assertEquals("one PET event", 1, sent.size());
		return sent.get(0);
	}

	@Test public void aDelayedPetNameKeepsTheDropTicksCounters() {
		dropCounter = 123;
		pets.onChatMessage(FOLLOW);
		pets.onGameTick();
		dropCounter = 999;
		Map<String, Object> pet = only();

		assertEquals(123, pet.get("greenlogCounters"));
		assertEquals("PET", pet.get("eventType"));
		assertNull(pet.get("petName"));
	}

	@Test public void logoutDropsThePendingPetAndItsCounterSnapshot() {
		SessionState session = new SessionState();
		pets.registerSessionState(session);
		pets.onChatMessage(FOLLOW);
		pets.onGameTick();
		verify(counters).attachTo(anyMap(), isNull());

		session.reset();
		ticks(20);

		verifyNoInteractions(webhooks);
	}

	// ---- Clan broadcasts since the 2026-11-18 update: pronoun stripped ----

	@Test public void namesADuplicateFromTheBroadcastWithoutAPronoun() {
		pets.onChatMessage(WOULD);
		pets.onClanNotification("Alice has a funny feeling like would have been followed: Chompy chick at 4,001 kills.");
		Map<String, Object> pet = only();

		assertEquals("Chompy chick", pet.get("petName"));
		assertEquals("4,001 kills", pet.get("killCount"));
		assertEquals(false, pet.get("obtained"));
	}

	@Test public void stillReadsTheOlderPronounWording() {
		String[][] cases = {
			{FOLLOW, "Alice has a funny feeling like she's being followed: Gull at 123 kills.", "Gull", "123 kills"},
			{WOULD, "Alice has a funny feeling like he would have been followed: Herbi at 500 kills.", "Herbi", "500 kills"},
			{BACKPACK, "Alice feels something weird sneaking into their backpack: Heron at 8,426,283 XP.", "Heron", "8,426,283 XP"},
			{FOLLOW, "Alice has a funny feeling like being followed: Maggot marquess at 35 kills from Maggot King.", "Maggot marquess", "35 kills"},
			{BACKPACK, "Alice feels something weird sneaking into backpack: Pet snakeling at 38 killcount from Zulrah.", "Pet snakeling", "38 killcount"},
		};
		for (String[] c : cases) {
			sent.clear();
			pets.reset();
			pets.onChatMessage(c[0]);
			pets.onClanNotification(c[1]);
			Map<String, Object> pet = only();
			assertEquals(c[1], c[2], pet.get("petName"));
			assertEquals(c[1], c[3], pet.get("killCount"));
		}
	}

	@Test public void splitsTheSourceFromTheNameAndDropsACountWithNoNumber() {
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Huberte from Hueycoatl.");
		Map<String, Object> pet = only();
		assertEquals("Huberte", pet.get("petName"));
		assertNull(pet.get("killCount"));

		sent.clear();
		pets.onChatMessage(WOULD);
		pets.onClanNotification("Alice has a funny feeling like would have been followed: Orion at completions.");
		pet = only();
		assertEquals("Orion", pet.get("petName"));
		assertNull("a stripped count is no milestone", pet.get("killCount"));
	}

	@Test public void readsTheSomethingSpecialLineWithOrWithoutPronoun() {
		for (String line : new String[] {
			"Alice feels like acquired something special: Abyssal orphan",
			"Alice feels like she's acquired something special: Abyssal orphan",
		}) {
			sent.clear();
			pets.onChatMessage(FOLLOW);
			pets.onClanNotification(line);
			assertEquals(line, "Abyssal orphan", only().get("petName"));
		}
	}

	@Test public void keepsAPetsOwnFinalPeriod() {
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like he's being followed: Vet'ion jr.");
		assertEquals("Vet'ion jr.", only().get("petName"));
	}

	@Test public void matchesTheLocalPlayerByJagexName() {
		when(localPlayer.getName()).thenReturn("alice_smith");
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice Smith has a funny feeling like being followed: Rocky at 5,850,317 XP.");
		assertEquals("Rocky", only().get("petName"));
	}

	@Test public void ignoresAnotherPlayersBroadcast() {
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Bob has a funny feeling like being followed: Gull at 123 kills.");
		Map<String, Object> pet = only();
		assertNull(pet.get("petName"));
		assertNull(pet.get("killCount"));
	}

	@Test public void aBroadcastAloneSendsNothing() {
		pets.onClanNotification("Alice has a funny feeling like being followed: Gull at 123 kills.");
		ticks(20);
		assertTrue(sent.isEmpty());
	}

	// ---- Order and timing ----

	@Test public void usesABroadcastThatArrivedJustBeforeThePersonalMessage() {
		pets.onClanNotification("Alice has a funny feeling like would have been followed: Dom at 77 kills.");
		pets.onGameTick();
		pets.onChatMessage(WOULD);
		Map<String, Object> pet = only();
		assertEquals("Dom", pet.get("petName"));
		assertEquals("77 kills", pet.get("killCount"));
	}

	@Test public void forgetsEvidenceOlderThanTheLookback() {
		pets.onChatMessage("Untradeable drop: Gull");
		ticks(PetNotifier.LOOKBACK_TICKS + 1);
		pets.onChatMessage(FOLLOW);
		assertNull(only().get("petName"));
	}

	@Test public void usesAnItemLineThatArrivedBeforeThePersonalMessage() {
		pets.onChatMessage("New item added to your collection log: Gull");
		pets.onChatMessage(FOLLOW);
		assertEquals("Gull", only().get("petName"));
	}

	@Test public void waitsBrieflyForTheBroadcastCountAfterAnItemLine() {
		pets.onChatMessage(FOLLOW);
		pets.onChatMessage("Untradeable drop: Gull");
		ticks(PetNotifier.MILESTONE_WAIT - 1);
		assertTrue(sent.isEmpty());
		pets.onClanNotification("Alice has a funny feeling like being followed: Gull at 123 kills.");
		Map<String, Object> pet = only();
		assertEquals("Gull", pet.get("petName"));
		assertEquals("123 kills", pet.get("killCount"));
	}

	@Test public void sendsTheNamedPetWithoutACountWhenNoBroadcastComes() {
		pets.onChatMessage(FOLLOW);
		pets.onChatMessage("Untradeable drop: Gull");
		ticks(PetNotifier.MILESTONE_WAIT);
		assertEquals(1, sent.size());
		assertEquals("Gull", sent.get(0).get("petName"));
	}

	@Test public void ignoresItemLinesThatAreNotPets() {
		pets.onChatMessage(FOLLOW);
		pets.onChatMessage("Untradeable drop: Pet rock");
		assertNull(only().get("petName"));
	}

	@Test public void twoPetsCloseTogetherAreTwoEventsWithTheirOwnNames() {
		dropCounter = 123;
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Gull at 123 kills.");
		pets.onChatMessage(WOULD);
		dropCounter = 999;
		pets.onClanNotification("Alice has a funny feeling like would have been followed: Chompy chick.");
		ticks(PetNotifier.MAX_TICKS_WAIT + 2);

		assertEquals(2, sent.size());
		assertEquals("Gull", sent.get(0).get("petName"));
		assertEquals("123 kills", sent.get(0).get("killCount"));
		assertEquals(true, sent.get(0).get("obtained"));
		assertEquals("Chompy chick", sent.get(1).get("petName"));
		assertNull(sent.get(1).get("killCount"));
		assertEquals(false, sent.get(1).get("obtained"));
	}

	// ---- First pet sent to Probita ("would have been followed" but a new log slot) ----

	@Test public void aNewCollectionLogSlotMakesAWouldHaveBeenPetAFirstCopy() {
		pets.onChatMessage(WOULD);
		pets.onChatMessage("New item added to your collection log: Chompy chick");
		Map<String, Object> pet = only();
		assertEquals("Chompy chick", pet.get("petName"));
		assertEquals(true, pet.get("obtained"));
	}

	@Test public void theClanCollectionLogLineAlsoNamesIt() {
		pets.onChatMessage(WOULD);
		pets.onClanNotification("Alice received a new collection log item: Chompy chick (1,234/1,698)");
		Map<String, Object> pet = only();
		assertEquals("Chompy chick", pet.get("petName"));
		assertEquals(true, pet.get("obtained"));
	}

	@Test public void theCollectionLogPopupNamesIt() {
		when(client.getVarcStrValue(VarClientID.NOTIFICATION_TITLE)).thenReturn("Collection log");
		when(client.getVarcStrValue(VarClientID.NOTIFICATION_MAIN)).thenReturn("New item:<br><col=ff0000>Gull</col>");
		pets.onChatMessage(FOLLOW);
		pets.onScript(ScriptID.NOTIFICATION_START);
		pets.onScript(ScriptID.NOTIFICATION_DELAY);
		assertEquals("Gull", only().get("petName"));
	}

	@Test public void otherPopupsNameNothing() {
		when(client.getVarcStrValue(VarClientID.NOTIFICATION_TITLE)).thenReturn("Combat Task Completed!");
		when(client.getVarcStrValue(VarClientID.NOTIFICATION_MAIN)).thenReturn("New item: Gull");
		pets.onChatMessage(FOLLOW);
		pets.onScript(ScriptID.NOTIFICATION_START);
		pets.onScript(ScriptID.NOTIFICATION_DELAY);
		assertNull(only().get("petName"));
	}

	// ---- Broadcasts as text templates (since the 2026-11-18 game update) ----

	@Test public void readsATemplatedBroadcastWithItsCount() {
		when(localPlayer.getName()).thenReturn("z 0nk");
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("<img=2>z\u00A00nk has a funny feeling like <switch,int_1,he's,she's,they're> being followed:"
			+ " Dom at <int_0=5107><int_0:spacer> levels from Doom of Mokhaiotl.");
		Map<String, Object> pet = only();
		assertEquals("Dom", pet.get("petName"));
		assertEquals("5,107 levels", pet.get("killCount"));
	}

	@Test public void readsABroadcastWhoseTagsLeftDoubleSpaces() {
		pets.onChatMessage(WOULD);
		pets.onClanNotification("Alice has a funny feeling like  would have been followed: Chompy chick at  kills.");
		Map<String, Object> pet = only();
		assertEquals("Chompy chick", pet.get("petName"));
		assertNull(pet.get("killCount"));
	}

	@Test public void expandsTemplateNumbers() {
		assertEquals("Bones (44 coins)", PetNotifier.expandBroadcast("Bones<int_0=44> (<int_0:spacer> coins)"));
		assertEquals("at 12000 XP", PetNotifier.expandBroadcast("at <int_3=12000><int_3> XP"));
		assertEquals("at kills", PetNotifier.expandBroadcast("at <int_0:spacer> kills"));
	}

	@Test public void parsesMilestones() {
		assertEquals("4,001 kills", PetNotifier.parseMilestone("4,001 kills."));
		assertEquals("38 killcount", PetNotifier.parseMilestone("38 killcount from Zulrah."));
		assertNull(PetNotifier.parseMilestone("killcount."));
		assertNull(PetNotifier.parseMilestone(null));
	}

	// ---- Source: where the pet came from ----

	private void npcLoot(String name) {
		NPC npc = mock(NPC.class);
		when(npc.getName()).thenReturn(name);
		pets.onNpcLootReceived(new NpcLootReceived(npc, Collections.emptyList()));
	}

	@Test public void takesTheSourceFromTheBroadcast() {
		pets.onChatMessage(BACKPACK);
		pets.onClanNotification("Alice feels something weird sneaking into backpack: Pet snakeling at 38 killcount from Zulrah.");
		assertEquals("Zulrah", only().get("source"));

		sent.clear();
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Huberte from Hueycoatl.");
		assertEquals("Hueycoatl", only().get("source"));
	}

	@Test public void takesTheSourceFromTheKillOnThePetsTick() {
		npcLoot("Chaos Elemental");
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 120 kills.");
		Map<String, Object> pet = only();
		assertEquals("Pet chaos elemental", pet.get("petName"));
		assertEquals("Chaos Elemental", pet.get("source"));
	}

	@Test public void lootThatLandsATickAfterTheMessageStillCounts() {
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 120 kills.");
		ticks(1);
		npcLoot("Chaos Fanatic");
		assertEquals("Chaos Fanatic", only().get("source"));
	}

	@Test public void broadcastSourceBeatsTheLastKill() {
		npcLoot("Snake");
		pets.onChatMessage(BACKPACK);
		pets.onClanNotification("Alice feels something weird sneaking into backpack: Pet snakeling at 38 killcount from Zulrah.");
		assertEquals("Zulrah", only().get("source"));
	}

	@Test public void aStaleKillIsNotTheSource() {
		npcLoot("Chaos Elemental");
		ticks(PetNotifier.SOURCE_TICKS + 1);
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 120 kills.");
		assertNull(only().get("source"));
	}

	@Test public void lootTrackerNpcLootCountsButOtherLootDoesNot() {
		pets.onLootReceived(new LootReceived("Phosani's Nightmare", 0, LootRecordType.NPC, Collections.emptyList(), 1, null));
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Little nightmare at 300 kills.");
		assertEquals("Phosani's Nightmare", only().get("source"));

		sent.clear();
		ticks(PetNotifier.SOURCE_TICKS + 1);
		pets.onLootReceived(new LootReceived("Chaos Elemental", 0, LootRecordType.EVENT, Collections.emptyList(), 1, null));
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 120 kills.");
		assertNull(only().get("source"));
	}

	@Test public void parsesTheSourceSuffix() {
		assertEquals("Zulrah", PetNotifier.parseSource("38 killcount from Zulrah."));
		assertEquals("Maggot King", PetNotifier.parseSource("35 kills from Maggot King"));
		assertNull(PetNotifier.parseSource("4,001 kills."));
		assertNull(PetNotifier.parseSource(null));
	}

	@Test public void aCountedBroadcastStillWaitsForLateLoot() {
		// The broadcast names the pet and its count on the drop tick but no "from X".
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 120 kills.");
		ticks(1);
		assertTrue("held for the loot window", sent.isEmpty());
		npcLoot("Chaos Fanatic");
		assertEquals("Chaos Fanatic", only().get("source"));
	}

	@Test public void twoDifferentKillsInTheWindowSendNoSource() {
		npcLoot("Chaos Elemental");
		npcLoot("Chaos Fanatic");
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 120 kills.");
		assertNull(only().get("source"));
	}

	@Test public void theSameNpcTwiceIsStillOneSource() {
		npcLoot("Chaos Elemental");
		pets.onLootReceived(new LootReceived("Chaos Elemental", 0, LootRecordType.NPC, Collections.emptyList(), 1, null));
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 120 kills.");
		assertEquals("Chaos Elemental", only().get("source"));
	}

	@Test public void theWindowIsTwoTicksEitherSide() {
		npcLoot("Chaos Elemental");
		ticks(PetNotifier.SOURCE_TICKS);
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 120 kills.");
		assertEquals("Chaos Elemental", only().get("source"));

		sent.clear();
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 120 kills.");
		ticks(PetNotifier.SOURCE_TICKS + 1);
		npcLoot("Chaos Elemental");
		assertNull(only().get("source"));
	}

	@Test public void aBroadcastForAnotherPetDoesNotLendItsSource() {
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 120 kills.");
		pets.onClanNotification("Alice feels something weird sneaking into backpack: Pet snakeling at 38 killcount from Zulrah.");
		Map<String, Object> pet = only();
		assertEquals("Pet chaos elemental", pet.get("petName"));
		assertNull(pet.get("source"));
	}

	@Test public void anEarlyBroadcastSourceExpires() {
		pets.onClanNotification("Alice feels something weird sneaking into backpack: Pet snakeling at 38 killcount from Zulrah.");
		ticks(PetNotifier.LOOKBACK_TICKS + 1);
		pets.onChatMessage(BACKPACK);
		assertNull(only().get("source"));
	}

	@Test public void resetForgetsRecentLoot() {
		npcLoot("Chaos Elemental");
		pets.reset();
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 120 kills.");
		assertNull(only().get("source"));
	}

	@Test public void aSecondPetBeforeTheWindowClosesSendsTheFirstWithoutAnInferredSource() {
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 120 kills.");
		npcLoot("Chaos Elemental");
		ticks(1);
		pets.onChatMessage(BACKPACK);
		pets.onClanNotification("Alice feels something weird sneaking into backpack: Pet snakeling at 38 killcount.");
		ticks(1);
		npcLoot("Zulrah");
		ticks(PetNotifier.MAX_TICKS_WAIT + 2);
		assertEquals(2, sent.size());
		assertNull("first went out with its window still open", sent.get(0).get("source"));
		// The second keeps the earlier loot in its window, so two NPCs: no source rather than a wrong one.
		assertNull(sent.get(1).get("source"));
	}

	@Test public void aHopForgetsLootAndBlocksInferenceForTheDropInFlight() {
		npcLoot("Chaos Elemental");
		pets.onHop();
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 120 kills.");
		assertNull(only().get("source"));

		sent.clear();
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 120 kills.");
		pets.onHop();
		npcLoot("Chaos Fanatic");
		assertNull(only().get("source"));
	}

	@Test public void aBroadcastForAnotherPetDoesNotKeepEarlyEvidenceAlive() {
		pets.onClanNotification("Alice feels something weird sneaking into backpack: Pet snakeling at 38 killcount from Zulrah.");
		ticks(PetNotifier.LOOKBACK_TICKS);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 120 kills.");
		ticks(1);
		pets.onChatMessage(FOLLOW);
		Map<String, Object> pet = only();
		assertNull(pet.get("petName"));
		assertNull(pet.get("source"));
	}

	@Test public void conflictingLootAtExactlyPlusTwoStillCancelsTheSource() {
		npcLoot("Chaos Elemental");
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 120 kills.");
		ticks(PetNotifier.SOURCE_TICKS);
		npcLoot("Chaos Fanatic");
		assertNull(only().get("source"));
	}

	@Test public void aSkillingPetNeverTakesANearbyKill() {
		npcLoot("Goblin");
		pets.onChatMessage(BACKPACK);
		pets.onClanNotification("Alice feels something weird sneaking into backpack: Heron at 8,426,283 XP.");
		assertNull(only().get("source"));

		sent.clear();
		npcLoot("Goblin");
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Phoenix at 500 kills.");
		assertNull(only().get("source"));
	}

	@Test public void aHopForgetsAnEarlyBroadcast() {
		pets.onClanNotification("Alice feels something weird sneaking into backpack: Pet snakeling at 38 killcount from Zulrah.");
		pets.onHop();
		npcLoot("Chaos Elemental");
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 120 kills.");
		Map<String, Object> pet = only();
		assertEquals("Pet chaos elemental", pet.get("petName"));
		assertEquals("Chaos Elemental", pet.get("source"));
	}

	@Test public void logoutSendsANamedPetStillInItsWindowWithoutASource() {
		npcLoot("Chaos Elemental");
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 120 kills.");
		ticks(PetNotifier.SOURCE_TICKS);
		assertTrue(sent.isEmpty());
		pets.flushPending();
		assertEquals(1, sent.size());
		assertEquals("Pet chaos elemental", sent.get(0).get("petName"));
		assertEquals("120 kills", sent.get(0).get("killCount"));
		assertNull(sent.get(0).get("source"));
	}

	@Test public void logoutStillDropsAnUnnamedPet() {
		pets.onChatMessage(FOLLOW);
		pets.flushPending();
		assertTrue(sent.isEmpty());
	}

	@Test public void aKillThePetCannotComeFromIsNotItsSource() {
		npcLoot("Goblin");
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 120 kills.");
		assertNull(only().get("source"));
	}

	@Test public void aSingleBossPetGetsNoInferredSource() {
		npcLoot("Zulrah");
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet snakeling at 38 killcount.");
		assertNull(only().get("source"));
	}

	@Test public void anUnnamedOrUnlistedPetGetsNoInferredSource() {
		npcLoot("Chaos Elemental");
		pets.onChatMessage(FOLLOW);
		assertNull(only().get("source"));
	}

	@Test public void theNextPetsBroadcastDuringTheLootWaitIsKeptForIt() {
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 42 kills.");
		ticks(1);
		pets.onClanNotification("Alice feels something weird sneaking into backpack: Pet snakeling at 10 killcount from Zulrah.");
		pets.onChatMessage(BACKPACK);
		ticks(PetNotifier.MAX_TICKS_WAIT + 2);
		assertEquals(2, sent.size());
		assertEquals("Pet chaos elemental", sent.get(0).get("petName"));
		assertTrue(String.valueOf(sent.get(0).get("killCount")).contains("42"));
		assertNull(sent.get(0).get("source"));
		assertEquals("Pet snakeling", sent.get(1).get("petName"));
		assertTrue(String.valueOf(sent.get(1).get("killCount")).contains("10"));
		assertEquals("Zulrah", sent.get(1).get("source"));
	}

	@Test public void aSecondCountForTheSamePetBelongsToTheNextDrop() {
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 42 kills.");
		ticks(1);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 43 kills from Chaos Elemental.");
		pets.onChatMessage(FOLLOW);
		ticks(PetNotifier.MAX_TICKS_WAIT + 2);
		assertEquals(2, sent.size());
		assertTrue(String.valueOf(sent.get(0).get("killCount")).contains("42"));
		assertNull(sent.get(0).get("source"));
		assertTrue(String.valueOf(sent.get(1).get("killCount")).contains("43"));
		assertEquals("Chaos Elemental", sent.get(1).get("source"));
	}

	@Test public void earlyEvidenceExpiresWhileAnotherDropIsPending() {
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 42 kills.");
		ticks(1);
		pets.onClanNotification("Alice feels something weird sneaking into backpack: Pet snakeling at 10 killcount from Zulrah.");
		ticks(PetNotifier.LOOKBACK_TICKS + 1);
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Baby mole at 300 kills from Giant Mole.");
		ticks(PetNotifier.MAX_TICKS_WAIT + 2);
		assertEquals(2, sent.size());
		assertEquals("Baby mole", sent.get(1).get("petName"));
		assertEquals("Giant Mole", sent.get(1).get("source"));
	}

	@Test public void aSecondBroadcastWithoutACountStillBelongsToTheNextDrop() {
		pets.onChatMessage(FOLLOW);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental at 42 kills.");
		ticks(1);
		pets.onClanNotification("Alice has a funny feeling like being followed: Pet chaos elemental from Chaos Fanatic.");
		pets.onChatMessage(FOLLOW);
		ticks(PetNotifier.MAX_TICKS_WAIT + 2);
		assertEquals(2, sent.size());
		assertNull(sent.get(0).get("source"));
		assertEquals("Pet chaos elemental", sent.get(1).get("petName"));
		assertEquals("Chaos Fanatic", sent.get(1).get("source"));
	}
}
