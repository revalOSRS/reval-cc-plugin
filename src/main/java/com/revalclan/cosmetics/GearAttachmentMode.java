package com.revalclan.cosmetics;

public enum GearAttachmentMode {
	MODEL("Follow equipment mesh"), MANUAL("Manual offsets");
	private final String label;
	GearAttachmentMode(String label) { this.label = label; }
	@Override public String toString() { return label; }
}
