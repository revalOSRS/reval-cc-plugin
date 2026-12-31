package com.revalclan.notifiers;

import com.revalclan.util.Worlds;
import net.runelite.api.ItemContainer;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;

import javax.inject.Singleton;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Reports that the player holds a Purifying sigil, or radiant oathplate that only the
 * sigil can make. The game exposes no varbit for it, so without this a sigil combined
 * while the plugin was not running is never known.
 */
@Singleton
public class OwnedItemNotifier extends BaseNotifier {
	private static final Set<Integer> CONTAINERS = Set.of(InventoryID.INV, InventoryID.WORN, InventoryID.BANK);
	private static final int[] PROOF_ITEMS = {
		ItemID.PURIFYING_SIGIL,
		ItemID.RADIANT_OATHPLATE_HELM,
		ItemID.RADIANT_OATHPLATE_CHEST,
		ItemID.RADIANT_OATHPLATE_LEGS,
	};
	private static final long RETRY_NANOS = 60_000_000_000L;

	/** Account the backend confirmed. Written from the HTTP thread. */
	private volatile Long confirmedAccount;
	private Long lastAttempt;

	@Override
	public boolean isEnabled() {
		return true;
	}

	@Override
	protected String getEventType() {
		return "ITEM_OWNED";
	}

	public void onItemContainerChanged(ItemContainerChanged event) {
		if (!CONTAINERS.contains(event.getContainerId())) return;

		long account = client.getAccountHash();
		if (confirmedAccount != null && confirmedAccount == account) return;
		if (lastAttempt != null && nanoTime() - lastAttempt < RETRY_NANOS) return;
		if (!passesClanCheck() || Worlds.isSeasonal(client)) return;

		int itemId = findProof(event.getItemContainer());
		if (itemId < 0) return;

		lastAttempt = nanoTime();
		Map<String, Object> data = new HashMap<>();
		data.put("itemId", itemId);
		// A dropped delivery, or a world the backend does not track, stays unconfirmed and is tried again
		sendCompactNotification(getEventType(), data, response -> {
			if (response.has("status") && "success".equals(response.get("status").getAsString())) confirmedAccount = account;
		});
	}

	long nanoTime() {
		return System.nanoTime();
	}

	private static int findProof(ItemContainer container) {
		for (int itemId : PROOF_ITEMS) {
			if (container.count(itemId) > 0) return itemId;
		}
		return -1;
	}
}
