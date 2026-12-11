package com.revalclan.ui.leaguesbingo;

import com.google.gson.Gson;
import com.revalclan.api.bingo.BingoResponse;
import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.Board;
import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.Payload;
import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.Team;
import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.Tile;
import com.revalclan.api.tileclaims.TileClaimsResponse;
import org.junit.Test;

import static org.junit.Assert.*;

public class RegularBingoAdapterTest {
	private static final String JSON = "{\"success\":true,\"data\":{"
		+ "\"event\":{\"id\":\"e\",\"name\":\"Bingo\",\"status\":\"active\",\"endDate\":\"2026-12-21T17:00:00Z\"},"
		+ "\"visibility\":{\"tilesVisible\":true},"
		+ "\"teams\":[{\"id\":\"t1\",\"name\":\"Red\",\"color\":\"#ff0000\",\"score\":5,\"completedTiles\":1,"
		+ "\"members\":[{\"osrsName\":\"Zezima\",\"role\":\"captain\"}],"
		+ "\"board\":{\"id\":\"b1\",\"rows\":7,\"columns\":7,\"tilesHidden\":false,\"tiles\":["
		+ "{\"id\":\"x1\",\"position\":\"A1\",\"isCompleted\":true,\"completedAt\":\"2026-12-18T10:00:00Z\",\"task\":\"Done\",\"points\":3,\"iconItemId\":4151},"
		+ "{\"id\":\"x2\",\"position\":\"B1\",\"isCompleted\":false,\"task\":\"Half\",\"points\":2,"
		+ "\"progress\":{\"progressValue\":5,\"targetValue\":10,\"completedRequirementIndices\":[],\"totalRequirements\":1}}]}},"
		+ "{\"id\":\"t2\",\"name\":\"Blue\",\"score\":0,\"completedTiles\":0,\"members\":[],\"board\":null}]}}";

	private static Payload adapt(String json) {
		return RegularBingoAdapter.toPayload(new Gson().fromJson(json, BingoResponse.class).getData());
	}

	@Test public void eachTeamGetsItsOwnUnlockedBoard() {
		Payload p = adapt(JSON);
		assertTrue(p.isTeamBoards());
		assertFalse(p.isTilesHidden());
		assertEquals(1, p.getBoards().size());
		Team red = p.teamById("t1");
		Board board = p.boardFor("t1");
		assertEquals(7, board.getColumns());
		assertEquals(5, board.getTotalPoints());
		assertTrue(red.hasUnlocked("t1"));
		assertTrue(red.hasMember("zezima"));
		assertFalse(BoardStats.of(red, board).isLocked());
		assertTrue(p.teamById("t2").getUnlockedRegions().isEmpty());
	}

	@Test public void completionsAndProgressMoveOntoTheTeam() {
		Payload p = adapt(JSON);
		Team red = p.teamById("t1");
		Tile done = p.boardFor("t1").tileAt("A1");
		Tile half = p.boardFor("t1").tileAt("B1");
		assertEquals("x1", done.getBoardTileId());
		assertEquals(Integer.valueOf(4151), done.getIconItemId());
		assertEquals(100, BoardStats.tilePercent(red, done));
		assertEquals(50, BoardStats.tilePercent(red, half));
		assertEquals("1/2 tiles  |  3/5 pts", BoardStats.of(red, p.boardFor("t1")).line(p.boardFor("t1")));
	}

	@Test public void hiddenTilesStayHidden() {
		assertTrue(adapt(JSON.replace("\"tilesVisible\":true", "\"tilesVisible\":false")).isTilesHidden());
	}

	@Test public void claimsAreReadPerTileAndOnlyForTheOwnTeam() {
		TileClaimsResponse r = new Gson().fromJson("{\"status\":\"success\",\"data\":{\"participating\":true,\"teamId\":\"t1\",\"claims\":["
			+ "{\"boardTileId\":\"x2\",\"osrsNickname\":\"Zezima\",\"mine\":false},"
			+ "{\"boardTileId\":\"x2\",\"osrsNickname\":\"Me\",\"mine\":true},"
			+ "{\"boardTileId\":\"x3\",\"osrsNickname\":\"Lynx\",\"mine\":false}]}}", TileClaimsResponse.class);
		TileClaimsResponse.TileClaims c = r.getData();
		assertTrue(c.isOwnTeam("t1"));
		assertFalse(c.isOwnTeam("t2"));
		assertEquals(2, c.claimsFor("x2").size());
		assertTrue(c.isMine("x2"));
		assertFalse(c.isMine("x3"));
		assertEquals("You, Zezima", ClaimNames.join(c.claimsFor("x2")));
		assertTrue(c.claimsFor("nope").isEmpty());
	}
}
