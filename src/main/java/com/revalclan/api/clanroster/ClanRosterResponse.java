package com.revalclan.api.clanroster;

import com.revalclan.api.common.ApiResponse;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * Response wrapper for POST /plugin/clan-roster. {@code outcome} is applied, unchanged,
 * held or dry_run; the plugin only needs to know the upload arrived.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ClanRosterResponse extends ApiResponse {
	private String outcome;
	private Integer memberCount;
}
