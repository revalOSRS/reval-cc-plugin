package com.revalclan.cosmetics;

public enum AuraStyle {
	OFF("Off"),
	EMBERS("Rising embers"),
	ORBIT("Orbiting wisps"),
	HALO("Halo"),
	RUNE_RING("Rune circle"),
	TWIN_SPIRAL("Twin spiral"),
	RUNIC_SEAL("Ancient seal"),
	CRYSTAL_CROWN("Crystal crown"),
	LEAF_VORTEX("Leaf vortex"),
	TIDAL_RINGS("Tidal rings"),
	STORM_ARCS("Storm arcs"),
	ECLIPSE("Eclipse"),
	SPIRIT_GUARD("Spirit guardians"),
	DUST_DEVIL("Dust devil"),
	MIASMA_CLOUD("Miasma cloud");

	private final String label;
	AuraStyle(String label) { this.label = label; }
	@Override
	public String toString() { return label; }
}
