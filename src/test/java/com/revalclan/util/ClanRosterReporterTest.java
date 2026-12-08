package com.revalclan.util;

import com.revalclan.api.RevalApiService;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.clan.ClanMember;
import net.runelite.api.clan.ClanRank;
import net.runelite.api.clan.ClanSettings;
import net.runelite.api.clan.ClanTitle;
import net.runelite.client.callback.ClientThread;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public class ClanRosterReporterTest {
	private final Client client = mock(Client.class);
	private final ClientThread clientThread = mock(ClientThread.class);
	private final RevalApiService api = mock(RevalApiService.class);
	private final ClanSettings settings = mock(ClanSettings.class);
	private ClanRosterReporter reporter;

	private static ClanMember member(String name, ClanRank rank, LocalDate joined) {
		ClanMember m = mock(ClanMember.class);
		when(m.getName()).thenReturn(name);
		when(m.getRank()).thenReturn(rank);
		when(m.getJoinDate()).thenReturn(joined);
		return m;
	}

	@Before public void setUp() {
		reporter = new ClanRosterReporter(client, clientThread, api);
		doAnswer(inv -> { ((Runnable) inv.getArgument(0)).run(); return null; }).when(clientThread).invokeLater(any(Runnable.class));
		Player local = mock(Player.class);
		when(local.getName()).thenReturn("The Owner");
		when(client.getLocalPlayer()).thenReturn(local);
		when(client.getAccountHash()).thenReturn(42L);
		when(client.getClanSettings()).thenReturn(settings);
		when(settings.getName()).thenReturn("Reval");
		when(settings.titleForRank(any())).thenAnswer(inv -> {
			int rank = ((ClanRank) inv.getArgument(0)).getRank();
			return new ClanTitle(rank, rank == 126 ? "Owner" : "Red Topaz");
		});
	}

	private void roster(ClanMember... members) {
		when(settings.getMembers()).thenReturn(Arrays.asList(members));
		for (ClanMember m : members) when(settings.findMember(m.getName())).thenReturn(m);
	}

	@SuppressWarnings("unchecked")
	@Test public void ownerSendsEveryMemberWithRankTitleAndJoinDateOncePerInterval() {
		roster(member("The Owner", ClanRank.OWNER, LocalDate.of(2025, 10, 12)), member("Iron Lad", new ClanRank(30), null));
		reporter.onGameTick();

		ArgumentCaptor<List<Map<String, Object>>> sent = ArgumentCaptor.forClass(List.class);
		ArgumentCaptor<Consumer> success = ArgumentCaptor.forClass(Consumer.class);
		verify(api).uploadClanRoster(eq(42L), eq("Reval"), sent.capture(), success.capture(), any());
		List<Map<String, Object>> members = sent.getValue();
		assertEquals(2, members.size());
		assertEquals("The Owner", members.get(0).get("name"));
		assertEquals(126, members.get(0).get("rank"));
		assertEquals("Owner", members.get(0).get("title"));
		assertEquals("2025-10-12", members.get(0).get("joinedOn"));
		assertEquals("Red Topaz", members.get(1).get("title"));
		assertFalse(members.get(1).containsKey("joinedOn"));

		reporter.onGameTick(); // still in flight
		success.getValue().accept(null);
		for (int i = 0; i < ClanRosterReporter.RESEND_TICKS; i++) reporter.onGameTick();
		verify(api, times(1)).uploadClanRoster(anyLong(), any(), any(), any(), any());
		reporter.onGameTick();
		verify(api, times(2)).uploadClanRoster(anyLong(), any(), any(), any(), any());
	}

	@Test public void regularMemberNeverSendsThisLogin() {
		roster(member("The Owner", new ClanRank(100), null));
		for (int i = 0; i < 5; i++) reporter.onGameTick();
		verify(api, never()).uploadClanRoster(anyLong(), any(), any(), any(), any());
	}

	@Test public void waitsForTheSettingsAndIgnoresOtherClans() {
		when(client.getClanSettings()).thenReturn(null);
		reporter.onGameTick();
		when(client.getClanSettings()).thenReturn(settings);
		when(settings.getName()).thenReturn("Other");
		roster(member("The Owner", ClanRank.OWNER, null));
		reporter.onGameTick();
		verify(api, never()).uploadClanRoster(anyLong(), any(), any(), any(), any());
		when(settings.getName()).thenReturn("Reval");
		reporter.onGameTick();
		verify(api).uploadClanRoster(anyLong(), any(), any(), any(), any());
	}

	@SuppressWarnings("unchecked")
	@Test public void aResponseFromBeforeTheLastLoginIsIgnored() {
		roster(member("The Owner", ClanRank.DEPUTY_OWNER, null));
		reporter.onGameTick();
		ArgumentCaptor<Consumer> failure = ArgumentCaptor.forClass(Consumer.class);
		verify(api).uploadClanRoster(anyLong(), any(), any(), any(), failure.capture());
		reporter.reset();
		reporter.onGameTick(); // new login sends straight away
		failure.getValue().accept(new Exception("late"));
		reporter.onGameTick(); // the old failure did not reschedule the new login's upload
		verify(api, times(2)).uploadClanRoster(anyLong(), any(), any(), any(), any());
	}

	@Test public void emptyListRetriesSoon() {
		when(settings.getMembers()).thenReturn(Collections.emptyList());
		ClanMember owner = member("The Owner", ClanRank.OWNER, null);
		when(settings.findMember("The Owner")).thenReturn(owner);
		reporter.onGameTick();
		verify(api, never()).uploadClanRoster(anyLong(), any(), any(), any(), any());
	}
}
