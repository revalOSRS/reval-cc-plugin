package com.revalclan.ui.leaguesbingo;

import com.revalclan.util.RequestScope;

import com.revalclan.api.RevalApiService;
import com.revalclan.api.events.EventsResponse;
import com.revalclan.api.leaguesbingo.LeaguesBingoMeResponse;
import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.Board;
import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.Payload;
import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.Team;
import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.Tile;
import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.UnlockedRegion;
import com.revalclan.api.tileclaims.TileClaimsResponse;
import com.revalclan.api.tileclaims.TileClaimsResponse.TileClaims;
import com.revalclan.ui.components.AccentButton;
import com.revalclan.ui.components.AccentCard;
import com.revalclan.ui.components.BackButton;
import com.revalclan.ui.components.Clickable;
import com.revalclan.ui.components.DotIcon;
import com.revalclan.ui.components.Labels;
import com.revalclan.ui.components.PanelTitle;
import com.revalclan.ui.components.ProgressBar;
import com.revalclan.ui.components.RefreshButton;
import com.revalclan.ui.components.ScrollWrap;
import com.revalclan.ui.constants.UIConstants;
import com.revalclan.util.TeamColor;
import net.runelite.api.Client;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.ui.FontManager;

import javax.inject.Inject;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Bingo boards inside the side panel. Leagues Bingo: pick a team, pick one of
 * its region boards, then browse the tiles. Regular bingo (adapted into the
 * same payload shape): pick a team and land straight on its one board.
 * Mirrors the homepage, fed by the same public payloads, sized for the 225px
 * RuneLite panel. On the viewer's own team the tiles also show who is
 * "working on it", with a toggle in the tile card.
 */
public class LeaguesBingoPanel extends JPanel {
	private enum View { TEAMS, BOARDS, BOARD }

	private static final long FRESH_MS = 45_000;
	private static final int TEXT_WIDTH = 158;

	private final RevalApiService api;
	private final Client client;
	private final SpriteManager spriteManager;
	private final TileIcons tileIcons;
	private Runnable onClose = () -> {};

	private final BackButton backButton;
	private final JLabel titleLabel;
	private final RefreshButton refreshButton;
	private final JPanel body;
	private final JScrollPane scroll;

	private EventsResponse.EventSummary event;
	private Payload payload;
	/** What the backend says this account may do here; null until answered. */
	private LeaguesBingoMeResponse.Viewer me;
	private long loadedAt;
	private boolean loading;
	private boolean picking;
	/** The viewer's own team's "working on it" claims; null until answered or when not on a team. */
	private TileClaims claims;
	private boolean claiming;
	private RequestScope scope = new RequestScope();
	private String loadError;

	private View view = View.TEAMS;
	private String teamId;
	private String region;
	private String tileId;
	private BoardGridView grid;
	private JPanel tileDetailHolder;

	@Inject
	public LeaguesBingoPanel(RevalApiService api, Client client, ItemManager itemManager, SpriteManager spriteManager) {
		this.api = api;
		this.client = client;
		this.spriteManager = spriteManager;
		this.tileIcons = new TileIcons(itemManager);

		setLayout(new BorderLayout());
		setBackground(UIConstants.BACKGROUND);

		JPanel header = new JPanel(new BorderLayout());
		header.setBackground(UIConstants.CARD_BG);
		header.setBorder(new EmptyBorder(6, 6, 6, 6));
		backButton = new BackButton("< Back", this::back);
		titleLabel = new PanelTitle("", JLabel.CENTER);
		refreshButton = new RefreshButton(this::refresh);
		header.add(backButton, BorderLayout.WEST);
		header.add(titleLabel, BorderLayout.CENTER);
		header.add(refreshButton, BorderLayout.EAST);
		add(header, BorderLayout.NORTH);

		body = new JPanel();
		body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
		body.setBackground(UIConstants.BACKGROUND);
		body.setBorder(new EmptyBorder(10, 8, 12, 8));
		scroll = ScrollWrap.of(body);
		add(scroll, BorderLayout.CENTER);
	}

	/** Called when the user backs out of the team list. */
	public void setOnClose(Runnable onClose) {
		this.onClose = onClose;
	}

	// ==================== Navigation ====================

	/** Show the event, starting at the team list. Re-uses a recent payload. */
	public void open(EventsResponse.EventSummary event) {
		boolean sameEvent = this.event != null && this.event.getId().equals(event.getId());
		if (!sameEvent) reset();
		this.event = event;
		view = View.TEAMS;
		loadError = null;
		if (payload == null || System.currentTimeMillis() - loadedAt > FRESH_MS) {
			load();
		}
		render(true);
	}

	public void refresh() {
		if (event != null && !loading) load();
	}

	/** Forget everything, including who may pick: the next account starts clean. */
	public void reset() {
		scope.cancel();
		scope = new RequestScope();
		loading = false;
		picking = false;
		event = null;
		payload = null;
		me = null;
		claims = null;
		claiming = false;
		loadedAt = 0;
		loadError = null;
		teamId = null;
		region = null;
		tileId = null;
		view = View.TEAMS;
		grid = null;
		tileDetailHolder = null;
		body.removeAll();
		refreshButton.setLoading(false);
	}

	private void back() {
		tileId = null;
		switch (view) {
			case BOARD:
				view = payload != null && payload.isTeamBoards() ? View.TEAMS : View.BOARDS;
				break;
			case BOARDS:
				view = View.TEAMS;
				break;
			default:
				onClose.run();
				return;
		}
		render(true);
	}

	private void showBoards(Team team) {
		teamId = team.getId();
		region = null;
		tileId = null;
		view = View.BOARDS;
		render(true);
	}

	/** Leagues: the team's region list. Regular bingo: the team's one board. */
	private void openTeam(Team team) {
		if (payload.isTeamBoards()) {
			teamId = team.getId();
			showBoard(team.getId());
		} else {
			showBoards(team);
		}
	}

	private void showBoard(String regionId) {
		region = regionId;
		tileId = null;
		view = View.BOARD;
		render(true);
	}

	// ==================== Loading ====================

	private void load() {
		scope.cancel();
		RequestScope owner = scope = new RequestScope();
		loading = true;
		// A claim write still in flight lost its scope; free the button, the reload brings its result.
		claiming = false;
		loadError = null;
		refreshButton.setLoading(true);
		Consumer<Exception> onError = error -> SwingUtilities.invokeLater(() -> {
			if (!owner.isActive()) return;
			loading = false;
			refreshButton.setLoading(false);
			loadError = error.getMessage();
			render(false);
		});
		loadClaims();
		if (event.isLeaguesBingo()) {
			loadViewer();
			api.fetchLeaguesBingoEvent(event.getId(),
				response -> onLoaded(owner, response::getData), onError);
		} else {
			api.fetchBingoEvent(event.getId(),
				response -> onLoaded(owner, () -> response.getData() != null ? RegularBingoAdapter.toPayload(response.getData()) : null), onError);
		}
	}

	/** The payload is only read once the request is known to still be wanted. */
	private void onLoaded(RequestScope owner, Supplier<Payload> loaded) {
		SwingUtilities.invokeLater(() -> {
			if (!owner.isActive()) return;
			loading = false;
			refreshButton.setLoading(false);
			payload = loaded.get();
			loadedAt = System.currentTimeMillis();
			render(false);
		});
	}

	/** The own team's claims; a failure (or no team) just hides the claim UI. */
	private void loadClaims() {
		RequestScope owner = scope;
		long accountHash = client != null ? client.getAccountHash() : -1;
		if (accountHash == -1) return;
		api.fetchTileClaims(event.getId(), accountHash,
			response -> SwingUtilities.invokeLater(() -> {
				if (!owner.isActive()) return;
				claims = response.getData();
				if (payload != null) render(false);
			}),
			error -> SwingUtilities.invokeLater(() -> {
				if (!owner.isActive()) return;
				claims = null;
				if (payload != null) render(false);
			}));
	}

	/** Ask the backend what this account may do; a failure just hides the pick buttons. */
	private void loadViewer() {
		RequestScope owner = scope;
		long accountHash = client != null ? client.getAccountHash() : -1;
		if (accountHash == -1) return;
		api.fetchLeaguesBingoMe(event.getId(), accountHash,
			response -> SwingUtilities.invokeLater(() -> {
				if (!owner.isActive()) return;
				me = response.getData();
				if (view != View.TEAMS) render(false);
			}),
			error -> SwingUtilities.invokeLater(() -> {
				if (owner.isActive()) me = null;
			}));
	}

	// ==================== Rendering ====================

	private void render(boolean scrollToTop) {
		body.removeAll();
		grid = null;
		tileDetailHolder = null;

		Team team = payload != null ? payload.teamById(teamId) : null;
		if (view != View.TEAMS && team == null) view = View.TEAMS;

		// Board views always have a team, and so a payload: without one the view fell back to TEAMS above.
		switch (view) {
			case BOARDS:
				setHeader("< Teams", team.getName(), teamColor(team));
				buildBoardsView(team);
				break;
			case BOARD:
				if (payload.isTeamBoards()) {
					setHeader("< Teams", team.getName(), teamColor(team));
				} else {
					setHeader("< Boards", LeaguesRegions.byId(region).getDisplayName(), LeaguesRegions.byId(region).getAccent());
				}
				buildBoardView(team);
				break;
			default:
				setHeader("< Events", event != null ? event.getName() : "", UIConstants.ACCENT_GOLD);
				if (payload == null) {
					body.add(statusView());
				} else {
					buildTeamsView();
				}
		}

		body.revalidate();
		body.repaint();
		if (scrollToTop) {
			SwingUtilities.invokeLater(() -> scroll.getVerticalScrollBar().setValue(0));
		}
	}

	private void setHeader(String backText, String title, Color titleColor) {
		backButton.setText(backText);
		titleLabel.setText(title);
		titleLabel.setForeground(titleColor);
	}

	private JComponent statusView() {
		if (loading) return hint("Loading boards...");
		if (loadError != null) {
			return Labels.centered(Labels.wrapped("Failed to load: " + loadError, FontManager.getRunescapeSmallFont(), UIConstants.ERROR_COLOR, TEXT_WIDTH + 20));
		}
		return hint("No board data");
	}

	/** A centered muted line: loading, empty and "pick something" states. */
	private static JComponent hint(String text) {
		return Labels.centered(Labels.small(text, UIConstants.TEXT_MUTED));
	}

	/** Vertical space between the stacked body sections. */
	private void gap(int height) {
		body.add(Box.createVerticalStrut(height));
	}

	// ---------- Teams ----------

	private void buildTeamsView() {
		body.add(TeamCards.eventSummary(payload));
		gap(10);
		body.add(Labels.sectionTitle("Standings"));
		gap(6);

		List<Team> teams = new ArrayList<>(payload.getTeams());
		teams.sort(Comparator.comparingInt(Team::getScore).reversed()
			.thenComparing(Comparator.comparingInt(Team::getUniqueCompletedTiles).reversed()));
		if (teams.isEmpty()) {
			body.add(hint("No teams yet"));
			return;
		}

		String me = localPlayerName();
		int rank = 1;
		for (Team team : teams) {
			boolean mine = team.hasMember(me) || claims != null && claims.isOwnTeam(team.getId());
			body.add(TeamCards.row(team, rank++, mine, !payload.isTeamBoards(), () -> openTeam(team)));
			gap(6);
		}
		gap(4);
		body.add(hint(payload.isTeamBoards() ? "Pick a team to see its board" : "Pick a team to see its boards"));
	}

	// ---------- Boards ----------

	private void buildBoardsView(Team team) {
		body.add(TeamCards.chip(team, payload, true));
		gap(10);
		body.add(Labels.sectionTitle("Boards"));
		gap(6);

		// Unlocked boards in the order the team unlocked them, locked ones after.
		List<Board> boards = new ArrayList<>(payload.getBoards());
		boards.sort(Comparator.comparing((Board b) -> team.hasUnlocked(b.getRegion()) ? 0 : 1)
			.thenComparing(b -> unlockedAt(team, b.getRegion()), Comparator.nullsLast(Comparator.naturalOrder()))
			.thenComparingInt(b -> LeaguesRegions.order(b.getRegion())));

		for (Board board : boards) {
			AccentCard card = boardSummary(team, board, UIConstants.TEXT_PRIMARY, true);
			Clickable.onPress(card, () -> showBoard(board.getRegion()), card::setHovered);
			body.add(card);
			gap(6);
		}
	}

	/** ISO-8601 timestamps sort correctly as strings. */
	private static String unlockedAt(Team team, String region) {
		UnlockedRegion u = team.unlockFor(region);
		return u != null ? u.getUnlockedAt() : null;
	}

	/** Summary block shared by the board list and the board header; bottom slot = unlock button or progress bar. */
	private AccentCard boardSummary(Team team, Board board, Color nameColor, boolean hoverable) {
		LeaguesRegions.Region meta = boardMeta(team, board);
		BoardStats stats = BoardStats.of(team, board);
		JComponent bottom = canUnlock(team, board, stats) ? unlockButton(team, board) : new ProgressBar(stats.percent(), meta.getAccent());
		return BoardSummaryCard.build(meta, stats, board, spriteManager, nameColor, hoverable, bottom);
	}

	// ---------- Board ----------

	private void buildBoardView(Team team) {
		Board board = payload.boardFor(region);
		if (board == null) {
			body.add(hint("Board not found"));
			return;
		}
		LeaguesRegions.Region meta = boardMeta(team, board);
		BoardStats stats = BoardStats.of(team, board);

		body.add(TeamCards.chip(team, payload, false));
		gap(8);
		body.add(boardSummary(team, board, meta.getAccent(), false));
		gap(10);

		TileClaims own = ownClaims(team);
		grid = new BoardGridView(payload, team, board, meta, stats, tileIcons, tileId, own, tile -> {
			tileId = tile.getBoardTileId().equals(tileId) ? null : tile.getBoardTileId();
			grid.setSelected(tileId);
			renderTileDetail(team, board, stats);
		});
		body.add(grid);
		gap(10);

		tileDetailHolder = Labels.column();
		tileDetailHolder.setAlignmentX(Component.LEFT_ALIGNMENT);
		body.add(tileDetailHolder);
		renderTileDetail(team, board, stats);
	}

	private void renderTileDetail(Team team, Board board, BoardStats stats) {
		tileDetailHolder.removeAll();
		Tile tile = null;
		for (Tile t : board.getTiles()) {
			if (t.getBoardTileId().equals(tileId)) tile = t;
		}
		if (tile == null) {
			String hint = payload.isTilesHidden() ? "Tiles are hidden until the reveal" : "Click a tile to see its task and progress";
			tileDetailHolder.add(Labels.centered(Labels.wrapped(hint, FontManager.getRunescapeSmallFont(), UIConstants.TEXT_MUTED, TEXT_WIDTH + 10)));
		} else {
			tileDetailHolder.add(TileDetailView.build(team, tile, stats.isLocked(), claimSection(team, tile, stats.isLocked())));
		}
		tileDetailHolder.revalidate();
		tileDetailHolder.repaint();
	}

	/** A region's banner and accent; a team's own board is named "Board" in the team colour. */
	private LeaguesRegions.Region boardMeta(Team team, Board board) {
		return payload.isTeamBoards()
			? new LeaguesRegions.Region(board.getRegion(), "Board", teamColor(team), -1, -1)
			: LeaguesRegions.byId(board.getRegion());
	}

	// ==================== "Working on it" claims ====================

	/** The claims to paint on this team's board: only ever the viewer's own team. */
	private TileClaims ownClaims(Team team) {
		return claims != null && claims.isOwnTeam(team.getId()) ? claims : null;
	}

	/**
	 * Who is working on the tile, and the toggle for the viewer. Own team
	 * only; nothing on finished, locked or hidden tiles.
	 */
	private JComponent claimSection(Team team, Tile tile, boolean locked) {
		TileClaims own = ownClaims(team);
		if (own == null || locked || payload.isTilesHidden() || BoardStats.tilePercent(team, tile) >= 100) return null;

		JPanel section = Labels.column();
		section.setAlignmentX(Component.LEFT_ALIGNMENT);
		section.add(Box.createVerticalStrut(10));
		section.add(divider());
		section.add(Box.createVerticalStrut(8));
		List<TileClaimsResponse.Claim> on = own.claimsFor(tile.getBoardTileId());
		JPanel header = Labels.row();
		header.add(Labels.small("Working on it", UIConstants.TEXT_SECONDARY), BorderLayout.WEST);
		if (!on.isEmpty()) header.add(Labels.small(String.valueOf(on.size()), UIConstants.TEXT_MUTED), BorderLayout.EAST);
		section.add(header);
		section.add(Box.createVerticalStrut(5));
		if (on.isEmpty()) {
			section.add(Labels.small("Nobody yet", UIConstants.TEXT_MUTED));
		}
		// The viewer first, in the badge's gold; teammates in its white.
		for (TileClaimsResponse.Claim c : ClaimNames.ordered(on)) {
			Color color = c.isMine() ? UIConstants.ACCENT_GOLD : TileCell.CLAIM_TEAMMATE;
			JLabel name = new JLabel(c.isMine() ? "You" : c.getOsrsNickname(), new DotIcon(true, 7, color, color), JLabel.LEFT);
			name.setFont(FontManager.getRunescapeSmallFont());
			name.setForeground(c.isMine() ? UIConstants.ACCENT_GOLD : UIConstants.TEXT_PRIMARY);
			name.setIconTextGap(6);
			name.setAlignmentX(Component.LEFT_ALIGNMENT);
			section.add(name);
			section.add(Box.createVerticalStrut(2));
		}
		section.add(Box.createVerticalStrut(7));

		boolean mine = own.isMine(tile.getBoardTileId());
		AccentButton button = new AccentButton(mine ? "Stop working on this" : "I'm working on this",
			mine ? UIConstants.CARD_HOVER : UIConstants.ACCENT_GOLD);
		if (!mine) button.setForeground(UIConstants.BACKGROUND);
		button.setPreferredSize(new Dimension(100, 22));
		button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
		button.setAlignmentX(Component.LEFT_ALIGNMENT);
		button.setToolTipText(mine ? "Remove your marker from this tile" : "Let your team see you are going for this tile");
		button.setEnabled(!claiming);
		button.addActionListener(e -> toggleClaim(tile, !mine));
		section.add(button);
		return section;
	}

	/** A hairline across the card, between the tile's facts and the team's plans. */
	private static JComponent divider() {
		JPanel line = new JPanel();
		line.setBackground(UIConstants.BORDER_COLOR);
		line.setAlignmentX(Component.LEFT_ALIGNMENT);
		line.setPreferredSize(new Dimension(TEXT_WIDTH, 1));
		line.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
		return line;
	}

	private void toggleClaim(Tile tile, boolean claim) {
		long accountHash = client != null ? client.getAccountHash() : -1;
		if (claiming || accountHash == -1) return;
		claiming = true;
		render(false);
		RequestScope owner = scope;
		api.setTileClaim(event.getId(), accountHash, tile.getBoardTileId(), claim,
			response -> SwingUtilities.invokeLater(() -> {
				if (!owner.isActive()) return;
				claiming = false;
				if (response.getData() != null) claims = response.getData();
				render(false);
			}),
			error -> SwingUtilities.invokeLater(() -> {
				if (!owner.isActive()) return;
				claiming = false;
				render(false);
				JOptionPane.showMessageDialog(this, "Could not update: " + error.getMessage(), "Working on it", JOptionPane.WARNING_MESSAGE);
			}));
	}

	// ==================== Region picks ====================

	/**
	 * A locked, non-default board this viewer may unlock for the team right
	 * now. Board contents and double picks are the backend's rules.
	 */
	private boolean canUnlock(Team team, Board board, BoardStats stats) {
		return !payload.isTeamBoards() && me != null && me.canPickFor(team.getId())
			&& stats.isLocked()
			&& !payload.isDefaultRegion(board.getRegion())
			&& team.availableTokens() > 0;
	}

	private JComponent unlockButton(Team team, Board board) {
		AccentButton button = new AccentButton("Unlock board", UIConstants.ACCENT_GOLD);
		button.setForeground(UIConstants.BACKGROUND);
		button.setPreferredSize(new Dimension(100, 22));
		button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
		button.setAlignmentX(Component.LEFT_ALIGNMENT);
		button.setToolTipText("Spend one pick token to unlock this board");
		button.setEnabled(!picking);
		button.addActionListener(e -> confirmUnlock(team, board));
		return button;
	}

	private void confirmUnlock(Team team, Board board) {
		if (picking || me == null) return;
		LeaguesRegions.Region meta = LeaguesRegions.byId(board.getRegion());
		int tokens = team.availableTokens();
		String summary = "<html><body style='width:230px'>"
			+ "<b>Unlock " + Labels.escapeHtml(meta.getDisplayName()) + " for " + Labels.escapeHtml(team.getName()) + "?</b><br><br>"
			+ board.getRows() + "x" + board.getColumns() + " board, " + board.getTiles().size() + " tiles, "
			+ board.getTotalPoints() + " points.<br>"
			+ "This spends 1 of " + tokens + " pick token" + (tokens != 1 ? "s" : "") + " and cannot be undone."
			+ (me.isSuperadmin() && !me.isOwnTeam(team.getId()) ? "<br><br><i>You are unlocking as a superadmin.</i>" : "")
			+ "</body></html>";
		int choice = JOptionPane.showConfirmDialog(this, summary, "Unlock region", JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
		if (choice != JOptionPane.OK_OPTION) return;

		long accountHash = client != null ? client.getAccountHash() : -1;
		if (accountHash == -1) return;
		picking = true;
		render(false);
		// Pickers act for their own team; only a superadmin names another team.
		String targetTeam = me.isOwnTeam(team.getId()) ? null : team.getId();
		RequestScope owner = scope;
		api.pickLeaguesBingoRegion(event.getId(), accountHash, board.getRegion(), targetTeam,
			response -> SwingUtilities.invokeLater(() -> {
				if (!owner.isActive()) return;
				picking = false;
				if (response.getData() != null && response.getData().getMe() != null) me = response.getData().getMe();
				load();
				JOptionPane.showMessageDialog(this, meta.getDisplayName() + " unlocked for " + team.getName() + ".",
					"Region unlocked", JOptionPane.INFORMATION_MESSAGE);
			}),
			error -> SwingUtilities.invokeLater(() -> {
				if (!owner.isActive()) return;
				picking = false;
				render(false);
				JOptionPane.showMessageDialog(this, "Could not unlock: " + error.getMessage(), "Unlock failed", JOptionPane.WARNING_MESSAGE);
			}));
	}

	// ==================== Helpers ====================

	private String localPlayerName() {
		try {
			return client != null && client.getLocalPlayer() != null ? client.getLocalPlayer().getName() : null;
		} catch (RuntimeException e) {
			return null;
		}
	}

	static Color teamColor(Team team) {
		return TeamColor.onDarkPanel(TeamColor.parse(team.getColor()));
	}
}
