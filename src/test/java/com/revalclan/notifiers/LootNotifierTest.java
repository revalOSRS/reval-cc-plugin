package com.revalclan.notifiers;

import com.revalclan.collectionlog.CollectionLogManager;
import com.revalclan.collectionlog.GreenlogCounterSnapshot;
import com.revalclan.session.SessionTracker;
import com.revalclan.util.EventFilterManager;
import com.revalclan.util.RaidRewardLedger;
import com.revalclan.util.RaidPartyTracker;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.runelite.api.GameState;
import net.runelite.api.ItemComposition;
import net.runelite.api.NPCComposition;
import net.runelite.api.ScriptEvent;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.events.ServerNpcLoot;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStack;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.http.api.loottracker.LootRecordType;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

@org.junit.runner.RunWith(org.mockito.junit.MockitoJUnitRunner.class)
public class LootNotifierTest {
	@org.mockito.Mock private SessionTracker sessionTracker;
	@org.mockito.Mock private RaidRewardLedger raidRewardLedger;
	@org.mockito.Mock private CollectionLogManager collectionLogManager;
	@org.mockito.Mock private GreenlogCounterSnapshot greenlogCounterSnapshot;
	@org.mockito.Mock private RaidPartyTracker raidPartyTracker;
	@org.mockito.Mock private net.runelite.api.Client client;
	@org.mockito.Mock private com.revalclan.util.WebhookService webhookService;
	@org.mockito.Mock private com.revalclan.util.ClanMembership clanMembership;
	private final List<Map<String, Object>> sent = new ArrayList<>();
	/** Off: payloads are recorded before metadata. On: they go through the production send. */
	private boolean productionSend;
	@org.mockito.InjectMocks private LootNotifier notifier = new LootNotifier() {
		@Override protected void sendNotification(Map<String, Object> data) {
			if (productionSend) super.sendNotification(data);
			else sent.add(data);
		}
	};
	@Before public void setup() {
		notifier.filterManager = new EventFilterManager(mock(okhttp3.OkHttpClient.class), new com.google.gson.Gson());
		notifier.itemManager = mock(ItemManager.class);
		ItemComposition item = mock(ItemComposition.class);
		when(item.getName()).thenReturn("Dragon claws");
		when(notifier.itemManager.getItemPrice(anyInt())).thenReturn(2_000_000L);
		when(notifier.itemManager.getItemComposition(anyInt())).thenReturn(item);
		lenient().when(client.getWorldType()).thenReturn(java.util.EnumSet.noneOf(net.runelite.api.WorldType.class));
	}

	private void ticks(int count) {
		for (int tick = 0; tick < count; tick++) notifier.onGameTick();
	}

	private void loot(String source) {
		LootReceived event = mock(LootReceived.class);
		when(event.getName()).thenReturn(source);
		when(event.getType()).thenReturn(LootRecordType.EVENT);
		when(event.getItems()).thenReturn(List.of(new ItemStack(13652, 1)));
		when(raidRewardLedger.record(eq(source), anyCollection())).thenReturn(true);
		notifier.onLootReceived(event);
	}

	private void serverLoot(int npcId, String source, int itemId) {
		NPCComposition npc = mock(NPCComposition.class);
		when(npc.getId()).thenReturn(npcId);
		when(npc.getName()).thenReturn(source);
		notifier.onServerNpcLoot(new ServerNpcLoot(npc, List.of(new ItemStack(itemId, 1))));
	}

	private void contract(int id) {
		ScriptPreFired event = new ScriptPreFired(7879);
		ScriptEvent input = mock(ScriptEvent.class);
		when(input.getArguments()).thenReturn(new Object[] {7879, id, 56228});
		event.setScriptEvent(input);
		notifier.onScriptPreFired(event);
	}

	private void throne(int state) {
		when(client.getVarbitValue(VarbitID.YAMA_THRONE_STATE)).thenReturn(state);
		ticks(1);
	}

	private void oathplate() {
		serverLoot(NpcID.YAMA, "Yama", ItemID.OATHPLATE_HELM);
	}

	@Test public void yamaKeepsTheContractAtDropTimeEvenIfTheNextFightStartsBeforeSend() {
		throne(0);
		contract(ItemID.YAMA_ARMOUR_CONTRACT);
		ticks(5);
		throne(1);
		ticks(300);
		throne(0);
		oathplate();
		contract(ItemID.YAMA_HORN_CONTRACT);
		throne(1);
		serverLoot(NpcID.YAMA, "Yama", ItemID.SOULFLAME_HORN);
		ticks(2);
		assertEquals(30825, sent.get(0).get("yamaContractId"));
		assertEquals(30837, sent.get(1).get("yamaContractId"));
	}

	@Test public void previousContractDoesNotLeakToAnotherBossOrAnOrdinaryYamaKill() {
		throne(0);
		throne(1);
		contract(ItemID.YAMA_ARMOUR_CONTRACT);
		serverLoot(NpcID.HESPORI, "Hespori", 13652);
		oathplate();
		throne(0);
		throne(1);
		oathplate();
		ticks(2);
		assertFalse(sent.get(0).containsKey("yamaContractId"));
		assertEquals(30825, sent.get(1).get("yamaContractId"));
		assertEquals(0, sent.get(2).get("yamaContractId"));
	}

	@Test public void partialOrUnrecognisedFightsStayUnknown() {
		throne(1);
		oathplate();
		throne(0);
		contract(ItemID.OATHPLATE_HELM);
		throne(1);
		oathplate();
		ticks(2);
		assertEquals(2, sent.size());
		for (var payload : sent) assertFalse(payload.containsKey("yamaContractId"));
	}

	@Test public void abandonedSetupAndExpiredLootCannotCarryAContractForward() {
		throne(0);
		contract(ItemID.YAMA_ARMOUR_CONTRACT);
		ticks(30);
		throne(1);
		oathplate();
		throne(0);
		contract(ItemID.YAMA_ARMOUR_CONTRACT);
		throne(1);
		throne(0);
		ticks(12);
		oathplate();
		ticks(2);
		assertFalse(sent.get(0).containsKey("yamaContractId"));
		assertFalse(sent.get(1).containsKey("yamaContractId"));
	}

	@Test public void sceneLoadDuringSetupDoesNotTurnALostContractIntoANormalKill() {
		throne(0);
		contract(ItemID.YAMA_ARMOUR_CONTRACT);
		GameStateChanged changed = new GameStateChanged();
		changed.setGameState(GameState.LOADING);
		notifier.onGameStateChanged(changed);
		throne(0);
		throne(1);
		oathplate();
		throne(0);
		throne(1);
		oathplate();
		ticks(2);
		assertFalse(sent.get(0).containsKey("yamaContractId"));
		assertEquals(0, sent.get(1).get("yamaContractId"));
	}

	@Test public void briefThroneResetKeepsTheContractUntilEvenAFilteredRewardEndsTheFight() {
		throne(0);
		contract(ItemID.YAMA_ARMOUR_CONTRACT);
		throne(1);
		throne(0);
		throne(1);
		oathplate();
		throne(0);
		contract(ItemID.YAMA_SHARD_CONTRACT);
		throne(1);
		serverLoot(NpcID.YAMA, "Yama", ItemID.COINS);
		throne(0);
		throne(1);
		oathplate();
		ticks(2);
		assertEquals(2, sent.size());
		assertEquals(30825, sent.get(0).get("yamaContractId"));
		assertEquals(0, sent.get(1).get("yamaContractId"));
	}

	@Test public void activeContractHudCanIdentifyAMissedSetup() {
		Widget label = mock(Widget.class);
		when(client.getWidget(InterfaceID.YamaContractFight.CONTRACT_NAME)).thenReturn(label);
		when(label.getText()).thenReturn("Oathplate Ac.", "Unknown");
		ItemComposition armour = mock(ItemComposition.class);
		when(client.getItemDefinition(ItemID.YAMA_ARMOUR_CONTRACT)).thenReturn(armour);
		when(armour.getStringValue(2264)).thenReturn("Oathplate Ac.");
		throne(1);
		oathplate();
		throne(0);
		throne(1);
		oathplate();
		ticks(2);
		assertEquals(30825, sent.get(0).get("yamaContractId"));
		assertFalse(sent.get(1).containsKey("yamaContractId"));
	}

	@Test public void deathSessionResetAndInterruptedFightsDiscardYamaEvidence() {
		for (GameState state : List.of(GameState.HOPPING, GameState.CONNECTION_LOST, GameState.LOADING)) {
			throne(0);
			throne(1);
			contract(ItemID.YAMA_ARMOUR_CONTRACT);
			GameStateChanged changed = new GameStateChanged();
			changed.setGameState(state);
			notifier.onGameStateChanged(changed);
			oathplate();
			ticks(2);
		}
		throne(0);
		throne(1);
		contract(ItemID.YAMA_ARMOUR_CONTRACT);
		asLocalPlayer("Player");
		notifier.onActorDeath(new ActorDeath(client.getLocalPlayer()));
		oathplate();
		ticks(2);
		contract(ItemID.YAMA_ARMOUR_CONTRACT);
		notifier.reset();
		oathplate();
		ticks(2);
		assertEquals(5, sent.size());
		for (var payload : sent) assertFalse(payload.containsKey("yamaContractId"));
	}

	private void announce() {
		notifier.onGameMessage("New item added to your collection log: Dragon claws");
	}

	private void broadcast(String player) {
		notifier.onClanNotification(player + " received a new collection log item: Dragon claws (<int_0=564><int_0>/<int_1=1734><int_1>)");
	}

	private void wearing(int... ids) {
		net.runelite.api.ItemContainer worn = mock(net.runelite.api.ItemContainer.class);
		net.runelite.api.Item[] items = new net.runelite.api.Item[ids.length];
		for (int i = 0; i < ids.length; i++) items[i] = new net.runelite.api.Item(ids[i], 1);
		when(worn.getItems()).thenReturn(items);
		notifier.onItemContainerChanged(new net.runelite.api.events.ItemContainerChanged(net.runelite.api.gameval.InventoryID.WORN, worn));
	}

	private void asLocalPlayer(String name) {
		net.runelite.api.Player player = mock(net.runelite.api.Player.class);
		when(player.getName()).thenReturn(name);
		lenient().when(player.getWorldLocation()).thenReturn(new net.runelite.api.coords.WorldPoint(3200, 3200, 0));
		when(client.getLocalPlayer()).thenReturn(player);
	}

	private void clawsAreAClogItem() {
		when(collectionLogManager.getAllCollectionLogItems()).thenReturn(new java.util.HashSet<>(List.of(13652)));
	}

	private boolean announced(int index) {
		List<?> items = (List<?>) sent.get(index).get("items");
		return Boolean.TRUE.equals(((Map<?, ?>) items.get(0)).get("isNewCollectionLogItem"));
	}

	@Test public void delayedRaidRewardsKeepTheAnnouncementUntilTheChestIsOpened() {
		for (String source : List.of("Chambers of Xeric", "Chambers of Xeric Challenge Mode",
			"Theatre of Blood", "Theatre of Blood: Hard Mode", "Tombs of Amascut: Expert Mode", "The Fractured Archive")) {
			announce();
			ticks(40); // The reported CoX delay was about 23 seconds.
			int before = sent.size();
			loot(source);
			ticks(2);
			assertEquals(source, before + 1, sent.size());
			assertTrue(source, announced(sent.size() - 1));
		}
	}

	@Test public void aRaidRewardCanBeLeftUnopenedForMoreThanAFewMinutes() {
		announce();
		ticks(1_000);
		loot("Chambers of Xeric");
		ticks(2);
		assertTrue(announced(0));
	}

	@Test public void oneAnnouncementOnlyMarksTheFirstMatchingLoot() {
		announce();
		loot("Chambers of Xeric");
		loot("Chambers of Xeric");
		ticks(2);
		assertTrue(announced(0));
		assertFalse(announced(1));
	}

	@Test public void anAnnouncementAfterLootStillMatchesWithinTheBuffer() {
		loot("Chambers of Xeric");
		ticks(1);
		announce();
		ticks(1);
		assertTrue(announced(0));
	}

	@Test public void anUnrelatedChestDoesNotUseAnOldRaidAnnouncement() {
		announce();
		ticks(40);
		loot("Barrows");
		ticks(2);
		assertFalse(announced(0));
		loot("Chambers of Xeric");
		ticks(2);
		assertTrue(announced(1));
	}

	@Test public void nonRaidLootStillMatchesARecentAnnouncement() {
		announce();
		loot("Barrows");
		ticks(2);
		assertTrue(announced(0));
	}

	@Test public void logoutClearsUnclaimedAnnouncements() {
		announce();
		notifier.reset();
		loot("Chambers of Xeric");
		ticks(2);
		assertFalse(announced(0));
	}

	@Test public void logoutDropsBufferedLootBeforeTheNextAccountTicks() throws Exception {
		notifier.onGameMessage("You have found the Pharaoh's sceptre!");
		notifier.reset();
		notifier.onGameTick();
		notifier.onGameTick();
		assertTrue("A previous account's buffered loot must be released at logout", sent.isEmpty());
	}

	@Test public void theClanBroadcastMarksTheLocalPlayersLoot() {
		asLocalPlayer("So\u00A0Mi");
		broadcast("So Mi");
		loot("Barrows");
		ticks(2);
		assertTrue(announced(0));
	}

	@Test public void anotherMembersBroadcastIsIgnored() {
		asLocalPlayer("Alice");
		broadcast("So Mi");
		loot("Barrows");
		ticks(2);
		assertFalse(announced(0));
	}

	@Test public void aBroadcastAfterThePersonalLineIsTheSameObtain() {
		asLocalPlayer("Alice");
		announce();
		loot("Chambers of Xeric");
		ticks(2);
		broadcast("Alice");
		loot("Chambers of Xeric");
		ticks(2);
		assertTrue(announced(0));
		assertFalse("A late second announcement must not mark a repeat drop", announced(1));
	}

	@Test public void clogLootWaitsForABroadcastThatTrailsTheDrop() {
		asLocalPlayer("Alice");
		clawsAreAClogItem();
		loot("Barrows");
		ticks(3);
		assertTrue("Held while the announcement may still come", sent.isEmpty());
		broadcast("Alice");
		ticks(1);
		assertTrue(announced(0));
	}

	@Test public void anUnannouncedClogDropGoesOutAfterTheWait() {
		clawsAreAClogItem();
		loot("Barrows");
		ticks(4);
		assertTrue(sent.isEmpty());
		ticks(1);
		assertFalse(announced(0));
	}

	@Test public void nonClogLootIsNotHeld() {
		loot("Barrows");
		ticks(2);
		assertEquals(1, sent.size());
	}

	@Test public void logoutSendsHeldLootWithTheMetadataOfTheDrop() {
		productionSend = true;
		when(clanMembership.isMember()).thenReturn(true);
		asLocalPlayer("So Mi");
		when(client.getWorld()).thenReturn(301);
		clawsAreAClogItem();
		loot("Barrows");
		ticks(3);
		// The login screen: no local player, and the client may already show another world.
		// Lenient: the send must not read them at all.
		lenient().when(client.getLocalPlayer()).thenReturn(null);
		lenient().when(client.getWorld()).thenReturn(302);
		notifier.flushPending();
		ticks(5);
		org.mockito.ArgumentCaptor<Map<String, Object>> payload = org.mockito.ArgumentCaptor.forClass(Map.class);
		verify(webhookService, times(1)).sendDataAsync(payload.capture());
		assertEquals("So Mi", payload.getValue().get("username"));
		assertEquals(301, payload.getValue().get("world"));
		assertEquals(3200, payload.getValue().get("worldX"));
		assertEquals("LOOT", payload.getValue().get("eventType"));
	}

	@Test public void heldLootKeepsAnAnnouncementFromJustBeforeTheDrop() {
		ItemComposition whip = mock(ItemComposition.class);
		when(whip.getName()).thenReturn("Abyssal whip");
		when(notifier.itemManager.getItemComposition(4151)).thenReturn(whip);
		when(collectionLogManager.getAllCollectionLogItems()).thenReturn(new java.util.HashSet<>(List.of(13652, 4151)));
		announce();
		ticks(9);
		LootReceived event = mock(LootReceived.class);
		when(event.getName()).thenReturn("Barrows");
		when(event.getType()).thenReturn(LootRecordType.EVENT);
		when(event.getItems()).thenReturn(List.of(new ItemStack(13652, 1), new ItemStack(4151, 1)));
		when(raidRewardLedger.record(eq("Barrows"), anyCollection())).thenReturn(true);
		notifier.onLootReceived(event);
		ticks(5); // The unannounced whip holds the payload past the claws' announcement window
		List<?> items = (List<?>) sent.get(0).get("items");
		assertEquals(Boolean.TRUE, ((Map<?, ?>) items.get(0)).get("isNewCollectionLogItem"));
		assertEquals(Boolean.FALSE, ((Map<?, ?>) items.get(1)).get("isNewCollectionLogItem"));
	}

	@Test public void thePersonalLineAfterTheBroadcastIsTheSameObtain() {
		asLocalPlayer("Alice");
		broadcast("Alice");
		loot("Barrows");
		ticks(1);
		announce();
		ticks(1);
		loot("Barrows");
		ticks(2);
		assertTrue(announced(0));
		assertFalse(announced(1));
	}

	@Test public void theSameItemCanBeAnnouncedAgainLater() {
		announce();
		loot("Barrows");
		ticks(2);
		ticks(20);
		announce();
		loot("Barrows");
		ticks(2);
		assertTrue(announced(0));
		assertTrue("A second slot with the same name, well after the first, still counts", announced(1));
	}

	@Test public void heldLootKeepsAGearSwapSeenRightAfterTheDrop() {
		clawsAreAClogItem();
		wearing(13652);
		loot("Barrows");
		ticks(1);
		wearing(); // The swap that pushed the claws out lands a tick after the loot event
		ticks(1);
		wearing(13652);
		ticks(1);
		wearing(); // A later swap of the same item, outside the loot's window
		ticks(2);
		assertEquals(1, sent.size());
		assertTrue(((List<?>) sent.get(0).get("items")).isEmpty());
		assertEquals(1, ((List<?>) sent.get(0).get("suspectedItems")).size());
	}

	@Test public void aRepeatedBroadcastLateInThePairStaysTheSameObtain() {
		asLocalPlayer("Alice");
		announce();
		loot("Barrows");
		ticks(9);
		broadcast("Alice");
		ticks(2);
		broadcast("Alice");
		loot("Barrows");
		ticks(2);
		assertTrue(announced(0));
		assertFalse("A repeat of the paired broadcast must not mark a repeat drop", announced(1));
	}

	@Test public void aGearSwapRightAtTheEndOfItsWindowStillMarksHeldLoot() {
		clawsAreAClogItem();
		wearing(13652);
		loot("Barrows");
		ticks(2);
		wearing(); // Lands after the tick-2 dispatch, still inside the swap window
		ticks(3);
		assertEquals(1, ((List<?>) sent.get(0).get("suspectedItems")).size());
	}

	private void pickpocket(int tick) {
		pickpocket(tick, "Vallessia von Pitt", "vyre");
	}

	private void pickpocket(int tick, String npcName, String chatName) {
		net.runelite.api.NPC npc = mock(net.runelite.api.NPC.class);
		when(npc.getName()).thenReturn(npcName);
		net.runelite.api.MenuEntry entry = mock(net.runelite.api.MenuEntry.class);
		when(entry.getOption()).thenReturn("Pickpocket");
		when(entry.getNpc()).thenReturn(npc);
		notifier.onMenuOptionClicked(new net.runelite.api.events.MenuOptionClicked(entry));
		when(client.getTickCount()).thenReturn(tick);
		notifier.onGameMessage("You pick the " + chatName + "'s pocket.");
	}

	private void gameReportsPickpocket() {
		gameReportsLoot("Vallessia von Pitt");
	}

	private void gameReportsLoot(String npcName) {
		net.runelite.api.NPCComposition npc = mock(net.runelite.api.NPCComposition.class);
		when(npc.getName()).thenReturn(npcName);
		notifier.onServerNpcLoot(new net.runelite.client.events.ServerNpcLoot(npc, List.of(new ItemStack(13652, 2))));
	}

	private void trackerReportsPickpocket(ItemStack... items) {
		notifier.onLootReceived(new LootReceived("Vyre", -1, LootRecordType.PICKPOCKET, List.of(items), 1, null));
	}

	@Test public void aPickpocketThatFallsToTheFloorIsReported() {
		pickpocket(100);
		gameReportsPickpocket(); // Full inventory: the tracker never sees a change
		ticks(2);
		assertEquals(1, sent.size());
		assertEquals("Vyre", sent.get(0).get("source"));
		assertEquals(2, ((Map<?, ?>) ((List<?>) sent.get(0).get("items")).get(0)).get("quantity"));
	}

	@Test public void aPickpocketReportedTwiceIsSentOnce() {
		pickpocket(100);
		trackerReportsPickpocket(new ItemStack(13652, 2));
		gameReportsPickpocket();
		pickpocket(103);
		gameReportsPickpocket();
		trackerReportsPickpocket(new ItemStack(13652, 2)); // The tracker stays armed for a later change
		ticks(2);
		assertEquals("One per pickpocket, whichever report came first", 2, sent.size());
	}

	@Test public void anEmptyTrackerReportDoesNotHideTheGamesReport() {
		pickpocket(100);
		trackerReportsPickpocket(); // Something was eaten on the same tick
		gameReportsPickpocket();
		ticks(2);
		assertEquals(1, sent.size());
	}

	@Test public void aKillOnTheSameTickIsNotThePickpocket() {
		pickpocket(100);
		gameReportsLoot("Vyrewatch Sentinel");
		gameReportsPickpocket();
		ticks(2);
		assertEquals("The kill is reported by NpcLootReceived instead", 1, sent.size());
		assertEquals("Vyre", sent.get(0).get("source"));
	}

	@Test public void hamMembersKeepTheLootTrackersName() {
		pickpocket(100, "H.A.M. Member", "woman");
		gameReportsLoot("H.A.M. Member");
		ticks(2);
		assertEquals("H.A.M. Member", sent.get(0).get("source"));
	}

	@Test public void npcLootOnALaterTickIsNotAPickpocket() {
		pickpocket(100);
		when(client.getTickCount()).thenReturn(101);
		gameReportsPickpocket();
		ticks(2);
		assertTrue(sent.isEmpty());
	}
}
