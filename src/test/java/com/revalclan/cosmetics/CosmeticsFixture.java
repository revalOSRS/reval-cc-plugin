package com.revalclan.cosmetics;

import com.revalclan.RevalClanConfig;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.IndexedObjectSet;
import net.runelite.api.Player;
import net.runelite.api.PlayerComposition;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.kit.KitType;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;

import java.util.ArrayList;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.Mockito.*;

class CosmeticsFixture {
	final Client client = mock(Client.class);
	final ClientThread clientThread = mock(ClientThread.class);
	final ConfigManager configManager = mock(ConfigManager.class);
	final RevalClanConfig config = mock(RevalClanConfig.class, delegatesTo(new RevalClanConfig() {}));
	final WorldView world = mock(WorldView.class);
	final List<Player> players = new ArrayList<>();
	final Player local;
	final CosmeticsManager manager;

	@SuppressWarnings("unchecked")
	CosmeticsFixture() {
		when(world.getId()).thenReturn(WorldView.TOPLEVEL);
		when(world.getSizeX()).thenReturn(104);
		when(world.getSizeY()).thenReturn(104);
		when(world.getTileHeights()).thenReturn(new int[4][105][105]);
		when(world.getTileSettings()).thenReturn(new byte[4][104][104]);
		when(client.getWorldView(WorldView.TOPLEVEL)).thenReturn(world);
		when(client.getTopLevelWorldView()).thenReturn(world);
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(config.fxEnabled()).thenReturn(true);
		IndexedObjectSet<Player> scenePlayers = mock(IndexedObjectSet.class);
		when(scenePlayers.iterator()).thenAnswer(call -> players.iterator());
		doReturn(scenePlayers).when(world).players();
		local = player("Tester", 6528);
		when(client.getLocalPlayer()).thenReturn(local);
		doAnswer(call -> {
			call.<Runnable>getArgument(0).run();
			return null;
		}).when(clientThread).invoke(any(Runnable.class));
		manager = new CosmeticsManager(client, clientThread, configManager, config);
	}

	Player player(String name, int x) {
		Player player = mock(Player.class);
		PlayerComposition composition = mock(PlayerComposition.class);
		when(composition.getTransformedNpcId()).thenReturn(-1);
		when(composition.getEquipmentId(any())).thenReturn(-1);
		when(composition.getEquipmentId(KitType.WEAPON)).thenReturn(4587);
		when(player.getPlayerComposition()).thenReturn(composition);
		when(player.getName()).thenReturn(name);
		actor(player, x);
		players.add(player);
		return player;
	}

	void actor(Actor actor, int x) {
		when(actor.getWorldView()).thenReturn(world);
		when(actor.getLocalLocation()).thenReturn(new LocalPoint(x, 6528, WorldView.TOPLEVEL));
		when(actor.getWorldLocation()).thenReturn(new WorldPoint(3200 + x / 128, 3200, 0));
		when(actor.getLogicalHeight()).thenReturn(180);
		when(actor.getRunAnimation()).thenReturn(7);
		when(actor.getFootprintSize()).thenReturn(128);
		ActorEffectTest.attachAnimations(actor);
	}

	int targetCount() {
		int count = 0;
		for (CosmeticsManager.Target ignored : manager.targets()) { count++; }
		return count;
	}
}
