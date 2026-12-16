package com.revalclan.events;

import com.revalclan.api.RevalApiService;
import com.revalclan.api.events.EventsResponse;
import com.revalclan.api.events.MySignUpsResponse;
import com.revalclan.util.DateTimeUtil;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatColorType;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Once per login: a game chat line for each event whose check-in is open and
 * still waits for this account. The event list is only read when the
 * account has an unconfirmed sign-up.
 */
@Singleton
public class CheckInReminder {
	@Inject private RevalApiService api;
	@Inject private ChatMessageManager chatMessageManager;
	@Inject private ClientThread clientThread;
	@Inject private Client client;

	/** Bumped per login and on logout; a reply from an older login is dropped. */
	private final AtomicInteger login = new AtomicInteger();

	/** Client thread, the tick membership is proven. due learns whether anything waits. */
	public void onLogin(Consumer<Boolean> due) {
		int generation = login.incrementAndGet();
		long account = client.getAccountHash();
		if (account == -1) return;
		api.fetchMySignUps(account, mine -> {
			Set<String> unconfirmed = unconfirmed(mine);
			if (unconfirmed.isEmpty()) {
				post(generation, new ArrayList<>(), due);
				return;
			}
			api.peekEvents(events -> post(generation, waiting(events, unconfirmed), due), error -> { });
		}, error -> { });
	}

	public void reset() {
		login.incrementAndGet();
	}

	private static Set<String> unconfirmed(MySignUpsResponse mine) {
		Set<String> ids = new HashSet<>();
		if (mine == null || mine.getData() == null || mine.getData().getSignUps() == null) return ids;
		for (MySignUpsResponse.SignUp s : mine.getData().getSignUps()) {
			boolean signedUp = "pending".equalsIgnoreCase(s.getStatus()) || "registered".equalsIgnoreCase(s.getStatus());
			if (signedUp && s.getConfirmedAt() == null) ids.add(s.getEventId());
		}
		return ids;
	}

	private static List<EventsResponse.EventSummary> waiting(EventsResponse events, Set<String> unconfirmed) {
		List<EventsResponse.EventSummary> found = new ArrayList<>();
		if (events == null || events.getData() == null || events.getData().getEvents() == null) return found;
		for (EventsResponse.EventSummary e : events.getData().getEvents()) {
			if (unconfirmed.contains(e.getId()) && e.getCheckIn() != null && e.getCheckIn().isOpen()) found.add(e);
		}
		return found;
	}

	private void post(int generation, List<EventsResponse.EventSummary> waiting, Consumer<Boolean> due) {
		clientThread.invokeLater(() -> {
			if (generation != login.get() || client.getGameState() != GameState.LOGGED_IN) return;
			for (EventsResponse.EventSummary e : waiting) {
				chatMessageManager.queue(QueuedMessage.builder()
					.type(ChatMessageType.GAMEMESSAGE)
					.runeLiteFormattedMessage(message(e))
					.build());
			}
			due.accept(!waiting.isEmpty());
		});
	}

	/** Gold "[Reval]" like the plugin's other chat notices, then one short line. */
	static String message(EventsResponse.EventSummary e) {
		EventsResponse.CheckIn checkIn = e.getCheckIn();
		ChatMessageBuilder body = new ChatMessageBuilder().append(ChatColorType.NORMAL);
		if (checkIn.isLastCall()) {
			body.append("Last day to check in for " + e.getName() + ": ")
				.append(ChatColorType.HIGHLIGHT).append("closes in " + checkIn.getTimeLeft());
		} else {
			body.append("Check in for " + e.getName() + " in the Reval panel by "
				+ DateTimeUtil.formatDayTime(checkIn.getClosesAt()));
		}
		return "<col=FFD700>[Reval]</col> " + body.build();
	}
}
