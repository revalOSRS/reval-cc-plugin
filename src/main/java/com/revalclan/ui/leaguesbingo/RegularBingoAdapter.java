package com.revalclan.ui.leaguesbingo;

import com.revalclan.api.bingo.BingoResponse;
import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.Board;
import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.Completion;
import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.EventInfo;
import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.Member;
import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.Payload;
import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.Team;
import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.Tile;
import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.TileProgress;
import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.UnlockedRegion;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A regular bingo payload in the Leagues Bingo shape, so the side panel
 * renders both with the same grid and tile cards. Each team gets one board
 * keyed by its own id, already "unlocked"; completions and progress move
 * from the tiles onto the team, where the leagues views read them.
 */
public final class RegularBingoAdapter {
	private RegularBingoAdapter() {
	}

	public static Payload toPayload(BingoResponse.Payload src) {
		Payload out = new Payload();
		out.setTeamBoards(true);

		EventInfo event = new EventInfo();
		if (src.getEvent() != null) {
			event.setStatus(src.getEvent().getStatus());
			event.setEndDate(src.getEvent().getEndDate());
		}
		out.setEvent(event);

		BingoResponse.Visibility visibility = src.getVisibility();
		boolean hidden = visibility != null && !visibility.isTilesVisible();
		String revealAt = visibility != null ? visibility.getTilesRevealAt() : null;

		List<Board> boards = new ArrayList<>();
		List<Team> teams = new ArrayList<>();
		for (BingoResponse.Team t : src.getTeams()) {
			Team team = new Team();
			team.setId(t.getId());
			team.setName(t.getName());
			team.setColor(t.getColor());
			team.setScore(t.getScore());
			team.setUniqueCompletedTiles(t.getCompletedTiles());
			team.setMembers(members(t.getMembers()));

			BingoResponse.Board b = t.getBoard();
			if (b != null) {
				hidden |= b.isTilesHidden();
				if (revealAt == null) revealAt = b.getTilesRevealAt();
				boards.add(board(t.getId(), b, team));
				UnlockedRegion own = new UnlockedRegion();
				own.setRegion(t.getId());
				team.setUnlockedRegions(Collections.singletonList(own));
			}
			teams.add(team);
		}
		out.setTilesHidden(hidden);
		out.setTilesRevealAt(revealAt);
		out.setBoards(boards);
		out.setTeams(teams);
		return out;
	}

	private static List<Member> members(List<BingoResponse.Member> src) {
		List<Member> out = new ArrayList<>();
		for (BingoResponse.Member m : src) {
			Member member = new Member();
			member.setDisplayName(m.getOsrsName());
			out.add(member);
		}
		return out;
	}

	/** The team's board; fills the team's completions and progress on the way. */
	private static Board board(String teamId, BingoResponse.Board src, Team team) {
		Board board = new Board();
		board.setRegion(teamId);
		board.setRows(src.getRows());
		board.setColumns(src.getColumns());

		List<Tile> tiles = new ArrayList<>();
		Map<String, Completion> completions = new HashMap<>();
		Map<String, TileProgress> progress = new HashMap<>();
		int totalPoints = 0;
		for (BingoResponse.Tile t : src.getTiles()) {
			Tile tile = new Tile();
			tile.setBoardTileId(t.getId());
			tile.setPosition(t.getPosition());
			tile.setPoints(t.getPoints());
			tile.setTask(t.getTask());
			tile.setCategory(t.getCategory());
			tile.setDifficulty(t.getDifficulty());
			tile.setIcon(t.getIcon());
			tile.setIconItemId(t.getIconItemId());
			tile.setRequirements(t.getRequirements());
			tiles.add(tile);
			totalPoints += t.getPoints();

			if (t.isCompleted()) {
				Completion done = new Completion();
				done.setCompletedAt(t.getCompletedAt());
				completions.put(t.getId(), done);
			}
			BingoResponse.Progress p = t.getProgress();
			if (p != null) {
				TileProgress tp = new TileProgress();
				// A speedrun's value is a best time against a goal (lower is better), not a count.
				if (!isSpeedrun(t)) {
					tp.setValue(p.getProgressValue());
					tp.setTarget(p.getTargetValue());
				}
				tp.setCompletedRequirementIndices(p.getCompletedRequirementIndices());
				tp.setTotalRequirements(p.getTotalRequirements());
				tp.setRequirementProgress(p.getRequirementProgress());
				progress.put(t.getId(), tp);
			}
		}
		board.setTiles(tiles);
		board.setTotalPoints(totalPoints);
		team.setCompletions(completions);
		team.setProgress(progress);
		return board;
	}

	private static boolean isSpeedrun(BingoResponse.Tile t) {
		return t.getRequirements() != null && t.getRequirements().getRequirements().stream()
			.anyMatch(r -> r.has("type") && "SPEEDRUN".equals(r.get("type").getAsString()));
	}
}
