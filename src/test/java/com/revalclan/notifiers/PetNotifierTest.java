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
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.ScriptID;
import net.runelite.api.WorldType;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.client.game.ItemManager;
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
	@Mock private ItemManager itemManager;
	@Mock private Player localPlayer;
	@InjectMocks private PetNotifier pets;
	private int dropCounter;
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
		when(localPlayer.getName()).thenReturn("Alice");
		when(localPlayer.getWorldLocation()).thenReturn(new WorldPoint(0, 0, 0));
		when(webhooks.sendDataAsync(anyMap())).thenAnswer(invocation -> {
			sent.add(new HashMap<>(invocation.<Map<String, Object>>getArgument(0)));
			return new CompletableFuture<>();
		});
	}

	private void ticks(int count) {
		for (int i = 0; i < count; i++) pets.onGameTick();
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

	@Test public void readsTheSomethingSpecialLineWithOrWithoutPronounAndChannelPrefix() {
		for (String line : new String[] {
			"Alice feels like acquired something special: Abyssal orphan",
			"Alice feels like she's acquired something special: Abyssal orphan",
			"[Reval] Alice feels like they've acquired something special: Abyssal orphan",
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

	// ---- Physical evidence when no line names it ----

	@Test public void namesANewFollower() {
		NPC old = mock(NPC.class);
		when(old.getId()).thenReturn(1);
		NPC chick = mock(NPC.class);
		when(chick.getId()).thenReturn(4002);
		when(chick.getName()).thenReturn("Chompy chick");
		when(client.getFollower()).thenReturn(old);
		pets.onChatMessage(FOLLOW);
		when(client.getFollower()).thenReturn(chick);
		assertEquals("Chompy chick", only().get("petName"));
	}

	@Test public void namesThePetThatAppearedInTheBackpack() {
		ItemContainer inventory = mock(ItemContainer.class);
		when(client.getItemContainer(InventoryID.INV)).thenReturn(inventory);
		ItemComposition gull = mock(ItemComposition.class);
		when(gull.getName()).thenReturn("Gull");
		ItemComposition rock = mock(ItemComposition.class);
		when(rock.getName()).thenReturn("Pet rock");
		when(itemManager.getItemComposition(31285)).thenReturn(gull);
		when(itemManager.getItemComposition(3695)).thenReturn(rock);
		when(inventory.getItems()).thenReturn(new Item[] {new Item(3695, 1)});
		pets.onChatMessage(BACKPACK);
		when(inventory.getItems()).thenReturn(new Item[] {new Item(3695, 1), new Item(31285, 1)});
		assertEquals("Gull", only().get("petName"));
	}

	@Test public void aDuplicateNeverTakesItsNameFromTheFollower() {
		NPC chick = mock(NPC.class);
		when(chick.getId()).thenReturn(4002);
		when(chick.getName()).thenReturn("Chompy chick");
		pets.onChatMessage(WOULD);
		when(client.getFollower()).thenReturn(chick);
		assertNull(only().get("petName"));
	}

	@Test public void parsesMilestones() {
		assertEquals("4,001 kills", PetNotifier.parseMilestone("4,001 kills."));
		assertEquals("38 killcount", PetNotifier.parseMilestone("38 killcount from Zulrah."));
		assertNull(PetNotifier.parseMilestone("killcount."));
		assertNull(PetNotifier.parseMilestone(null));
	}
}
