package com.revalclan.util;

import com.revalclan.RevalClanConfig;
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
 * Uploads the clan's member list (names, ranks, rank titles, join dates) when the clan Owner or
 * a Deputy owner has turned on "Sync clan member list", so the website knows who is in the clan
 * without Wise Old Man. The list comes from the clan settings, which the game loads a few ticks
 * after login for every member — no interface has to be opened.
 *
 * Sent as soon as the settings are complete after login, then every ~30 minutes while logged in;
 * the server only notes an unchanged list as current. Other ranks never send (the server checks
 * the sender as well). All state lives on the client thread.
 */
@Slf4j
@Singleton
public class ClanRosterReporter {
	/** ~30 minutes of game ticks between uploads, and between eligibility checks. */
	static final int RESEND_TICKS = 3000;
	/** ~1 minute after a failed upload. */
	static final int RETRY_TICKS = 100;
	/** While the settings are still loading. */
	static final int LOADING_RETRY_TICKS = 10;

	private final Client client;
	private final ClientThread clientThread;
	private final RevalApiService api;
	private final RevalClanConfig config;

	private int ticksUntilSend;
	private boolean inFlight;
	/** Bumped on every reset; a response for an older login is ignored. */
	private int login;

	@Inject
	public ClanRosterReporter(Client client, ClientThread clientThread, RevalApiService api, RevalClanConfig config) {
		this.client = client;
		this.clientThread = clientThread;
		this.api = api;
		this.config = config;
	}

	/** New login, or plugin start/stop: decide again, send again. Safe from any thread. */
	public void reset() {
		clientThread.invoke(() -> {
			login++;
			ticksUntilSend = 0;
			inFlight = false;
		});
	}

	/** Every game tick while the player is a proven clan member. */
	public void onGameTick() {
		if (inFlight || !config.syncClanRoster()) return;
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
			ticksUntilSend = RESEND_TICKS; // a promotion mid-login is picked up on the next check
			return;
		}

		List<Map<String, Object>> members = rosterMembers(settings);
		if (members == null) {
			ticksUntilSend = LOADING_RETRY_TICKS;
			return;
		}

		int sentFor = login;
		inFlight = true;
		api.uploadClanRoster(accountHash, settings.getName(), members,
			response -> finished(sentFor, RESEND_TICKS),
			error -> {
				log.debug("Clan roster upload failed: {}", error.getMessage());
				finished(sentFor, RETRY_TICKS);
			});
	}

	/** Deputy owner or Owner, exactly as the server accepts. */
	static boolean isUploaderRank(ClanRank rank) {
		return ClanRank.DEPUTY_OWNER.equals(rank) || ClanRank.OWNER.equals(rank);
	}

	private void finished(int sentFor, int nextIn) {
		clientThread.invokeLater(() -> {
			if (sentFor != login) return;
			inFlight = false;
			ticksUntilSend = nextIn;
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
