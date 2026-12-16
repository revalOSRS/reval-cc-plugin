package com.revalclan.cosmetics;

public enum TrailMovement {
	WALK_AND_RUN("Walk and run"), RUN_ONLY("Running only"), WALK_ONLY("Walking only");
	private final String label;
	TrailMovement(String label) { this.label = label; }
	@Override
	public String toString() { return label; }
}
