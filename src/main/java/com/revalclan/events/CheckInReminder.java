package com.revalclan.events;

import com.revalclan.api.RevalApiService;
import com.revalclan.api.events.CheckInDueResponse;
import com.revalclan.api.events.EventsResponse;
import com.revalclan.util.DateTimeUtil;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatColorType;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Once per login: a game chat line for each event whose check-in is open and
 * still waits for this account.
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
		api.fetchCheckInDue(account, res -> post(generation, res.getData() == null ? new ArrayList<>() : res.getData(), due), error -> { });
	}

	public void reset() {
		login.incrementAndGet();
	}

	private void post(int generation, List<CheckInDueResponse.Due> waiting, Consumer<Boolean> due) {
		// Queued messages wait for the next tick, so a reply landing mid-load or mid-hop is kept.
		clientThread.invokeLater(() -> {
			if (generation != login.get()) return;
			for (CheckInDueResponse.Due d : waiting) {
				chatMessageManager.queue(QueuedMessage.builder()
					.type(ChatMessageType.GAMEMESSAGE)
					.runeLiteFormattedMessage(message(d.getName(), d.getCheckIn()))
					.build());
			}
			due.accept(!waiting.isEmpty());
		});
	}

	/** Gold "[Reval]" like the plugin's other chat notices, then one short line. */
	static String message(String eventName, EventsResponse.CheckIn checkIn) {
		ChatMessageBuilder body = new ChatMessageBuilder().append(ChatColorType.NORMAL);
		if (checkIn.isLastCall()) {
			body.append("Last day to check in for " + eventName + ": ")
				.append(ChatColorType.HIGHLIGHT).append("closes in " + checkIn.getTimeLeft());
		} else {
			body.append("Check in for " + eventName + " in the Reval panel by "
				+ DateTimeUtil.formatDayTime(checkIn.getClosesAt()));
		}
		return "<col=FFD700>[Reval]</col> " + body.build();
	}
}
