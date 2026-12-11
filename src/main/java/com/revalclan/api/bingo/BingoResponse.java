package com.revalclan.api.bingo;

import com.revalclan.api.common.PublicApiResponse;
import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.Requirements;
import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.RequirementProgress;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Response for the public GET /bingo/events/{id}: every team with its own
 * board. Trimmed to what the side panel reads; Gson ignores the rest.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class BingoResponse extends PublicApiResponse {
	private Payload data;

	@Data
	public static class Payload {
		private EventInfo event;
		private List<Team> teams;
		private Visibility visibility;

		public List<Team> getTeams() {
			return teams != null ? teams : Collections.emptyList();
		}
	}

	@Data
	public static class EventInfo {
		private String id;
		private String name;
		private String status;
		private String endDate;
	}

	@Data
	public static class Visibility {
		private boolean tilesVisible;
		private String tilesRevealAt;
	}

	@Data
	public static class Team {
		private String id;
		private String name;
		private String color;
		private int score;
		private int completedTiles;
		private List<Member> members;
		/** Null until the draft is done. */
		private Board board;

		public List<Member> getMembers() {
			return members != null ? members : Collections.emptyList();
		}
	}

	@Data
	public static class Member {
		private String osrsName;
		private String role;
	}

	@Data
	public static class Board {
		private String id;
		private int rows;
		private int columns;
		/** Null while the reveal gate is closed. */
		private List<Tile> tiles;
		private boolean tilesHidden;
		private String tilesRevealAt;

		public List<Tile> getTiles() {
			return tiles != null ? tiles : Collections.emptyList();
		}
	}

	@Data
	public static class Tile {
		/** The board tile id: what progress and claims are keyed by. */
		private String id;
		private String position;
		private boolean isCompleted;
		private String completedAt;
		private String task;
		private String category;
		private String difficulty;
		private String icon;
		private Integer iconItemId;
		private int points;
		private Progress progress;
		private Requirements requirements;
	}

	@Data
	public static class Progress {
		private Double progressValue;
		private Double targetValue;
		private List<Integer> completedRequirementIndices;
		private Integer totalRequirements;
		private Map<String, RequirementProgress> requirementProgress;
	}
}
