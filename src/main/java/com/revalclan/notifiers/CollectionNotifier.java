/*
 * Portions of this file are derived from or inspired by the Dink plugin
 * Copyright (c) 2022, Jake Barter
 * Copyright (c) 2022, pajlads
 * Licensed under the BSD 2-Clause License
 * See LICENSES/dink-LICENSE.txt for full license text
 */
package com.revalclan.notifiers;

import javax.inject.Singleton;
import javax.inject.Inject;
import com.revalclan.collectionlog.GreenlogCounterSnapshot;
import net.runelite.api.gameval.VarPlayerID;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;

@Singleton
public class CollectionNotifier extends BaseNotifier {
	@Inject private GreenlogCounterSnapshot greenlogCounterSnapshot;

	@Override
	public boolean isEnabled() {
		return filterManager.getFilters().isCollectionEnabled();
	}

	@Override
	protected String getEventType() {
		return "COLLECTION";
	}

	/** A second line for the same item this close behind is the same obtain. */
	private static final int SAME_OBTAIN_TICKS = 10;

	/** Item name → tick it was last sent. Both lines fire for one obtain when both are on. */
	private final Map<String, Integer> lastSent = new HashMap<>();

	@Override
	public void reset() {
		lastSent.clear();
	}

	public void onChatMessage(String message) {
		if (!isEnabled()) return;

		Matcher matcher = COLLECTION_LOG_PATTERN.matcher(message);
		if (matcher.find()) announce(matcher.group("item"));
	}

	/**
	 * Clan broadcasts (raw, template tags intact). The clan line still reaches players
	 * who switched the personal line off.
	 */
	public void onClanNotification(String raw) {
		if (!isEnabled()) return;

		Matcher matcher = CLAN_COLLECTION_LOG_PATTERN.matcher(expandBroadcast(raw));
		if (matcher.matches() && isLocalPlayer(matcher.group("user"))) announce(matcher.group("item"));
	}

	private void announce(String item) {
		String itemName = item.trim().replaceAll("\\s+", " ");
		int tick = client.getTickCount();
		lastSent.values().removeIf(sentTick -> tick - sentTick > SAME_OBTAIN_TICKS);
		if (lastSent.putIfAbsent(itemName.toLowerCase(Locale.ROOT), tick) != null) return;
		handleCollectionItem(itemName);
	}

	private void handleCollectionItem(String itemName) {
		Map<String, Object> collectionData = new HashMap<>();
		collectionData.put("item", itemName);
		greenlogCounterSnapshot.attachTo(collectionData, null);
		// Total slot count, so the server derives the Gilded rung from live data
		// when judging this drop for a rank milestone
		int totalSlots = client.getVarpValue(VarPlayerID.COLLECTION_COUNT_MAX);
		if (totalSlots > 0) {
			collectionData.put("totalSlots", totalSlots);
		}

		sendNotification(collectionData);
	}
}
