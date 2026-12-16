package com.revalclan.ui;

import com.revalclan.api.RevalApiService;
import com.revalclan.api.events.EventsResponse;
import com.revalclan.api.events.MySignUpsResponse;
import com.revalclan.ui.components.BuyInNotice;
import com.revalclan.ui.components.SignUpSection;
import com.revalclan.ui.components.EventCard;
import com.revalclan.ui.components.Labels;
import com.revalclan.ui.components.LoginPrompt;
import com.revalclan.ui.components.PanelTitle;
import com.revalclan.ui.components.RefreshButton;
import com.revalclan.ui.components.ScrollWrap;
import com.revalclan.ui.constants.UIConstants;
import com.revalclan.ui.leaguesbingo.LeaguesBingoPanel;
import com.revalclan.util.ClanRankIconResolver;
import net.runelite.api.Client;
import net.runelite.client.ui.FontManager;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class EventsPanel extends JPanel {
	private RevalApiService apiService;
	private Client client;

	private final CardLayout cardLayout;
	private final JPanel noticeLayer;
	private final JPanel cardContainer;
	private JPanel contentPanel;
	private JPanel eventsListPanel;
	private RefreshButton refreshButton;
	private LeaguesBingoPanel leaguesBingoPanel;

	private String currentTab = "active";
	private boolean userSelectedTab = false;
	private List<EventsResponse.EventSummary> allEvents = new ArrayList<>();
	private long currentAccountHash = -1;
	private String currentPlayerName = null;

	private JButton upcomingTab;
	private JButton activeTab;

	public EventsPanel() {
		setLayout(new BorderLayout());
		setBackground(UIConstants.BACKGROUND);

		contentPanel = new JPanel();
		contentPanel.setLayout(new BoxLayout(contentPanel, BoxLayout.Y_AXIS));
		contentPanel.setBackground(UIConstants.BACKGROUND);
		contentPanel.setBorder(new EmptyBorder(12, 10, 10, 10));

		JScrollPane scrollPane = ScrollWrap.of(contentPanel);

		showNotLoggedIn();

		cardLayout = new CardLayout();
		cardContainer = new JPanel(cardLayout);
		cardContainer.setBackground(UIConstants.BACKGROUND);
		cardContainer.add(scrollPane, "LIST");

		// The buy-in notice floats over the list inside the panel; no window, no focus grab
		noticeLayer = new JPanel(new GridBagLayout()) {
			@Override
			protected void paintComponent(Graphics g) {
				g.setColor(new Color(0, 0, 0, 150));
				g.fillRect(0, 0, getWidth(), getHeight());
			}
		};
		noticeLayer.setOpaque(false);
		noticeLayer.setVisible(false);
		noticeLayer.addMouseListener(new java.awt.event.MouseAdapter() {}); // swallow clicks meant for the list
		JPanel layers = new JPanel() {
			@Override
			public boolean isOptimizedDrawingEnabled() {
				return false; // children overlap
			}
		};
		layers.setLayout(new OverlayLayout(layers));
		layers.add(noticeLayer);
		layers.add(cardContainer);
		add(layers, BorderLayout.CENTER);
	}

	private ClanRankIconResolver rankIcons;
	/** Told after each load whether any event still waits for this account's check-in. EDT. */
	private Consumer<Boolean> onCheckInDue;

	public void setOnCheckInDue(Consumer<Boolean> onCheckInDue) {
		this.onCheckInDue = onCheckInDue;
	}

	public void init(RevalApiService apiService, Client client, ClanRankIconResolver rankIcons) {
		this.apiService = apiService;
		this.client = client;
		this.rankIcons = rankIcons;
	}

	/** The injector-built board browser; shown when a bingo (regular or Leagues) card is opened. */
	public void setLeaguesBingoPanel(LeaguesBingoPanel panel) {
		leaguesBingoPanel = panel;
		panel.setOnClose(this::showList);
		cardContainer.add(panel, "LEAGUES_BINGO");
	}

	private void showList() {
		cardLayout.show(cardContainer, "LIST");
	}

	private void openLeaguesBingo(EventsResponse.EventSummary event) {
		if (leaguesBingoPanel == null) return;
		leaguesBingoPanel.open(event);
		cardLayout.show(cardContainer, "LEAGUES_BINGO");
	}

	private boolean memberSession;
	private int loadGeneration;

	/** Validation updates the prompt but never requests the event list. */
	public void onLoginReady() {
		memberSession = true;
		loadGeneration++;
		allEvents = new ArrayList<>();
		buildFullUI();
		eventsListPanel.removeAll();
		eventsListPanel.add(new JLabel("Click Events or Refresh to load events."));
		eventsListPanel.revalidate();
		eventsListPanel.repaint();
	}

	public void onLoggedOut() {
		memberSession = false;
		noticeLayer.setVisible(false);
		loadGeneration++;
		allEvents = new ArrayList<>();
		if (leaguesBingoPanel != null) leaguesBingoPanel.reset();
		showList();
		showNotLoggedIn();
	}

	public void refresh() {
		if (!memberSession || client == null || client.getAccountHash() == -1) {
			showNotLoggedIn();
			return;
		}

		buildFullUI();
		currentAccountHash = client.getAccountHash();
		currentPlayerName = client.getLocalPlayer() != null ? client.getLocalPlayer().getName() : null;
		loadEvents();
	}

	private void buildFullUI() {
		contentPanel.removeAll();

		// Header
		JPanel header = new JPanel(new BorderLayout());
		header.setOpaque(false);
		header.setAlignmentX(Component.LEFT_ALIGNMENT);
		header.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));

		header.add(new PanelTitle("EVENTS"), BorderLayout.WEST);
		refreshButton = new RefreshButton(this::refresh);
		header.add(refreshButton, BorderLayout.EAST);

		contentPanel.add(header);
		contentPanel.add(Box.createRigidArea(new Dimension(0, 12)));

		// Tab bar
		contentPanel.add(buildTabBar());
		contentPanel.add(Box.createRigidArea(new Dimension(0, 12)));

		// Events list
		eventsListPanel = new JPanel();
		eventsListPanel.setLayout(new BoxLayout(eventsListPanel, BoxLayout.Y_AXIS));
		eventsListPanel.setBackground(UIConstants.BACKGROUND);
		eventsListPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
		contentPanel.add(eventsListPanel);

		showLoading();
		contentPanel.revalidate();
		contentPanel.repaint();
	}

	private JPanel buildTabBar() {
		JPanel tabBar = new JPanel(new GridLayout(1, 2, 4, 0));
		tabBar.setOpaque(false);
		tabBar.setAlignmentX(Component.LEFT_ALIGNMENT);
		tabBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));

		upcomingTab = createTabButton("Upcoming", "upcoming", UIConstants.ACCENT_BLUE);
		activeTab = createTabButton("Active", "active", UIConstants.ACCENT_GREEN);

		tabBar.add(upcomingTab);
		tabBar.add(activeTab);

		updateTabSelection();
		return tabBar;
	}

	private JButton createTabButton(String text, String tabId, Color accentColor) {
		JButton btn = new JButton(text) {
			@Override
			protected void paintComponent(Graphics g) {
				Graphics2D g2d = (Graphics2D) g.create();
				g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

				boolean isActive = currentTab.equals(tabId);
				g2d.setColor(isActive ? UIConstants.TAB_ACTIVE : getModel().isRollover() ? UIConstants.TAB_HOVER : UIConstants.CARD_BG);
				g2d.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 8, 8));

				if (isActive) {
					g2d.setColor(accentColor);
					g2d.setStroke(new BasicStroke(2));
					g2d.drawLine(0, getHeight() - 2, getWidth(), getHeight() - 2);
				}

				g2d.dispose();
				super.paintComponent(g);
			}
		};

		btn.setFont(FontManager.getRunescapeSmallFont());
		btn.setBackground(null);
		btn.setBorderPainted(false);
		btn.setContentAreaFilled(false);
		btn.setFocusPainted(false);
		btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

		btn.addActionListener(e -> {
			currentTab = tabId;
			userSelectedTab = true;
			updateTabSelection();
			displayEvents();
		});

		return btn;
	}

	private void updateTabSelection() {
		upcomingTab.setForeground(currentTab.equals("upcoming") ? UIConstants.ACCENT_BLUE : UIConstants.TEXT_SECONDARY);
		activeTab.setForeground(currentTab.equals("active") ? UIConstants.ACCENT_GREEN : UIConstants.TEXT_SECONDARY);
		upcomingTab.repaint();
		activeTab.repaint();
	}

	private void loadEvents() {
		if (apiService == null) {
			showError("API service not initialized");
			return;
		}
		showLoading();
		final int generation = ++loadGeneration;
		apiService.fetchEvents(response -> apiService.fetchMySignUps(currentAccountHash,
				mine -> onEventsLoaded(withMySignUps(response, mine), generation),
				ignored -> onEventsLoaded(response, generation)),
			error -> onError(error, generation));
	}

	/** Copies the account's own sign-up (status, flag, note) and requirement checks onto the events. */
	private static EventsResponse withMySignUps(EventsResponse response, MySignUpsResponse mine) {
		if (response == null || response.getData() == null || response.getData().getEvents() == null
			|| mine == null || mine.getData() == null) return response;
		for (EventsResponse.EventSummary event : response.getData().getEvents()) {
			event.setMineLoaded(true);
			if (mine.getData().getSignUps() != null) {
				for (MySignUpsResponse.SignUp signUp : mine.getData().getSignUps()) {
					if (!event.getId().equals(signUp.getEventId())) continue;
					event.setMyStatus(signUp.getStatus());
					event.setMyFlag(signUp.getFlag());
					event.setMyNote(signUp.getNote());
					event.setMyConfirmedAt(signUp.getConfirmedAt());
				}
			}
			List<EventsResponse.Requirement> requirements = event.getRequirements();
			if (mine.getData().getRequirementChecks() == null || requirements == null) continue;
			for (MySignUpsResponse.RequirementChecks found : mine.getData().getRequirementChecks()) {
				if (!event.getId().equals(found.getEventId()) || found.getChecks() == null) continue;
				for (int i = 0; i < requirements.size() && i < found.getChecks().size(); i++) {
					requirements.get(i).setHave(found.getChecks().get(i).getHave());
					requirements.get(i).setMet(found.getChecks().get(i).isMet());
				}
			}
		}
		return response;
	}

	private void onEventsLoaded(EventsResponse response, int generation) {
		SwingUtilities.invokeLater(() -> {
			if (generation != loadGeneration || !memberSession) return;
			if (refreshButton != null) refreshButton.setLoading(false);
			allEvents = response != null && response.getData() != null && response.getData().getEvents() != null
				? response.getData().getEvents() : new ArrayList<>();

			// Until the user picks a tab themselves, land on the one with content:
			// Active when anything is live, otherwise Upcoming when something is scheduled
			if (!userSelectedTab) {
				boolean hasActive = allEvents.stream().anyMatch(EventsResponse.EventSummary::isCurrentlyActive);
				boolean hasUpcoming = allEvents.stream().anyMatch(EventsResponse.EventSummary::isUpcoming);
				currentTab = (!hasActive && hasUpcoming) ? "upcoming" : "active";
				updateTabSelection();
			}

			displayEvents();
			if (onCheckInDue != null && allEvents.stream().anyMatch(EventsResponse.EventSummary::isMineLoaded)) {
				onCheckInDue.accept(allEvents.stream().anyMatch(EventsResponse.EventSummary::needsMyCheckIn));
			}
		});
	}

	private void onError(Exception e, int generation) {
		SwingUtilities.invokeLater(() -> {
			if (generation != loadGeneration || !memberSession) return;
			if (refreshButton != null) refreshButton.setLoading(false);
			showError("Failed to load events: " + e.getMessage());
		});
	}

	private void displayEvents() {
		eventsListPanel.removeAll();

		List<EventsResponse.EventSummary> filtered = allEvents.stream()
			.filter(e -> {
				switch (currentTab) {
					case "upcoming": return e.isUpcoming();
					case "active": return e.isCurrentlyActive();
					default: return true;
				}
			})
			.sorted(getComparator())
			.collect(Collectors.toList());

		if (filtered.isEmpty()) {
			showEmptyState();
		} else {
			for (EventsResponse.EventSummary event : filtered) {
				Runnable onOpen = event.hasOpenableBoards() ? () -> openLeaguesBingo(event) : null;
				EventCard card = new EventCard(event, event.isCurrentlyActive(), currentPlayerName, signUpActions, onOpen);
				card.setAlignmentX(Component.LEFT_ALIGNMENT);
				card.setMaximumSize(new Dimension(Integer.MAX_VALUE, card.getPreferredSize().height));
				eventsListPanel.add(card);
			}
		}

		eventsListPanel.revalidate();
		eventsListPanel.repaint();
	}

	private Comparator<EventsResponse.EventSummary> getComparator() {
		if ("upcoming".equals(currentTab)) {
			return Comparator.comparing(EventsResponse.EventSummary::getStartDate);
		}
		return Comparator.comparing(EventsResponse.EventSummary::getEndDate);
	}

	/** Sign-up calls from the cards; a success reloads the list so every card shows the new state. */
	private final SignUpSection.Actions signUpActions = new SignUpSection.Actions() {
		@Override
		public void register(EventsResponse.EventSummary event, String flag, String note, Consumer<String> done) {
			if (!canAct(done)) return;
			long account = currentAccountHash;
			apiService.registerForEvent(event.getId(), account, flag, note, response -> {
				done.accept(null);
				SwingUtilities.invokeLater(() -> {
					if (!sameSession(account)) return;
					Long buyIn = event.getBuyInGp();
					if (buyIn != null && buyIn > 0) showBuyIn(event);
					refresh();
				});
			}, error -> done.accept(error.getMessage()));
		}

		@Override
		public void saveFlag(EventsResponse.EventSummary event, String flag, String note, Consumer<String> done) {
			if (!canAct(done)) return;
			long account = currentAccountHash;
			apiService.setRegistrationFlag(event.getId(), account, flag, note,
				response -> { done.accept(null); refreshIfSame(account); },
				error -> done.accept(error.getMessage()));
		}

		@Override
		public void withdraw(EventsResponse.EventSummary event, Consumer<String> done) {
			if (!canAct(done)) return;
			long account = currentAccountHash;
			apiService.cancelEventRegistration(event.getId(), account,
				response -> { done.accept(null); refreshIfSame(account); },
				error -> done.accept(error.getMessage()));
		}

		@Override
		public void confirm(EventsResponse.EventSummary event, Consumer<String> done) {
			if (!canAct(done)) return;
			long account = currentAccountHash;
			apiService.confirmCheckIn(event.getId(), account,
				response -> {
					event.setMyConfirmedAt(java.time.Instant.now().toString()); // shown until the refresh lands
					done.accept(null);
					refreshIfSame(account);
				},
				error -> done.accept(error.getMessage()));
		}

		@Override
		public void showBuyIn(EventsResponse.EventSummary event) {
			EventsPanel.this.showBuyIn(event);
		}

		private boolean canAct(Consumer<String> done) {
			if (apiService != null && currentAccountHash != -1) return true;
			done.accept("Log in to sign up");
			return false;
		}

		/** A reply that lands after logout or an account switch is dropped. EDT only. */
		private boolean sameSession(long account) {
			return memberSession && currentAccountHash == account;
		}

		private void refreshIfSame(long account) {
			SwingUtilities.invokeLater(() -> { if (sameSession(account)) refresh(); });
		}
	};

	/** After signing up (and from the Pay button): the buy-in to pay and who to pay. EDT only. */
	private void showBuyIn(EventsResponse.EventSummary event) {
		noticeLayer.removeAll();
		BuyInNotice notice = new BuyInNotice(event.getName(), event.getBuyInGp(),
			(rank, label) -> { if (rankIcons != null) rankIcons.apply(rank, label, 13); },
			() -> { noticeLayer.setVisible(false); noticeLayer.removeAll(); });
		notice.setPreferredSize(new Dimension(205, notice.getPreferredSize().height));
		noticeLayer.add(notice);
		noticeLayer.setVisible(true);
		noticeLayer.revalidate();
		noticeLayer.repaint();
	}

	private void showLoading() {
		eventsListPanel.removeAll();
		eventsListPanel.add(messageArea(Labels.small("Loading events...", UIConstants.TEXT_MUTED), 150));
		eventsListPanel.revalidate();
		eventsListPanel.repaint();
	}

	private void showNotLoggedIn() { LoginPrompt.showIn(contentPanel, "Events"); }

	private void showEmptyState() {
		String message = currentTab.equals("upcoming") ? "No upcoming events"
			: "No active events right now";
		eventsListPanel.add(messageArea(Labels.small(message, UIConstants.TEXT_MUTED), 200));
	}

	private void showError(String message) {
		eventsListPanel.removeAll();

		JPanel errorPanel = Labels.column();
		errorPanel.setBorder(new EmptyBorder(40, 0, 40, 0));

		JLabel text = Labels.small(message, UIConstants.TEXT_MUTED);
		text.setAlignmentX(Component.CENTER_ALIGNMENT);

		JButton retryBtn = new JButton("Retry");
		retryBtn.setFont(FontManager.getRunescapeSmallFont());
		retryBtn.setAlignmentX(Component.CENTER_ALIGNMENT);
		retryBtn.addActionListener(e -> loadEvents());

		errorPanel.add(text);
		errorPanel.add(Box.createRigidArea(new Dimension(0, 12)));
		errorPanel.add(retryBtn);

		eventsListPanel.add(messageArea(errorPanel, 200));
		eventsListPanel.revalidate();
		eventsListPanel.repaint();
	}

	/** Centres content in a transparent area of the list that grows to at most maxHeight. */
	private static JPanel messageArea(JComponent content, int maxHeight) {
		JPanel wrapper = new JPanel(new GridBagLayout());
		wrapper.setOpaque(false);
		wrapper.setMaximumSize(new Dimension(Integer.MAX_VALUE, maxHeight));
		wrapper.add(content);
		return wrapper;
	}
}
