package com.revalclan.ui.leaguesbingo;

import com.revalclan.api.tileclaims.TileClaimsResponse.Claim;

import java.util.ArrayList;
import java.util.List;

/** "You, Zezima, Lynx Titan": the viewer first, as "You". */
final class ClaimNames {
	private ClaimNames() {
	}

	/** The viewer's claim first, then teammates in claim order; nameless rows dropped. */
	static List<Claim> ordered(List<Claim> claims) {
		List<Claim> out = new ArrayList<>();
		for (Claim c : claims) if (c.isMine()) out.add(c);
		for (Claim c : claims) if (!c.isMine() && c.getOsrsNickname() != null) out.add(c);
		return out;
	}

	static String join(List<Claim> claims) {
		List<String> names = new ArrayList<>();
		for (Claim c : claims) {
			if (c.isMine()) names.add(0, "You");
			else if (c.getOsrsNickname() != null) names.add(c.getOsrsNickname());
		}
		return String.join(", ", names);
	}
}
