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
 * Uploads the clan's member list (names, ranks, rank titles, join dates) once per login of the
 * clan Owner or a Deputy owner, so the website knows who is in the clan without Wise Old Man.
 * The list comes from the clan settings, which the game loads a few ticks after login for every
 * member — no interface has to be opened.
 *
 * Sent as soon as the settings are complete; a failed upload is retried a few times, a minute
 * apart. Other ranks never send (the server checks the sender as well). All state lives on the
 * client thread.
 */
@Slf4j
@Singleton
public class ClanRosterReporter {
	/** ~1 minute after a failed upload. */
	static final int RETRY_TICKS = 100;
	/** Uploads tried per login before giving up until the next one. */
	static final int MAX_ATTEMPTS = 5;
	/** While the settings are still loading. */
	static final int LOADING_RETRY_TICKS = 10;

	private final Client client;
	private final ClientThread clientThread;
	private final RevalApiService api;

	private int ticksUntilSend;
	private int attempts;
	/** Sent, or nothing to send (not a key holder), for this login. */
	private boolean done;
	private boolean inFlight;
	/** Bumped on every reset; a response for an older login is ignored. */
	private int login;

	@Inject
	public ClanRosterReporter(Client client, ClientThread clientThread, RevalApiService api) {
		this.client = client;
		this.clientThread = clientThread;
		this.api = api;
	}

	/** New login, or plugin start/stop: decide and send again. Safe from any thread. */
	public void reset() {
		clientThread.invoke(() -> {
			login++;
			ticksUntilSend = 0;
			attempts = 0;
			done = false;
			inFlight = false;
		});
	}

	/** Every game tick while the player is a proven clan member. */
	public void onGameTick() {
		if (done || inFlight) return;
		if (ticksUntilSend > 0) {
			ticksUntilSend--;
			return;
		}

		ClanSettings settings = client.getClanSettings();
		Player local = client.getLocalPlayer();
		long accountHash = client.getAccountHash();
		if (settings == null || local == null || local.getName() == null || accountHash == -1
			|| !ClanMembership.CLAN_NAME.equalsIgnoreCase(settings.getName())) {
			ticksUntilSend = LOADING_RETRY_TICKS;
			return;
		}

		ClanMember me = settings.findMember(local.getName());
		if (me == null || me.getRank() == null) {
			ticksUntilSend = LOADING_RETRY_TICKS;
			return;
		}
		if (!isUploaderRank(me.getRank())) {
			done = true; // a promotion is picked up on the next login
			return;
		}

		List<Map<String, Object>> members = rosterMembers(settings);
		if (members == null) {
			ticksUntilSend = LOADING_RETRY_TICKS;
			return;
		}

		int sentFor = login;
		inFlight = true;
		attempts++;
		api.uploadClanRoster(accountHash, settings.getName(), members,
			response -> finished(sentFor, true),
			error -> {
				log.debug("Clan roster upload failed: {}", error.getMessage());
				finished(sentFor, false);
			});
	}

	/** Deputy owner or Owner, exactly as the server accepts. */
	static boolean isUploaderRank(ClanRank rank) {
		return ClanRank.DEPUTY_OWNER.equals(rank) || ClanRank.OWNER.equals(rank);
	}

	private void finished(int sentFor, boolean ok) {
		clientThread.invokeLater(() -> {
			if (sentFor != login) return;
			inFlight = false;
			done = ok || attempts >= MAX_ATTEMPTS;
			ticksUntilSend = RETRY_TICKS;
		});
	}

	/**
	 * The request's member list, as the game lists it, or null while it is not complete: the
	 * server treats a missing member as one who left, so a partial list is never sent.
	 */
	static List<Map<String, Object>> rosterMembers(ClanSettings settings) {
		List<ClanMember> members = settings.getMembers();
		if (members == null || members.isEmpty()) return null;
		List<Map<String, Object>> out = new ArrayList<>(members.size());
		for (ClanMember member : members) {
			if (member == null || member.getName() == null || member.getRank() == null) return null;
			if (member.getName().startsWith("[#")) continue; // the game's placeholder entries, not players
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
