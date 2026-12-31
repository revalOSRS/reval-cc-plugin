package com.revalclan.notifiers;

import com.google.gson.JsonObject;
import com.revalclan.util.ClanMembership;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.runelite.api.Client;
import net.runelite.api.ItemContainer;
import net.runelite.api.WorldType;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class OwnedItemNotifierTest {
	private final List<Object> sent = new ArrayList<>();
	private final Map<Integer, ItemContainer> containers = new HashMap<>();
	private Consumer<JsonObject> onResponse;
	private long now;
	private OwnedItemNotifier notifier;

	@Before public void setUp() {
		notifier = new OwnedItemNotifier() {
			@Override protected void sendCompactNotification(String type, Map<String, Object> data, Consumer<JsonObject> response) {
				sent.add(data.get("itemId"));
				onResponse = response;
			}
			@Override long nanoTime() { return now; }
		};
		notifier.client = mock(Client.class);
		notifier.clanMembership = mock(ClanMembership.class);
		when(notifier.clanMembership.isMember()).thenReturn(true);
		when(notifier.client.getWorldType()).thenReturn(EnumSet.of(WorldType.MEMBERS));
		when(notifier.client.getAccountHash()).thenReturn(1L);
	}

	private void hold(int containerId, int itemId) {
		ItemContainer container = mock(ItemContainer.class);
		when(container.count(itemId)).thenReturn(1);
		containers.put(containerId, container);
	}

	private void change(int containerId) {
		notifier.onItemContainerChanged(new ItemContainerChanged(containerId, containers.getOrDefault(containerId, mock(ItemContainer.class))));
	}

	private void respond(String status) {
		JsonObject response = new JsonObject();
		response.addProperty("status", status);
		onResponse.accept(response);
	}

	private void minutePasses() { now += 60_000_000_000L; }

	@Test public void findsProofInBankInventoryAndGear() {
		int[][] cases = {
			{InventoryID.BANK, ItemID.PURIFYING_SIGIL},
			{InventoryID.INV, ItemID.RADIANT_OATHPLATE_HELM},
			{InventoryID.WORN, ItemID.RADIANT_OATHPLATE_CHEST},
			{InventoryID.WORN, ItemID.RADIANT_OATHPLATE_LEGS},
		};
		for (int[] c : cases) {
			setUp();
			sent.clear();
			hold(c[0], c[1]);
			change(c[0]);
			assertEquals(List.of(c[1]), sent);
		}
	}

	@Test public void ignoresPiecesAndOtherContainers() {
		hold(InventoryID.BANK, ItemID.PURIFYING_SIGIL_LEFT);
		change(InventoryID.BANK);
		hold(InventoryID.BANK, ItemID.PURIFYING_SIGIL);
		change(InventoryID.INV_GROUP_TEMP);
		assertTrue(sent.isEmpty());
	}

	@Test public void retriesAfterAMinuteUntilConfirmedThenStops() {
		hold(InventoryID.BANK, ItemID.PURIFYING_SIGIL);
		change(InventoryID.BANK);
		change(InventoryID.BANK);
		assertEquals(1, sent.size());
		respond("blocked");
		minutePasses();
		change(InventoryID.BANK);
		assertEquals(2, sent.size());
		respond("success");
		minutePasses();
		change(InventoryID.BANK);
		assertEquals(2, sent.size());
	}

	@Test public void lateConfirmationDoesNotSilenceAnotherAccount() {
		hold(InventoryID.BANK, ItemID.PURIFYING_SIGIL);
		change(InventoryID.BANK);
		when(notifier.client.getAccountHash()).thenReturn(2L);
		respond("success");
		minutePasses();
		change(InventoryID.BANK);
		assertEquals(2, sent.size());
	}

	@Test public void silentOutsideTheClanAndOnSeasonalWorlds() {
		hold(InventoryID.BANK, ItemID.PURIFYING_SIGIL);
		when(notifier.clanMembership.isMember()).thenReturn(false);
		change(InventoryID.BANK);
		when(notifier.clanMembership.isMember()).thenReturn(true);
		when(notifier.client.getWorldType()).thenReturn(EnumSet.of(WorldType.SEASONAL));
		change(InventoryID.BANK);
		assertTrue(sent.isEmpty());
	}
}
