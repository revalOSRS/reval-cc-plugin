package com.revalclan;

import com.revalclan.ui.constants.PanelTheme;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;

/**
 * Which game events get tracked and sent to Reval is decided by the backend
 * (see FilterManager), not by the player. The only per-player switches left
 * here are the ones that change what the player themself sees or shares.
 */
@ConfigGroup("revalclan")
public interface RevalClanConfig extends Config {

	// ── Panel Settings ─────────────────────────────────────────────────
	@ConfigSection(
		name = "Panel Settings",
		description = "Customize the Reval side panel appearance",
		position = 0
	)
	String panelSection = "panelSection";

	@ConfigItem(
		keyName = "hideCompletedItems",
		name = "Hide completed items",
		description = "Only show incomplete milestones, combat achievements and collection log tiers on the profile",
		section = panelSection,
		position = 0
	)
	default boolean hideCompletedItems() {
		return false;
	}

	@ConfigItem(
		keyName = "theme",
		name = "Theme",
		description = "Seasonal follows the holiday calendar; Regular always uses the standard theme. Changes apply immediately.",
		section = panelSection,
		position = 1
	)
	default PanelTheme theme() {
		return PanelTheme.SEASONAL;
	}

	// ── Events ─────────────────────────────────────────────────────────
	@ConfigSection(
		name = "Events",
		description = "Clan event features",
		position = 3
	)
	String clanEventsSection = "clanEventsSection";

	/**
	 * Keeps the old "teamNameColors" key on purpose: this used to be the single
	 * toggle for both surfaces, so anyone who had already switched colors off
	 * stays switched off for the clan list instead of having them reappear.
	 */
	@ConfigItem(
		keyName = "teamNameColors",
		name = "Team colors: clan list",
		description = "Color clan members' names by their event team in the clan member list",
		section = clanEventsSection,
		position = 0
	)
	default boolean teamColorsInClanList() {
		return true;
	}

	@ConfigItem(
		keyName = "teamColorsInChat",
		name = "Team colors: chat",
		description = "Color clan members' names by their event team in clan chat (off by default - chat is busy enough)",
		section = clanEventsSection,
		position = 1
	)
	default boolean teamColorsInChat() {
		return false;
	}

	// ── Notifications ──────────────────────────────────────────────────
	@ConfigSection(
		name = "Notifications",
		description = "What the plugin shows you in chat",
		position = 4
	)
	String eventsSection = "eventsSection";

	@ConfigItem(
		keyName = "showAnnouncements",
		name = "Show clan notifications",
		description = "Show Reval announcements and notifications in chat",
		section = eventsSection,
		position = 0
	)
	default boolean showAnnouncements() {
		return true;
	}

	@ConfigSection(
		name = "Clan browser",
		description = "Collection logs and shared clan leaderboards",
		position = 5
	)
	String clanBrowserSection = "clanBrowserSection";

	@ConfigItem(
		keyName = "enableChatCommands",
		name = "Enable !reval chat commands",
		description = "Show clickable !reval boards in public and clan chat. Turn off to leave messages as ordinary text.",
		section = clanBrowserSection,
		position = 0
	)
	default boolean enableChatCommands() {
		return true;
	}

	// ── Clan roster ────────────────────────────────────────────────────
	@ConfigSection(
		name = "Clan roster",
		description = "For the clan Owner and Deputy owners only",
		position = 6
	)
	String clanRosterSection = "clanRosterSection";

	@ConfigItem(
		keyName = "syncClanRoster",
		name = "Sync clan member list",
		description = "Clan Owner and Deputy owners only: send the clan member list to the Reval website after login and every 30 minutes, so it knows who is in the clan. Has no effect for other ranks.",
		warning = "This sends the Reval clan member list - every member's name, rank, rank title and clan join date - "
			+ "together with your account and IP address to api.revalosrs.ee, a server not controlled or verified by RuneLite. Continue?",
		section = clanRosterSection,
		position = 0
	)
	default boolean syncClanRoster() {
		return false;
	}
}
