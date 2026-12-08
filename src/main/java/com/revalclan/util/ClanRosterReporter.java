package com.revalclan.util;

import com.revalclan.api.RevalApiService;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.clan.ClanMember;
import net.runelite.api.clan.ClanRank;
import net.runelite.api.clan.ClanSettings;
import net.runelite.api.clan.ClanTitle;
import net.runelite.client.callback.ClientThread;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Uploads the clan's member list (names, ranks, rank titles, join dates) when the clan
 * Owner or a Deputy owner is logged in, so the website knows who is in the clan without
 * Wise Old Man. The list comes from the clan settings, which the game loads a few ticks
 * after login for every member — no interface has to be opened.
 *
 * Sent once per login as soon as the settings are there, then every ~30 minutes while
 * still logged in; the server ignores an unchanged list apart from noting it is current.
 * Everyone below Deputy owner never sends (the server checks the rank as well).
 */
@Slf4j
@Singleton
public class ClanRosterReporter {
	/** ~30 minutes of game ticks between uploads in one login. */
	static final int RESEND_TICKS = 3000;
	/** Retry sooner while the settings have not loaded a member list yet. */
	static final int EMPTY_RETRY_TICKS = 10;

	private final Client client;
	private final ClientThread clientThread;
	private final RevalApiService api;

	// Read and written on the client thread; reset() also runs at plugin start/stop.
	private volatile int ticksUntilSend;
	private volatile boolean notKeyHolder;
	private volatile boolean inFlight;
	private volatile int generation;

	@Inject
	public ClanRosterReporter(Client client, ClientThread clientThread, RevalApiService api) {
		this.client = client;
		this.clientThread = clientThread;
		this.api = api;
	}

	/** New login (or plugin restart): decide again, send again. */
	public void reset() {
		generation++;
		ticksUntilSend = 0;
		notKeyHolder = false;
		inFlight = false;
	}

	/** Every game tick while the player is a proven clan member (client thread). */
	public void onGameTick() {
		if (notKeyHolder || inFlight) return;
		if (ticksUntilSend > 0) {
			ticksUntilSend--;
			return;
		}
		ClanSettings settings = client.getClanSettings();
		Player local = client.getLocalPlayer();
		if (settings == null || local == null || local.getName() == null
			|| !ClanMembership.CLAN_NAME.equalsIgnoreCase(settings.getName())) return;

		ClanMember me = settings.findMember(local.getName());
		if (me == null || me.getRank() == null) return;
		if (me.getRank().getRank() < ClanRank.DEPUTY_OWNER.getRank()) {
			notKeyHolder = true;
			return;
		}

		List<Map<String, Object>> members = rosterMembers(settings);
		if (members.isEmpty()) {
			ticksUntilSend = EMPTY_RETRY_TICKS;
			return;
		}

		int sentGeneration = generation;
		inFlight = true;
		api.uploadClanRoster(client.getAccountHash(), settings.getName(), members,
			response -> finished(sentGeneration, null),
			error -> finished(sentGeneration, error));
	}

	private void finished(int sentGeneration, Exception error) {
		clientThread.invokeLater(() -> {
			if (sentGeneration != generation) return;
			inFlight = false;
			ticksUntilSend = RESEND_TICKS;
			if (error != null) log.debug("Clan roster upload failed: {}", error.getMessage());
		});
	}

	/** The request's member list, as the game lists it. */
	static List<Map<String, Object>> rosterMembers(ClanSettings settings) {
		List<ClanMember> members = settings.getMembers();
		List<Map<String, Object>> out = new ArrayList<>(members == null ? 0 : members.size());
		if (members == null) return out;
		for (ClanMember member : members) {
			if (member == null || member.getName() == null || member.getRank() == null) continue;
			Map<String, Object> entry = new LinkedHashMap<>();
			entry.put("name", member.getName());
			entry.put("rank", member.getRank().getRank());
			ClanTitle title = settings.titleForRank(member.getRank());
			if (title != null && title.getName() != null) entry.put("title", title.getName());
			if (member.getJoinDate() != null) entry.put("joinedOn", member.getJoinDate().toString());
			out.add(entry);
		}
		return out;
	}
}
