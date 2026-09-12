package com.revalclan.npc;

import lombok.extern.slf4j.Slf4j;
import net.runelite.api.AnimationController;
import net.runelite.api.Client;
import net.runelite.api.Model;
import net.runelite.api.ModelData;
import net.runelite.api.NPCComposition;
import net.runelite.api.Perspective;
import net.runelite.api.RuneLiteObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.awt.Shape;

/**
 * A client-side stand-in for an NPC: a {@link RuneLiteObject} wearing a real
 * NPC's cache model, parked on a world tile.
 *
 * <p>Nothing here exists on the server. No other player sees it, it has no
 * hitbox, it blocks nothing and it cannot be attacked or interacted with -
 * {@link RevalNpcManager} fakes the hover and the menu on top of it.
 *
 * <p>Every method touches client state and must run on the client thread.
 */
@Slf4j
@Singleton
public class RevalNpc {
	/** Jau units in a full turn; orientation is 0 = south, 512 = west, 1024 = north. */
	private static final int JAU_PER_TURN = 2048;

	/** Scale units per 1x in {@link NPCComposition#getWidthScale()}. */
	private static final int SCALE_UNIT = 128;

	private final Client client;

	private RuneLiteObject object;

	/** Cached lit model, and the base NPC it was built from (-1 = nothing cached). */
	private Model model;
	private int modelNpcId = -1;
	private int modelHeight;

	private WorldPoint location;
	private int animationId;

	/** Where it is looking now, and where it wants to look, in jau. */
	private int orientation;
	private int targetOrientation;

	@Inject
	public RevalNpc(Client client) {
		this.client = client;
	}

	/**
	 * Puts the NPC on {@code where}, building or rebuilding its model if the
	 * base NPC or animation changed. Safe to call repeatedly with the same
	 * arguments - it only rebuilds what changed.
	 *
	 * @return false if the model could not be built (cache not ready, bad id)
	 */
	public boolean spawn(WorldPoint where, int npcId, int animationId) {
		if (where == null) {
			return false;
		}
		if (model == null || modelNpcId != npcId) {
			Model built = buildModel(npcId);
			if (built == null) {
				return false;
			}
			model = built;
			modelNpcId = npcId;
			modelHeight = topHeight(built);
			// A fresh model needs a fresh object: the old one holds the old mesh
			discard();
		}

		this.location = where;

		if (object == null) {
			object = client.createRuneLiteObject();
			object.setModel(model);
			object.setDrawFrontTilesFirst(true);
			object.setOrientation(orientation);
			// Sentinel: a new object has no animation yet, whatever was asked for last
			this.animationId = Integer.MIN_VALUE;
		}

		setAnimationId(animationId);
		refresh();
		return true;
	}

	/**
	 * Re-anchors the NPC to the current scene, or hides it when its tile is not
	 * in it. Call after any scene change - {@link LocalPoint} coordinates are
	 * scene-relative, so a loaded region invalidates the old ones.
	 */
	public void refresh() {
		if (object == null || location == null) {
			return;
		}
		WorldView wv = client.getTopLevelWorldView();
		// Instances remap tiles through template chunks, so a world point does
		// not mean what it says there (POH, raids, Nightmare Zone, ...)
		if (wv == null || wv.isInstance() || !wv.contains(location)) {
			object.setActive(false);
			return;
		}
		LocalPoint lp = LocalPoint.fromWorld(wv, location);
		if (lp == null) {
			object.setActive(false);
			return;
		}
		object.setWorldView(wv.getId());
		object.setLocation(lp, location.getPlane());
		object.setActive(true);
	}

	/**
	 * Aims the NPC at {@code target}. It turns towards it over the next few
	 * frames rather than snapping - see {@link #turn(int)}.
	 */
	public void faceTowards(WorldPoint target) {
		if (location == null || target == null) {
			return;
		}
		int dx = target.getX() - location.getX();
		int dy = target.getY() - location.getY();
		if (dx == 0 && dy == 0) {
			return;
		}
		faceDirection(jauTowards(dx, dy));
	}

	/** Aims the NPC at a fixed direction in jau (0 = south, 1024 = north). */
	public void faceDirection(int jau) {
		targetOrientation = jau & (JAU_PER_TURN - 1);
	}

	/** The jau that would point from this NPC's tile at {@code target}. */
	public int jauFrom(WorldPoint target) {
		if (location == null || target == null) {
			return orientation;
		}
		return jauTowards(target.getX() - location.getX(), target.getY() - location.getY());
	}

	/**
	 * Rotates up to {@code step} jau towards the aim, the short way round.
	 * Call every frame: a snap to the new angle reads as a glitch, a turn
	 * reads as an NPC noticing you.
	 */
	public void turn(int step) {
		if (object == null || orientation == targetOrientation) {
			return;
		}
		// Signed shortest delta in [-1024, 1024)
		int delta = ((targetOrientation - orientation + JAU_PER_TURN + JAU_PER_TURN / 2)
			% JAU_PER_TURN) - JAU_PER_TURN / 2;
		if (Math.abs(delta) <= step) {
			orientation = targetOrientation;
		} else {
			orientation = (orientation + Integer.signum(delta) * step) & (JAU_PER_TURN - 1);
		}
		object.setOrientation(orientation);
	}

	/** atan2(-dx, -dy) lands 0 on south, 512 on west, 1024 on north, 1536 on east. */
	private static int jauTowards(int dx, int dy) {
		int jau = (int) Math.round(Math.atan2(-dx, -dy) * (JAU_PER_TURN / 2.0) / Math.PI);
		return jau & (JAU_PER_TURN - 1);
	}

	public void setAnimationId(int animationId) {
		if (this.animationId == animationId) {
			return;
		}
		this.animationId = animationId;
		applyAnimation();
	}

	/** Hides and unregisters the object; the built model stays cached. */
	public void despawn() {
		location = null;
		discard();
	}

	public boolean isActive() {
		return object != null && object.isActive();
	}

	public WorldPoint getLocation() {
		return location;
	}

	/** The spawn tile in scene coordinates, or null when not in the scene. */
	public LocalPoint getLocalPoint() {
		if (!isActive()) {
			return null;
		}
		WorldView wv = client.getTopLevelWorldView();
		return wv == null ? null : LocalPoint.fromWorld(wv, location);
	}

	/** Height of the model above its tile, in local units (for overhead text). */
	public int getModelHeight() {
		return modelHeight;
	}

	/**
	 * The shape the mouse has to be inside for the NPC to count as hovered.
	 * Real NPCs get this from the engine; we ask for the same clickbox the
	 * engine would build for this model on this tile.
	 */
	public Shape getClickbox() {
		LocalPoint lp = getLocalPoint();
		if (lp == null || model == null) {
			return null;
		}
		WorldView wv = client.getTopLevelWorldView();
		int z = Perspective.getTileHeight(client, lp, location.getPlane());
		return Perspective.getClickbox(client, wv, model, object.getOrientation(), lp.getX(), lp.getY(), z);
	}

	private void applyAnimation() {
		if (object == null) {
			return;
		}
		// 0 (or less) keeps the model in its default pose - useful when an
		// animation belongs to a different framemap and mangles the mesh
		if (animationId <= 0) {
			object.setAnimationController(null);
			return;
		}
		AnimationController animation = new AnimationController(client, animationId);
		// An idle has to restart itself; the controller stops on the last frame
		animation.setOnFinished(AnimationController::loop);
		object.setAnimationController(animation);
	}

	private void discard() {
		if (object == null) {
			return;
		}
		object.setActive(false);
		if (client.isRuneLiteObjectRegistered(object)) {
			client.removeRuneLiteObject(object);
		}
		object = null;
	}

	/**
	 * Rebuilds an NPC's appearance from the cache: merge its model parts, apply
	 * its recolours and scale, then light it. Recolours matter - skip them and
	 * most NPCs come out in their base (usually wrong) palette.
	 */
	private Model buildModel(int npcId) {
		NPCComposition comp = client.getNpcDefinition(npcId);
		if (comp == null) {
			log.warn("No NPC composition for id {}", npcId);
			return null;
		}
		int[] modelIds = comp.getModels();
		if (modelIds == null || modelIds.length == 0) {
			log.warn("NPC {} has no models", npcId);
			return null;
		}

		ModelData[] parts = new ModelData[modelIds.length];
		for (int i = 0; i < modelIds.length; i++) {
			ModelData part = client.loadModelData(modelIds[i]);
			if (part == null) {
				log.warn("Model {} of NPC {} is not in the cache yet", modelIds[i], npcId);
				return null;
			}
			// Recolouring edits the colour array in place, so never edit the cached one
			parts[i] = part.cloneColors();
		}

		ModelData merged = parts.length == 1 ? parts[0] : client.mergeModels(parts);
		if (merged == null) {
			return null;
		}

		short[] from = comp.getColorToReplace();
		short[] to = comp.getColorToReplaceWith();
		if (from != null && to != null) {
			for (int i = 0; i < Math.min(from.length, to.length); i++) {
				merged.recolor(from[i], to[i]);
			}
		}

		int widthScale = comp.getWidthScale();
		int heightScale = comp.getHeightScale();
		if (widthScale != SCALE_UNIT || heightScale != SCALE_UNIT) {
			merged.scale(widthScale, heightScale, widthScale);
		}

		Model lit = merged.light();
		if (lit == null) {
			return null;
		}
		// getClickbox reads the bounds cylinder
		lit.calculateBoundsCylinder();
		return lit;
	}

	/** How far the mesh reaches above its origin (model Y grows downwards). */
	private static int topHeight(Model m) {
		float[] ys = m.getVerticesY();
		if (ys == null) {
			return 200;
		}
		float min = 0f;
		for (int i = 0; i < m.getVerticesCount() && i < ys.length; i++) {
			min = Math.min(min, ys[i]);
		}
		return (int) -min;
	}
}
