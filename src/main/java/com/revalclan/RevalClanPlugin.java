package com.revalclan;

import com.revalclan.api.RevalApiService;
import com.revalclan.combat.KillTracker;
import com.revalclan.clanbrowser.ClanBrowserManager;
import com.revalclan.collectionlog.CollectionLogManager;
import com.revalclan.collectionlog.CollectionLogSyncButton;
import com.revalclan.collectionlog.SyncGuide;
import com.revalclan.collectionlog.SyncGuideOverlay;
import com.revalclan.events.RegistrationMarksOverlay;
import com.revalclan.teams.ClanTeamColors;
import com.revalclan.ui.leaguesbingo.LeaguesBingoPanel;
import com.revalclan.notifiers.*;
import com.revalclan.pbs.ClogPersonalBestCapture;
import com.revalclan.pbs.CombatAchievementPersonalBestCapture;
import com.revalclan.session.SessionTracker;
import com.revalclan.session.SessionState;
import net.runelite.client.events.ClientShutdown;
import com.revalclan.util.ClanMembership;
import com.revalclan.util.ClanRosterReporter;
import com.revalclan.ui.RevalPanel;
import com.revalclan.ui.components.SeasonalDecoration;
import com.revalclan.ui.constants.Season;
import com.revalclan.ui.constants.PanelTheme;
import com.revalclan.ui.constants.UIConstants;
import com.revalclan.util.AnnouncementService;
import com.revalclan.util.ClanRankIconResolver;
import com.revalclan.util.EventFilterManager;
import com.revalclan.util.RaidPartyTracker;
import com.revalclan.util.SyncStateManager;
import com.revalclan.util.UIAssetLoader;
import com.revalclan.util.WebhookService;
import com.revalclan.util.RequestScope;
import com.google.inject.Provides;
import com.google.gson.JsonObject;
import okhttp3.OkHttpClient;
import javax.inject.Named;
import javax.inject.Singleton;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.io.IOException;

import java.awt.image.BufferedImage;

import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.VarClientIntChanged;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.InteractingChanged;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.Filepath;
import net.runelite.client.util.Text;

@Slf4j
@PluginDescriptor(
	name = "Reval Clan",
	internalName = "reval-clan",
	legacyDataDirectory = "reval-clan"
)
public class RevalClanPlugin extends Plugin {
	/** .runelite/plugin-data/reval-clan; the first call moves the legacy .runelite/reval-clan folder there. */
	public Filepath dataDirectory() throws IOException {
		return getPluginDirectory();
	}

	@Inject private Client client;
	@Inject private ClanBrowserManager clanBrowserManager;

	@Inject	private CollectionLogManager collectionLogManager;

	@Inject	private CollectionLogSyncButton syncButton;
	@Inject	private SyncGuide syncGuide;
	@Inject	private SyncGuideOverlay syncGuideOverlay;
	@Inject	private ClanTeamColors clanTeamColors;
	@Inject	private RegistrationMarksOverlay registrationMarksOverlay;
	@Inject	private OverlayManager overlayManager;
	@Inject	private ClanRankIconResolver rankIconResolver;

	@Inject	private LootNotifier lootNotifier;
	@Inject	private VarbitNotifier varbitNotifier;

	@Inject	private ClogPersonalBestCapture clogPersonalBestCapture;
	@Inject	private CombatAchievementPersonalBestCapture combatAchievementPersonalBestCapture;

	@Inject	private PetNotifier petNotifier;

	@Inject	private QuestNotifier questNotifier;

	@Inject	private LevelNotifier levelNotifier;

	@Inject	private KillCountNotifier killCountNotifier;

	@Inject	private ClueNotifier clueNotifier;

	@Inject	private DiaryNotifier diaryNotifier;

	@Inject	private CombatAchievementNotifier combatAchievementNotifier;

	@Inject	private CollectionNotifier collectionNotifier;

	@Inject	private DeathNotifier deathNotifier;

	@Inject	private DetailedKillNotifier detailedKillNotifier;
	@Inject	private KillTracker killTracker;
	@Inject	private RaidPartyTracker raidPartyTracker;

	@Inject	private ChatNotifier chatNotifier;

	@Inject	private LoginNotifier loginNotifier;

	@Inject	private LogoutNotifier logoutNotifier;

	@Inject	private SyncNotifier syncNotifier;

	@Inject	private SessionTracker sessionTracker;
	@Inject private SessionState sessionState;
	@Inject	private ClanMembership clanMembership;
	@Inject	private ClanRosterReporter clanRosterReporter;

	@Inject	private SyncStateManager syncStateManager;

	@Inject	private EventBus eventBus;

	@Inject	private ClientThread clientThread;

	@Inject	private ItemManager itemManager;

	@Inject	private SpriteManager spriteManager;

	@Inject	private EventFilterManager eventFilterManager;

	@Inject	private AnnouncementService announcementService;

	@Inject	private ClientToolbar clientToolbar;

	@Inject	private RevalApiService revalApiService;


	@Inject	private UIAssetLoader uiAssetLoader;

	@Inject	private RevalClanConfig config;
	@Inject private WebhookService webhookService;

	private RevalPanel revalPanel;
	private NavigationButton navButton;

	private boolean wasLoggedIn = false;
	private boolean pendingLoginNotification = false;
	private RequestScope lifecycle = new RequestScope();

	@Override
	protected void startUp() throws Exception {
		lifecycle.cancel();
		RequestScope owner = lifecycle = new RequestScope();
		revalApiService.startUp();
		webhookService.startUp();
		sessionTracker.startUp();
		log.info("Reval Clan plugin started!");
		wasLoggedIn = false;
		pendingLoginNotification = false;
		clanMembership.reset();
		clanRosterReporter.reset();
		sessionTracker.setOnHeartbeatResponse(this::onChanges);

		clientThread.invoke(() -> {
			if (!owner.isActive()) return true;
			if (client.getIndexConfig() == null || client.getGameState().ordinal() < GameState.LOGIN_SCREEN.ordinal()) {
				return false;
			}

			collectionLogManager.parseCacheForCollectionLog();

			// Plugin enabled mid-game: treat it as a login so the session starts now
			// and LOGIN goes out once membership is proven (used to wait for a relog)
			if (client.getGameState() == GameState.LOGGED_IN) {
				onLoggedIn();
				sessionTracker.startSession();
			}

			return true;
		});

		syncButton.startUp();
		overlayManager.add(syncGuideOverlay);

		// Replay sessions the server never acknowledged (crash / X-out / lost response)
		sessionTracker.recoverPersistedSessions(0);

		eventBus.register(lootNotifier);
		eventBus.register(clanBrowserManager);
		clanBrowserManager.startUp();
		eventBus.register(clogPersonalBestCapture);
		eventBus.register(combatAchievementPersonalBestCapture);
		eventBus.register(clanTeamColors);
		clanTeamColors.startUp();
		overlayManager.add(registrationMarksOverlay);

		// Initialize and add the side panel
		try {
			if (SwingUtilities.isEventDispatchThread()) {
				buildSidepanel();
			} else {
				SwingUtilities.invokeAndWait(this::buildSidepanel);
			}
		} catch (Exception e) {
			log.error("Failed to initialize Reval Clan panel", e);
		}
	}

	/** Build the side panel using the configured appearance. */
	private void buildSidepanel() {
		UIConstants.setSeason(configuredSeason());
		revalPanel = new RevalPanel();
		revalPanel.init(revalApiService, client, uiAssetLoader, itemManager, spriteManager, config,
			rankIconResolver);
		revalPanel.getLeaderboardPanel().setOnOpenBrowser(clanBrowserManager::openPointsLeaderboard);
		revalPanel.getEventsPanel().setLeaguesBingoPanel(injector.getInstance(LeaguesBingoPanel.class));
		revalPanel.setOnSyncGuide(() -> {
			syncGuide.arm();
			clientThread.invoke(() -> {
				if (client.getGameState() == GameState.LOGGED_IN) {
					client.addChatMessage(ChatMessageType.GAMEMESSAGE, "",
						"Reval: Open your Collection Log - the sync button will be highlighted.", "");
				}
			});
		});
		revalPanel.showTab("PROFILE");

		BufferedImage icon = UIConstants.isSeasonal()
			? SeasonalDecoration.image(30) : uiAssetLoader.getImage("reval.png");
		navButton = NavigationButton.builder()
			.tooltip(UIConstants.season().tooltip)
			.icon(icon)
			.priority(1)
			.panel(revalPanel)
			.build();
		clientToolbar.addNavigation(navButton);
		if (client.getGameState() == GameState.LOGGED_IN && clanMembership.isMember()) {
			revalPanel.onLoggedIn();
		}
	}

	private Season configuredSeason() {
		return config.theme() == PanelTheme.REGULAR ? Season.NONE : Season.current();
	}

	/** Recreate components whose colours and decorations are chosen at construction. */
	private void rebuildSidepanel() {
		if (revalPanel == null || UIConstants.season() == configuredSeason()) return;
		String selectedTab = revalPanel.getSelectedTab();
		boolean wasOpen = revalPanel.getWrappedPanel().isShowing();
		revalPanel.shutDown();
		clientToolbar.removeNavigation(navButton);
		buildSidepanel();
		revalPanel.showTab(selectedTab);
		if (wasOpen) clientToolbar.openPanel(navButton);
	}

	@Override
	protected void shutDown() throws Exception {
		lifecycle.cancel();
		pendingLoginNotification = false;
		webhookService.shutDown();
		sessionTracker.shutDown();
		sessionTracker.setOnHeartbeatResponse(null);
		eventFilterManager.resetSession();
		log.info("Reval Clan plugin stopped!");
		clanMembership.reset();
		clanRosterReporter.reset();
		wasLoggedIn = false;

		clientThread.invoke(() -> {
			collectionLogManager.clearObtainedItems();
			sessionState.reset();
			sessionTracker.reset();
		});
		syncButton.shutDown();
		overlayManager.remove(syncGuideOverlay);
		if (revalPanel != null) {
			revalPanel.shutDown();
			revalPanel = null;
		}

		eventBus.unregister(lootNotifier);
		eventBus.unregister(clanBrowserManager);
		clanBrowserManager.shutDown();
		eventBus.unregister(clogPersonalBestCapture);
		eventBus.unregister(combatAchievementPersonalBestCapture);
		eventBus.unregister(clanTeamColors);
		clanTeamColors.shutDown();
		revalApiService.resetEventsSession();
		revalApiService.shutDown();
		overlayManager.remove(registrationMarksOverlay);

		announcementService.reset();

		// Remove the side panel
		if (navButton != null) {
			clientToolbar.removeNavigation(navButton);
			navButton = null;
		}
	}

	@Subscribe
	public void onClientShutdown(ClientShutdown event) {
		event.waitFor(sessionTracker.flush());

		// Loot still waiting for its collection log announcement goes out before the client closes
		CompletableFuture<Void> heldLoot = new CompletableFuture<>();
		clientThread.invoke(() -> {
			try {
				CompletableFuture.allOf(lootNotifier.flushPending().toArray(new CompletableFuture[0]))
					.whenComplete((ignored, error) -> heldLoot.complete(null));
			} catch (Exception e) {
				heldLoot.complete(null);
			}
		});
		event.waitFor(heldLoot);
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged gameStateChanged) {
		diaryNotifier.onGameStateChanged(gameStateChanged);
		raidPartyTracker.onGameStateChanged(gameStateChanged.getGameState());

		switch (gameStateChanged.getGameState()) {
			case LOGGED_IN:
				// LOGGED_IN also follows every region load and reconnect: only a fresh
				// login runs the login hooks, and startSession is a no-op while a
				// session is active — so this opens exactly the post-login and
				// post-hop segments.
				if (!wasLoggedIn) onLoggedIn();
				sessionTracker.startSession();
				break;

			case HOPPING:
				levelNotifier.reset();
				// Each session is one world: close this segment now, the next LOGGED_IN opens the next
				if (wasLoggedIn) sessionTracker.cutForHop();
				break;

			case LOGIN_SCREEN: {
				// Before the membership cache resets: loot still waiting out its window goes out
				lootNotifier.flushPending();
				eventFilterManager.resetSession();
				revalApiService.resetEventsSession();
				boolean wasInClan = clanMembership.isMember();
				clanMembership.reset();
				clanRosterReporter.reset();
				pendingLoginNotification = false;
				announcementService.reset();
				sessionState.reset();

				if (wasLoggedIn) {
					if (wasInClan) {
						logoutNotifier.onLogout(sessionTracker.finalizeSession());
					} else {
						// Not proven a member this login: the file waits for a login on this account that proves it
						sessionTracker.finalizeSession();
					}
					wasLoggedIn = false;

					if (revalPanel != null) {
						revalPanel.onLoggedOut();
					}
				}
				break;
			}

			default:
				break;
		}
	}

	/** Fresh login (or plugin enabled while logged in): LOGIN goes out once membership is proven on a tick. */
	private void onLoggedIn() {
		eventFilterManager.resetSession();
		wasLoggedIn = true;
		collectionLogManager.clearObtainedItems();
		pendingLoginNotification = true;
	}

	@Subscribe
	public void onVarClientIntChanged(VarClientIntChanged event) {
		if (event.getIndex() == VarClientID.ACCOUNT_SUMMARY_PLAYTIME) {
			sessionTracker.onPlaytimeVarcChanged();
		}
	}

	/** Runs once per login, the tick membership is proven. */
	private void onClanValidated() {
		eventFilterManager.setOnFiltersApplied(varbitNotifier::syncBaselines);

		if (pendingLoginNotification) {
			pendingLoginNotification = false;
			loginNotifier.onLogin(this::onChanges);
		}

		// This account is a member: its sessions recorded before we knew can go out now
		sessionTracker.recoverPersistedSessions(client.getAccountHash());

		if (revalPanel != null) {
			revalPanel.onLoggedIn();
		}
	}

	private void onChanges(JsonObject response) {
		clientThread.invokeLater(() -> {
			if (!wasLoggedIn || !clanMembership.isMember()) return;
			JsonObject changes = response != null && response.has("changes") && response.get("changes").isJsonObject()
				? response.getAsJsonObject("changes") : null;
			eventFilterManager.onServerVersion(changeVersion(changes, "filters"));
			announcementService.onServerVersion(changeVersion(changes, "notifications"));
			if (revalPanel != null) revalPanel.onAccountReady();
		});
	}

	private static String changeVersion(JsonObject changes, String key) {
		if (changes == null || !changes.has(key) || !changes.get(key).isJsonPrimitive()
			|| !changes.get(key).getAsJsonPrimitive().isString()) return null;
		String value = changes.get(key).getAsString();
		return value.isEmpty() ? null : value;
	}

	@Subscribe
	public void onGameTick(GameTick gameTick) {
		// The session and its kill attribution record regardless of clan state — only sending is gated
		sessionTracker.onGameTick();
		killTracker.onGameTick();
		raidPartyTracker.onGameTick();

		// Re-read the clan sources; flips to member exactly once per login
		if (clanMembership.refresh()) onClanValidated();

		if (!clanMembership.isMember()) return;

		announcementService.onGameTick();
		lootNotifier.onGameTick();
		varbitNotifier.onGameTick();
		killCountNotifier.onTick();
		diaryNotifier.onGameTick();
		petNotifier.onGameTick();

		eventFilterManager.onGameTick();
		clanRosterReporter.onGameTick();

		// Server flagged our fingerprint stale — repair with a full sync. Polled
		// here (not invokeLater from the ack) because a stale ack can arrive on a
		// LOGOUT response: GameTick only fires while logged in, so the repair
		// naturally waits for the next login.
		if (syncStateManager.consumeFullSyncRequest()) {
			syncNotifier.triggerSync();
		}
	}

	/**
	 * Handles collection log script events to track obtained items
	 * Script 4100 fires when collection log opens and for each item;
	 * the notification scripts carry the collection log popup
	 */
	@Subscribe
	public void onScriptPreFired(ScriptPreFired preFired) {
		if (!clanMembership.isMember()) return;

		// Collection log popup: can name a pet when no chat line does
		petNotifier.onScript(preFired.getScriptId());

		if (preFired.getScriptId() == 4100) {
			try {
				Object[] args = preFired.getScriptEvent().getArguments();
				if (args == null || args.length < 3) return;

				int itemId = (int) args[1];
				int itemCount = (int) args[2];
				String itemName = itemManager.getItemComposition(itemId).getName();
				collectionLogManager.onCollectionLogItemObtained(itemId, itemCount, itemName);
			} catch (Exception e) {
				log.error("Error capturing collection log item", e);
			}
		}
	}

	@Subscribe
	public void onChatMessage(ChatMessage event) {
		raidPartyTracker.onChatMessage(event.getType(), event.getMessage());
		if (!clanMembership.isMember()) return;

		String cleanMessage = Text.removeTags(event.getMessage().replace("<br>", " "))
			.replace('\u00A0', ' ').trim();

		ChatMessageType type = event.getType();

		chatNotifier.onChatMessage(type, event.getName(), cleanMessage);

		if (type == ChatMessageType.GAMEMESSAGE ||
			type == ChatMessageType.SPAM ||
			type == ChatMessageType.ENGINE) {
			petNotifier.onChatMessage(cleanMessage);
			lootNotifier.onGameMessage(cleanMessage);
			killCountNotifier.onChatMessage(cleanMessage);
			clueNotifier.onChatMessage(cleanMessage);
			combatAchievementNotifier.onChatMessage(cleanMessage);
			collectionNotifier.onChatMessage(cleanMessage);
		} else if (type == ChatMessageType.CLAN_MESSAGE) {
			// Raw: clan broadcasts carry their numbers in template tags that removeTags would drop
			petNotifier.onClanNotification(event.getMessage());
			lootNotifier.onClanNotification(event.getMessage());
		}
	}

	@Subscribe
	public void onStatChanged(StatChanged event) {
		sessionTracker.onStatChanged();
		if (!clanMembership.isMember()) return;
		levelNotifier.onStatChanged(event);
	}

	@Subscribe
	public void onWidgetLoaded(WidgetLoaded event) {
		if (!clanMembership.isMember()) return;
		questNotifier.onWidgetLoaded(event);
		clueNotifier.onWidgetLoaded(event);
	}

	@Subscribe
	public void onActorDeath(ActorDeath event) {
		lootNotifier.onActorDeath(event);
		// A raid's final boss saves the party for an outside-chest claim
		raidPartyTracker.onActorDeath(event);
		KillTracker.KillData kill = killTracker.onActorDeath(event);
		// Archive practice replays bosses on demand, so its kills never count as ordinary kills
		if (kill != null && raidPartyTracker.isArchivePractice()) kill = null;
		// Kills feed the session accumulator regardless of clan state
		if (kill != null) sessionTracker.addKill(kill.npcName);
		if (!clanMembership.isMember()) return;
		deathNotifier.onActorDeath(event);
		if (kill != null) detailedKillNotifier.onKill(kill);
	}

	@Subscribe
	public void onHitsplatApplied(HitsplatApplied event) {
		killTracker.onHitsplatApplied(event);
	}

	@Subscribe
	public void onNpcDespawned(NpcDespawned event) {
		// Not gated on membership: must always evict the accumulator entry
		// so damaged-but-never-died NPCs don't pin memory
		killTracker.onNpcDespawned(event);
	}

	@Subscribe
	public void onInteractingChanged(InteractingChanged event) {
		if (!clanMembership.isMember()) return;
		deathNotifier.onInteractingChanged(event);
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged event) {
		if (!clanMembership.isMember()) return;
		diaryNotifier.onVarbitChanged(event);
		varbitNotifier.onVarbitChanged(event);
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event) {
		if (!"revalclan".equals(event.getGroup())) return;

		if ("theme".equals(event.getKey())) {
			SwingUtilities.invokeLater(lifecycle.guard(this::rebuildSidepanel));
		} else if ("hideCompletedItems".equals(event.getKey()) && revalPanel != null) {
			revalPanel.getProfilePanel().rebuild();
		}
	}

	/** Shares RuneLite's dispatcher/pool while keeping Reval's timeout policy in one binding. */
	@Provides @Singleton @Named("reval-http")
	OkHttpClient provideHttpClient(OkHttpClient shared) {
		return shared.newBuilder().callTimeout(30, TimeUnit.SECONDS).build();
	}

	@Provides
	RevalClanConfig provideConfig(ConfigManager configManager) {
		return configManager.getConfig(RevalClanConfig.class);
	}
}

