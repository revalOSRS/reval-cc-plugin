package com.revalclan.notifiers;

import com.revalclan.collectionlog.GreenlogCounterSnapshot;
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
import net.runelite.api.Player;
import net.runelite.api.WorldType;
import net.runelite.api.coords.WorldPoint;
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
public class CollectionNotifierTest {
	private static final String PERSONAL = "New item added to your collection log: Heart of Ithell";

	@Mock private Client client;
	@Mock private ClanMembership membership;
	@Mock private EventFilterManager filters;
	@Mock private GreenlogCounterSnapshot counters;
	@Mock private WebhookService webhooks;
	@Mock private Player localPlayer;
	@InjectMocks private CollectionNotifier collection;
	private int tick;
	private final List<Map<String, Object>> sent = new ArrayList<>();

	@Before public void setUp() {
		when(filters.getFilters()).thenReturn(new EventFilterManager.EventFilters());
		when(membership.isMember()).thenReturn(true);
		when(client.getWorldType()).thenReturn(EnumSet.noneOf(WorldType.class));
		when(client.getTickCount()).thenAnswer(invocation -> tick);
		when(client.getLocalPlayer()).thenReturn(localPlayer);
		when(localPlayer.getName()).thenReturn("L e i l");
		when(localPlayer.getWorldLocation()).thenReturn(new WorldPoint(0, 0, 0));
		when(webhooks.sendDataAsync(anyMap())).thenAnswer(invocation -> {
			sent.add(new HashMap<>(invocation.<Map<String, Object>>getArgument(0)));
			return new CompletableFuture<>();
		});
	}

	private static String broadcast(String player, String item) {
		return player + " received a new collection log item: " + item + " (<int_0=1564><int_0>/<int_1=1734><int_1>)";
	}

	@Test public void theClanBroadcastAloneSendsTheItem() {
		collection.onClanNotification(broadcast("L e i l", "Heart of Ithell"));

		assertEquals(1, sent.size());
		assertEquals("COLLECTION", sent.get(0).get("eventType"));
		assertEquals("Heart of Ithell", sent.get(0).get("item"));
	}

	@Test public void anotherPlayersBroadcastIsIgnored() {
		collection.onClanNotification(broadcast("Someone", "Heart of Ithell"));

		assertTrue(sent.isEmpty());
	}

	@Test public void bothLinesForOneObtainSendOnce() {
		collection.onChatMessage(PERSONAL);
		tick += 10;
		collection.onClanNotification(broadcast("L e i l", "heart of ithell"));

		assertEquals(1, sent.size());
	}

	@Test public void theSameItemLongAfterIsSentAgain() {
		collection.onChatMessage(PERSONAL);
		tick += 11;
		collection.onChatMessage(PERSONAL);

		assertEquals(2, sent.size());
	}
}
