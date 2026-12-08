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
		doAnswer(inv -> { ((Runnable) inv.getArgument(0)).run(); return null; }).when(clientThread).invoke(any(Runnable.class));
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
	@Test public void ownerSendsEveryMemberWithRankTitleAndJoinDateOncePerLogin() {
		roster(member("The Owner", ClanRank.OWNER, LocalDate.of(2025, 10, 12)), member("Iron\u00A0Lad", new ClanRank(30), null));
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

		success.getValue().accept(null);
		tick(10_000);
		verifyUploads(1);
		reporter.reset(); // next login
		reporter.onGameTick();
		verifyUploads(2);
	}

	private void tick(int n) { for (int i = 0; i < n; i++) reporter.onGameTick(); }
	private void verifyUploads(int n) { verify(api, times(n)).uploadClanRoster(anyLong(), any(), any(), any(), any()); }

	@Test public void aRegularMemberDoesNotSendAndAPromotionCountsFromTheNextLogin() {
		ClanMember me = member("The Owner", new ClanRank(100), null);
		roster(me);
		tick(5);
		when(me.getRank()).thenReturn(ClanRank.DEPUTY_OWNER);
		tick(5);
		verifyUploads(0);
		reporter.reset();
		reporter.onGameTick();
		verifyUploads(1);
	}

	@Test public void onlyDeputyOwnerAndOwnerQualify() {
		assertTrue(ClanRosterReporter.isUploaderRank(ClanRank.DEPUTY_OWNER));
		assertTrue(ClanRosterReporter.isUploaderRank(ClanRank.OWNER));
		assertFalse(ClanRosterReporter.isUploaderRank(ClanRank.JMOD));
		assertFalse(ClanRosterReporter.isUploaderRank(ClanRank.ADMINISTRATOR));
	}

	@Test public void waitsForTheSettingsTheAccountHashAndTheRightClan() {
		roster(member("The Owner", ClanRank.OWNER, null));
		when(client.getClanSettings()).thenReturn(null);
		reporter.onGameTick();
		when(client.getClanSettings()).thenReturn(settings);
		when(client.getAccountHash()).thenReturn(-1L);
		tick(ClanRosterReporter.LOADING_RETRY_TICKS + 1);
		when(client.getAccountHash()).thenReturn(42L);
		when(settings.getName()).thenReturn("Other");
		tick(ClanRosterReporter.LOADING_RETRY_TICKS + 1);
		verifyUploads(0);
		when(settings.getName()).thenReturn("Reval");
		tick(ClanRosterReporter.LOADING_RETRY_TICKS + 1);
		verifyUploads(1);
	}

	@SuppressWarnings("unchecked")
	@Test public void placeholderEntriesAreLeftOut() {
		roster(member("The Owner", ClanRank.OWNER, null), member("[#12345]", new ClanRank(10), null));
		reporter.onGameTick();
		ArgumentCaptor<List<Map<String, Object>>> sent = ArgumentCaptor.forClass(List.class);
		verify(api).uploadClanRoster(anyLong(), any(), sent.capture(), any(), any());
		assertEquals(1, sent.getValue().size());
		assertEquals("The Owner", sent.getValue().get(0).get("name"));
	}

	@Test public void anIncompleteListIsNeverSentAndIsRetriedSoon() {
		ClanMember owner = member("The Owner", ClanRank.OWNER, null);
		ClanMember broken = member("Iron Lad", null, null);
		roster(owner, broken);
		tick(ClanRosterReporter.LOADING_RETRY_TICKS + 1);
		verifyUploads(0);
		when(broken.getRank()).thenReturn(new ClanRank(10));
		tick(ClanRosterReporter.LOADING_RETRY_TICKS + 1);
		verifyUploads(1);
	}

	@SuppressWarnings("unchecked")
	@Test public void aFailureIsRetriedAMinuteLaterAFewTimesAtMost() {
		roster(member("The Owner", ClanRank.OWNER, null));
		for (int attempt = 1; attempt <= ClanRosterReporter.MAX_ATTEMPTS; attempt++) {
			tick(ClanRosterReporter.RETRY_TICKS + 1);
			verifyUploads(attempt);
			ArgumentCaptor<Consumer> failure = ArgumentCaptor.forClass(Consumer.class);
			verify(api, times(attempt)).uploadClanRoster(anyLong(), any(), any(), any(), failure.capture());
			failure.getValue().accept(new Exception("timeout"));
		}
		tick(10_000);
		verifyUploads(ClanRosterReporter.MAX_ATTEMPTS);
	}

	@SuppressWarnings("unchecked")
	@Test public void aResponseFromBeforeTheLastLoginLeavesTheNewLoginAlone() {
		roster(member("The Owner", ClanRank.DEPUTY_OWNER, null));
		reporter.onGameTick();
		ArgumentCaptor<Consumer> oldFailure = ArgumentCaptor.forClass(Consumer.class);
		verify(api).uploadClanRoster(anyLong(), any(), any(), any(), oldFailure.capture());
		reporter.reset();
		reporter.onGameTick(); // the new login sends straight away
		verifyUploads(2);
		oldFailure.getValue().accept(new Exception("late")); // must not reschedule the new login's upload
		tick(ClanRosterReporter.RETRY_TICKS + 1);
		verifyUploads(2);
		ArgumentCaptor<Consumer> newFailure = ArgumentCaptor.forClass(Consumer.class);
		verify(api, times(2)).uploadClanRoster(anyLong(), any(), any(), any(), newFailure.capture());
		newFailure.getValue().accept(new Exception("timeout")); // the new login's own failure does retry
		tick(ClanRosterReporter.RETRY_TICKS + 1);
		verifyUploads(3);
	}
}
