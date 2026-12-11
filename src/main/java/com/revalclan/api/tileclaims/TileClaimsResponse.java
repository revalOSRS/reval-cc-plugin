package com.revalclan.api.tileclaims;

import com.revalclan.api.common.ApiResponse;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Response for GET/POST /plugin/events/{id}/tile-claims: who on the caller's
 * own team marked which tiles as "working on it". The backend only ever
 * returns the caller's own team; other teams' claims are never sent.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class TileClaimsResponse extends ApiResponse {
	private TileClaims data;

	@Data
	public static class TileClaims {
		private boolean participating;
		private String teamId;
		private List<Claim> claims;

		public List<Claim> getClaims() {
			return claims != null ? claims : Collections.emptyList();
		}

		/** Claims on one tile, in the order the backend sent them. */
		public List<Claim> claimsFor(String boardTileId) {
			List<Claim> out = new ArrayList<>();
			for (Claim c : getClaims()) {
				if (boardTileId != null && boardTileId.equals(c.getBoardTileId())) out.add(c);
			}
			return out;
		}

		public boolean isMine(String boardTileId) {
			for (Claim c : claimsFor(boardTileId)) {
				if (c.isMine()) return true;
			}
			return false;
		}

		/** Is this the viewer's own team (the only team whose claims we hold)? */
		public boolean isOwnTeam(String id) {
			return participating && teamId != null && teamId.equals(id);
		}
	}

	@Data
	public static class Claim {
		private String boardTileId;
		private String osrsNickname;
		private boolean mine;
		private String claimedAt;
	}
}
