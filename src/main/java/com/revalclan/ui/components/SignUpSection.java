package com.revalclan.ui.components;

import com.revalclan.api.events.EventsResponse;
import com.revalclan.ui.constants.UIConstants;
import com.revalclan.util.Colors;
import com.revalclan.util.DateTimeUtil;
import com.revalclan.util.NumberFmt;
import net.runelite.client.ui.FontManager;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DocumentFilter;
import java.awt.*;
import java.util.function.Consumer;

/**
 * Footer of an upcoming event card: sign up, the player's own draft flag
 * (green / yellow / red + a short note for the captains), editing or
 * removing it, and withdrawing. Everything happens inside the card.
 */
public class SignUpSection extends JPanel {
	public static final int NOTE_MAX = 280;
	private static final String NOT_SURE = "Not sure? Leave it empty.";

	/** Server calls; each reports back with null on success or an error message. */
	public interface Actions {
		void register(EventsResponse.EventSummary event, String flag, String note, Consumer<String> done);

		void saveFlag(EventsResponse.EventSummary event, String flag, String note, Consumer<String> done);

		void withdraw(EventsResponse.EventSummary event, Consumer<String> done);

		/** Check-in: the player is still in. */
		void confirm(EventsResponse.EventSummary event, Consumer<String> done);

		/** Re-opens the buy-in pop-up (who to pay). */
		void showBuyIn(EventsResponse.EventSummary event);
	}

	/** The three flags, in picker order. */
	public enum Flag {
		GREEN("green", "Free", "Free all event", "Around for the whole event", UIConstants.ACCENT_GREEN),
		YELLOW("yellow", "Partly", "Partly busy", "Busy on some days", UIConstants.TIER_MEDIUM),
		RED("red", "Limited", "Limited time", "Only a little time to play", UIConstants.ERROR_COLOR);

		final String key;
		final String chip;
		final String label;
		final String meaning;
		final Color color;

		Flag(String key, String chip, String label, String meaning, Color color) {
			this.key = key;
			this.chip = chip;
			this.label = label;
			this.meaning = meaning;
			this.color = color;
		}

		static Flag of(String key) {
			for (Flag f : values()) if (f.key.equalsIgnoreCase(String.valueOf(key))) return f;
			return null;
		}
	}

	private enum Mode { IDLE, SIGN_UP_FORM, EDIT_FORM, CONFIRM_WITHDRAW, BLOCKED, BUSY }

	private final EventsResponse.EventSummary event;
	private final String status;
	private final boolean flagsEnabled;
	private final Actions actions;

	private Mode mode = Mode.IDLE;
	private Mode returnMode = Mode.IDLE;
	private String busyText;
	private String error;

	// Form draft, kept while the form is open
	private Flag draftFlag;
	private String draftNote = "";

	public SignUpSection(EventsResponse.EventSummary event, String registrationStatus, Actions actions) {
		this.event = event;
		this.status = registrationStatus;
		this.flagsEnabled = event.isBingo() || event.isLeaguesBingo();
		this.actions = actions;
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setOpaque(false);
		setAlignmentX(Component.LEFT_ALIGNMENT);
		setBorder(new EmptyBorder(12, 0, 0, 0));
		render();
	}

	private boolean isSignedUp() {
		return "pending".equalsIgnoreCase(status) || "registered".equalsIgnoreCase(status);
	}

	private void render() {
		removeAll();
		switch (mode) {
			case SIGN_UP_FORM:
			case EDIT_FORM:
				buildForm();
				break;
			case CONFIRM_WITHDRAW:
				buildWithdrawConfirm();
				break;
			case BLOCKED:
				buildBlocked();
				break;
			case BUSY:
				add(Labels.small(busyText, UIConstants.TEXT_SECONDARY));
				break;
			default:
				if (isSignedUp()) buildSignedUp();
				else if ("cancelled".equalsIgnoreCase(status)) buildNotice("Sign-up withdrawn", "Still want in? Ask an admin.");
				else if (status != null) buildNotice("Sign-up declined", "Think it's wrong? Ask an admin.");
				else if (!event.isSignUpOpen()) buildNotice("Sign-ups are closed", "Teams are being drafted.");
				else buildSignUpPrompt();
		}
		if (error != null) {
			add(gap(6));
			add(Labels.wrapped(error, FontManager.getRunescapeSmallFont(), UIConstants.ERROR_COLOR, 170));
		}
		revalidate();
		repaint();
		// The card fixes its maximum height to its preferred size; let it follow.
		Container card = SwingUtilities.getAncestorOfClass(EventCard.class, this);
		if (card != null) {
			card.setMaximumSize(new Dimension(Integer.MAX_VALUE, card.getPreferredSize().height));
			card.revalidate();
		}
	}

	// ---- Not signed up ----

	private void buildSignUpPrompt() {
		if (hasRequirements()) {
			add(requirementList());
			add(gap(10));
		}
		JButton signUp = fullWidthButton("Sign up", UIConstants.ACCENT_BLUE);
		signUp.addActionListener(e -> {
			if (unmetCount() > 0) {
				switchTo(Mode.BLOCKED);
			} else if (flagsEnabled) {
				draftFlag = null;
				draftNote = "";
				switchTo(Mode.SIGN_UP_FORM);
			} else {
				submitRegister();
			}
		});
		add(signUp);
	}

	// ---- Requirements ----

	private boolean hasRequirements() {
		return event.getRequirements() != null && !event.getRequirements().isEmpty();
	}

	private int unmetCount() {
		if (!hasRequirements()) return 0;
		return (int) event.getRequirements().stream().filter(r -> Boolean.FALSE.equals(r.getMet())).count();
	}

	/** "Requirements" with one row per requirement: dot (met / not met / unknown), label, the player's value. */
	private JComponent requirementList() {
		JPanel list = Labels.column();
		list.setAlignmentX(Component.LEFT_ALIGNMENT);
		JPanel title = Labels.row();
		title.setMaximumSize(new Dimension(Integer.MAX_VALUE, 16));
		title.add(Labels.bold("Requirements", UIConstants.TEXT_PRIMARY), BorderLayout.WEST);
		int unmet = unmetCount();
		if (unmet > 0) title.add(Labels.small(unmet + " not met", UIConstants.ERROR_COLOR), BorderLayout.EAST);
		else if (event.getRequirements().stream().allMatch(r -> Boolean.TRUE.equals(r.getMet())))
			title.add(Labels.small("All met", UIConstants.ACCENT_GREEN), BorderLayout.EAST);
		list.add(title);
		list.add(gap(4));
		for (EventsResponse.Requirement r : event.getRequirements()) {
			list.add(gap(2));
			list.add(requirementRow(r, false));
		}
		return list;
	}

	private JComponent requirementRow(EventsResponse.Requirement r, boolean showHaveLabel) {
		Color dot = r.getMet() == null ? UIConstants.TEXT_MUTED : r.getMet() ? UIConstants.ACCENT_GREEN : UIConstants.ERROR_COLOR;
		JPanel row = Labels.row();
		((BorderLayout) row.getLayout()).setHgap(6);
		JPanel dotCell = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 4)); // dot sits on the first line
		dotCell.setOpaque(false);
		dotCell.add(new ColorDot(dot, 6));
		row.add(dotCell, BorderLayout.WEST);
		// Long names ("Theatre of Blood: Hard Mode 50 KC") wrap instead of running under the value
		row.add(Labels.wrapped(r.getLabel(), FontManager.getRunescapeSmallFont(),
			Boolean.FALSE.equals(r.getMet()) ? UIConstants.TEXT_PRIMARY : UIConstants.TEXT_SECONDARY, 105), BorderLayout.CENTER);
		if (r.getHave() != null) {
			JLabel have = Labels.small((showHaveLabel ? "you: " : "") + r.getHave(), dot);
			have.setVerticalAlignment(SwingConstants.TOP);
			row.add(have, BorderLayout.EAST);
		}
		row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
		return row;
	}

	/** Shown instead of the form when the player tries to sign up without meeting the requirements. */
	private void buildBlocked() {
		RoundedPanel box = new RoundedPanel(new BorderLayout(), 8) {
			@Override
			protected void paintComponent(Graphics g) {
				super.paintComponent(g);
				Graphics2D g2 = (Graphics2D) g.create();
				g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				g2.setColor(Colors.withAlpha(UIConstants.ERROR_COLOR, 120));
				g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
				g2.dispose();
			}
		};
		box.setBackground(Colors.withAlpha(UIConstants.ERROR_COLOR, 26));
		box.setBorder(new EmptyBorder(8, 8, 8, 8));
		box.setAlignmentX(Component.LEFT_ALIGNMENT);
		JPanel inner = Labels.column();
		inner.add(Labels.bold("You can't sign up yet", UIConstants.ERROR_COLOR));
		inner.add(gap(4));
		int unmet = unmetCount();
		inner.add(Labels.wrapped("You don't meet " + unmet + " of the " + event.getRequirements().size() + " requirements:",
			FontManager.getRunescapeSmallFont(), UIConstants.TEXT_SECONDARY, 150));
		inner.add(gap(6));
		for (EventsResponse.Requirement r : event.getRequirements()) {
			if (!Boolean.FALSE.equals(r.getMet())) continue;
			inner.add(requirementRow(r, true));
			inner.add(gap(3));
		}
		inner.add(gap(4));
		inner.add(Labels.wrapped("Checked against the hiscores, which update when you log out. Think it's wrong? Ask an admin to add you.",
			FontManager.getRunescapeSmallFont(), UIConstants.TEXT_MUTED, 150));
		box.add(inner, BorderLayout.CENTER);
		box.setMaximumSize(new Dimension(Integer.MAX_VALUE, box.getPreferredSize().height));
		add(box);
		add(gap(8));
		JButton ok = new OutlineButton("OK", UIConstants.TEXT_SECONDARY);
		ok.setAlignmentX(Component.LEFT_ALIGNMENT);
		ok.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
		ok.addActionListener(e -> switchTo(Mode.IDLE));
		add(ok);
	}

	// ---- Can't sign up here (declined, or planning: the draft is running) ----

	private void buildNotice(String title, String text) {
		RoundedPanel box = new RoundedPanel(new BorderLayout(), 8);
		box.setBackground(UIConstants.ROW_BG);
		box.setBorder(new EmptyBorder(8, 8, 8, 8));
		box.setAlignmentX(Component.LEFT_ALIGNMENT);
		JPanel inner = Labels.column();
		inner.add(Labels.bold(title, UIConstants.TEXT_SECONDARY));
		inner.add(gap(3));
		inner.add(Labels.wrapped(text, FontManager.getRunescapeSmallFont(), UIConstants.TEXT_MUTED, 150));
		box.add(inner, BorderLayout.CENTER);
		box.setMaximumSize(new Dimension(Integer.MAX_VALUE, box.getPreferredSize().height));
		add(box);
	}

	// ---- Signed up ----

	private void buildSignedUp() {
		boolean hasBuyIn = event.getBuyInGp() != null && event.getBuyInGp() > 0;
		boolean paid = "registered".equalsIgnoreCase(status); // an admin approves a sign-up once the buy-in arrives
		// Check-in states need the account's own sign-up; the nickname fallback can't tell
		EventsResponse.CheckIn checkIn = event.isMineLoaded() ? event.getCheckIn() : null;
		boolean checkedIn = checkIn != null && event.getMyConfirmedAt() != null;
		JPanel statusRow = Labels.row();
		JPanel left = Labels.flow();
		((FlowLayout) left.getLayout()).setHgap(0);
		left.add(new ColorDot(UIConstants.ACCENT_GREEN, 7));
		left.add(Box.createHorizontalStrut(6));
		left.add(Labels.bold(checkedIn ? "Checked in" : "Signed up", UIConstants.ACCENT_GREEN));
		statusRow.add(left, BorderLayout.WEST);
		if (hasBuyIn && paid) {
			// Paid: a quiet chip on the status line; nothing left to do
			JPanel chipWrap = new JPanel(new GridBagLayout());
			chipWrap.setOpaque(false);
			chipWrap.add(pill("Buy-in paid", UIConstants.ACCENT_GREEN));
			statusRow.add(chipWrap, BorderLayout.EAST);
		}
		statusRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, statusRow.getPreferredSize().height));
		add(statusRow);

		// Not paid yet: a full-width button that opens who to pay
		if (hasBuyIn && !paid) {
			JButton pay = new OutlineButton("Pay " + NumberFmt.compact(event.getBuyInGp()) + " buy-in", UIConstants.ACCENT_GOLD);
			pay.setToolTipText("See who to pay");
			pay.setAlignmentX(Component.LEFT_ALIGNMENT);
			pay.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
			pay.addActionListener(e -> actions.showBuyIn(event));
			add(gap(6));
			add(pay);
		}

		boolean open = event.isSignUpOpen();
		if (flagsEnabled && (open || Flag.of(event.getMyFlag()) != null)) {
			add(gap(8));
			add(flagSummary(open));
		}

		if (open && checkIn != null && !checkedIn && checkIn.isOpen()) {
			add(gap(10));
			buildCheckIn(checkIn);
			return; // check-in carries its own Withdraw
		} else if (checkIn != null && !checkedIn && checkIn.isClosed()) {
			add(gap(8));
			add(Labels.wrapped("Check-in closed. Ask an admin if you're still in.", FontManager.getRunescapeSmallFont(), UIConstants.TEXT_MUTED, 160));
		}

		if (open) {
			add(gap(10));
			JButton withdraw = new OutlineButton("Withdraw", UIConstants.ERROR_COLOR);
			withdraw.setAlignmentX(Component.LEFT_ALIGNMENT);
			withdraw.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
			withdraw.addActionListener(e -> switchTo(Mode.CONFIRM_WITHDRAW));
			add(withdraw);
		} else {
			add(gap(8));
			add(Labels.wrapped("Sign-ups are closed: teams are being drafted.", FontManager.getRunescapeSmallFont(), UIConstants.TEXT_MUTED, 160));
		}
	}

	/** Check-in: tag and time left, the deadline, how many are in, then Withdraw / I'm in. */
	private void buildCheckIn(EventsResponse.CheckIn checkIn) {
		boolean lastCall = checkIn.isLastCall();
		JPanel head = Labels.row();
		head.add(pill(lastCall ? "LAST CALL" : "CHECK-IN", lastCall ? UIConstants.ERROR_COLOR : UIConstants.ACCENT_GOLD), BorderLayout.WEST);
		head.add(Labels.small(checkIn.getTimeLeft() + " left", lastCall ? UIConstants.ERROR_COLOR : UIConstants.TEXT_SECONDARY), BorderLayout.EAST);
		head.setMaximumSize(new Dimension(Integer.MAX_VALUE, head.getPreferredSize().height));
		add(head);
		add(gap(6));
		add(Labels.small("Confirm by " + DateTimeUtil.formatDayTime(checkIn.getClosesAt()), UIConstants.TEXT_SECONDARY));

		int total = event.getSignUpCount();
		if (total > 0) {
			add(gap(8));
			JPanel progress = Labels.row();
			((BorderLayout) progress.getLayout()).setHgap(8);
			JPanel barCell = new JPanel(new GridBagLayout()); // centres the bar on the count
			barCell.setOpaque(false);
			GridBagConstraints fill = new GridBagConstraints();
			fill.fill = GridBagConstraints.HORIZONTAL;
			fill.weightx = 1;
			int in = Math.min(checkIn.getConfirmed(), total);
			barCell.add(new ProgressBar(in * 100 / total, UIConstants.ACCENT_GREEN), fill);
			progress.add(barCell, BorderLayout.CENTER);
			progress.add(Labels.small(in + " / " + total + " in", UIConstants.TEXT_MUTED), BorderLayout.EAST);
			progress.setMaximumSize(new Dimension(Integer.MAX_VALUE, progress.getPreferredSize().height));
			add(progress);
		}

		add(gap(10));
		JPanel buttons = new JPanel(new GridLayout(1, 2, 6, 0));
		buttons.setOpaque(false);
		buttons.setAlignmentX(Component.LEFT_ALIGNMENT);
		buttons.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
		JButton withdraw = new OutlineButton("Withdraw", UIConstants.ERROR_COLOR);
		withdraw.addActionListener(e -> switchTo(Mode.CONFIRM_WITHDRAW));
		JButton in = new AccentButton("I'm in", UIConstants.ACCENT_GREEN);
		in.setForeground(new Color(15, 30, 10)); // white is unreadable on the light green
		in.addActionListener(e -> {
			busy("Checking in...");
			actions.confirm(event, this::finish);
		});
		buttons.add(withdraw);
		buttons.add(in);
		add(buttons);
	}

	/** The player's own flag + note, with Edit; or an invite to add one. */
	private JComponent flagSummary(boolean editable) {
		Flag flag = Flag.of(event.getMyFlag());
		if (flag == null) {
			JPanel col = Labels.column();
			col.setAlignmentX(Component.LEFT_ALIGNMENT);
			JButton add = new OutlineButton("<html>+ Add availability <font color='" + String.format("#%06x", UIConstants.TEXT_SECONDARY.getRGB() & 0xffffff) + "'>(optional)</font></html>", UIConstants.ACCENT_BLUE);
			add.setAlignmentX(Component.LEFT_ALIGNMENT);
			add.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
			add.addActionListener(e -> openEditForm());
			col.add(add);
			col.add(gap(4));
			col.add(Labels.wrapped(NOT_SURE, FontManager.getRunescapeSmallFont(), UIConstants.TEXT_MUTED, 165));
			return col;
		}
		RoundedPanel box = new RoundedPanel(new BorderLayout(), 8) {
			@Override
			protected void paintComponent(Graphics g) {
				super.paintComponent(g);
				Graphics2D g2 = (Graphics2D) g.create();
				g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				g2.setColor(Colors.withAlpha(flag.color, 90));
				g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
				g2.dispose();
			}
		};
		box.setBackground(Colors.withAlpha(flag.color, 22));
		box.setBorder(new EmptyBorder(7, 8, 7, 8));
		box.setAlignmentX(Component.LEFT_ALIGNMENT);

		JPanel head = Labels.row();
		JPanel left = Labels.flow();
		((FlowLayout) left.getLayout()).setHgap(0);
		left.add(new ColorDot(flag.color, 7));
		left.add(Box.createHorizontalStrut(6));
		left.add(Labels.bold(flag.label, flag.color));
		head.add(left, BorderLayout.WEST);
		if (editable) {
			JButton edit = new OutlineButton("Edit", flag.color);
			edit.setMargin(new Insets(1, 8, 1, 8));
			edit.setPreferredSize(new Dimension(edit.getPreferredSize().width, 20));
			edit.addActionListener(e -> openEditForm());
			head.add(edit, BorderLayout.EAST);
		}

		JPanel inner = Labels.column();
		inner.add(head);
		String note = event.getMyNote();
		if (note != null && !note.isEmpty()) {
			inner.add(gap(4));
			inner.add(Labels.wrapped(note, FontManager.getRunescapeSmallFont(), UIConstants.TEXT_PRIMARY, 150));
		}
		box.add(inner, BorderLayout.CENTER);
		box.setMaximumSize(new Dimension(Integer.MAX_VALUE, box.getPreferredSize().height));
		return box;
	}

	/** The picked flag's meaning under the chips; blank (keeping its height) when none is picked. */
	private void showMeaning(JLabel meaning) {
		meaning.setText(draftFlag == null ? " " : draftFlag.meaning);
		if (draftFlag != null) meaning.setForeground(draftFlag.color);
	}

	private void openEditForm() {
		draftFlag = Flag.of(event.getMyFlag());
		draftNote = event.getMyNote() == null ? "" : event.getMyNote();
		switchTo(Mode.EDIT_FORM);
	}

	// ---- Form ----

	private void buildForm() {
		boolean editing = mode == Mode.EDIT_FORM;

		JPanel titleRow = Labels.row();
		titleRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 16));
		titleRow.add(Labels.bold("Your availability", UIConstants.TEXT_PRIMARY), BorderLayout.WEST);
		titleRow.add(Labels.small("optional", UIConstants.TEXT_MUTED), BorderLayout.EAST);
		add(titleRow);
		add(gap(3));
		add(Labels.wrapped(NOT_SURE, FontManager.getRunescapeSmallFont(), UIConstants.TEXT_MUTED, 165));
		add(gap(6));

		JLabel meaning = Labels.small(" ", UIConstants.TEXT_SECONDARY);
		NoteArea area = new NoteArea(draftNote);
		area.setEnabled(draftFlag != null); // the note belongs to a flag; without one it isn't saved
		JPanel chips = new JPanel(new GridLayout(1, 3, 4, 0));
		chips.setOpaque(false);
		chips.setAlignmentX(Component.LEFT_ALIGNMENT);
		chips.setMaximumSize(new Dimension(Integer.MAX_VALUE, 24));
		FlagChip[] chipViews = new FlagChip[Flag.values().length];
		for (Flag f : Flag.values()) {
			FlagChip chip = new FlagChip(f);
			chipViews[f.ordinal()] = chip;
			Clickable.onPress(chip, () -> {
				draftFlag = draftFlag == f ? null : f;   // click again to clear
				for (FlagChip c : chipViews) c.setSelected(c.flag == draftFlag);
				showMeaning(meaning);
				area.setEnabled(draftFlag != null);
			});
			chip.setSelected(f == draftFlag);
			chips.add(chip);
		}
		add(chips);
		add(gap(5));
		showMeaning(meaning);
		add(meaning);
		add(gap(6));

		JLabel counter = Labels.small(draftNote.length() + "/" + NOTE_MAX, UIConstants.TEXT_MUTED);
		area.getDocument().addDocumentListener(new DocumentListener() {
			private void changed() {
				draftNote = area.getText();
				counter.setText(draftNote.length() + "/" + NOTE_MAX);
			}

			public void insertUpdate(DocumentEvent e) { changed(); }
			public void removeUpdate(DocumentEvent e) { changed(); }
			public void changedUpdate(DocumentEvent e) { changed(); }
		});
		RoundedPanel noteBox = new RoundedPanel(new BorderLayout(), 8) {
			@Override
			protected void paintComponent(Graphics g) {
				super.paintComponent(g);
				Graphics2D g2 = (Graphics2D) g.create();
				g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				g2.setColor(area.hasFocus() ? Colors.withAlpha(UIConstants.ACCENT_BLUE, 160) : UIConstants.BORDER_COLOR);
				g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
				g2.dispose();
			}
		};
		noteBox.setBackground(UIConstants.ROW_BG);
		noteBox.setBorder(new EmptyBorder(6, 7, 6, 7));
		noteBox.setAlignmentX(Component.LEFT_ALIGNMENT);
		JScrollPane scroll = new JScrollPane(area, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		scroll.setBorder(null);
		scroll.setOpaque(false);
		scroll.getViewport().setOpaque(false);
		slimScrollBar(scroll.getVerticalScrollBar());
		noteBox.add(scroll, BorderLayout.CENTER);
		area.addFocusListener(new java.awt.event.FocusAdapter() {
			public void focusGained(java.awt.event.FocusEvent e) { noteBox.repaint(); }
			public void focusLost(java.awt.event.FocusEvent e) { noteBox.repaint(); }
		});
		noteBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, noteBox.getPreferredSize().height));
		add(noteBox);
		add(gap(3));

		JPanel underNote = Labels.row();
		underNote.setMaximumSize(new Dimension(Integer.MAX_VALUE, 16));
		underNote.add(Labels.small("Shown to team captains", UIConstants.TEXT_MUTED), BorderLayout.WEST);
		underNote.add(counter, BorderLayout.EAST);
		add(underNote);

		add(gap(10));
		JPanel buttons = new JPanel(new GridLayout(1, 2, 6, 0));
		buttons.setOpaque(false);
		buttons.setAlignmentX(Component.LEFT_ALIGNMENT);
		buttons.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
		JButton cancel = new AccentButton("Cancel", UIConstants.BORDER_COLOR);
		cancel.addActionListener(e -> switchTo(Mode.IDLE));
		JButton confirm = new AccentButton(editing ? "Save" : "Sign up", editing ? UIConstants.ACCENT_GREEN : UIConstants.ACCENT_BLUE);
		confirm.addActionListener(e -> {
			if (editing) submitFlag(draftFlag, draftNote);
			else submitRegister();
		});
		buttons.add(cancel);
		buttons.add(confirm);
		add(buttons);

		if (editing && Flag.of(event.getMyFlag()) != null) {
			add(gap(6));
			JButton remove = new OutlineButton("Remove flag and note", UIConstants.ERROR_COLOR);
			remove.setAlignmentX(Component.LEFT_ALIGNMENT);
			remove.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
			remove.addActionListener(e -> submitFlag(null, ""));
			add(remove);
		}
	}

	// ---- Withdraw ----

	private void buildWithdrawConfirm() {
		RoundedPanel box = new RoundedPanel(new BorderLayout(), 8);
		box.setBackground(Colors.withAlpha(UIConstants.ERROR_COLOR, 24));
		box.setBorder(new EmptyBorder(8, 8, 8, 8));
		box.setAlignmentX(Component.LEFT_ALIGNMENT);
		JPanel inner = Labels.column();
		inner.add(Labels.bold("Withdraw?", UIConstants.TEXT_PRIMARY));
		inner.add(gap(4));
		inner.add(Labels.wrapped("Your sign-up and note are deleted. You can sign up again later.",
			FontManager.getRunescapeSmallFont(), UIConstants.TEXT_SECONDARY, 150));
		box.add(inner, BorderLayout.CENTER);
		box.setMaximumSize(new Dimension(Integer.MAX_VALUE, box.getPreferredSize().height));
		add(box);
		add(gap(8));

		JPanel buttons = new JPanel(new GridLayout(1, 2, 6, 0));
		buttons.setOpaque(false);
		buttons.setAlignmentX(Component.LEFT_ALIGNMENT);
		buttons.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
		JButton keep = new AccentButton("Keep", UIConstants.BORDER_COLOR);
		keep.addActionListener(e -> switchTo(Mode.IDLE));
		JButton withdraw = new AccentButton("Withdraw", UIConstants.ERROR_COLOR);
		withdraw.addActionListener(e -> {
			busy("Withdrawing...");
			actions.withdraw(event, this::finish);
		});
		buttons.add(keep);
		buttons.add(withdraw);
		add(buttons);
	}

	// ---- Submit ----

	private void submitRegister() {
		busy("Signing up...");
		actions.register(event, draftFlag == null ? null : draftFlag.key, draftNote.trim(), this::finish);
	}

	private void submitFlag(Flag flag, String note) {
		busy("Saving...");
		actions.saveFlag(event, flag == null ? null : flag.key, flag == null ? "" : note.trim(), this::finish);
	}

	/** On success the panel reloads and rebuilds the card; on failure we stay and show why. */
	private void finish(String failure) {
		SwingUtilities.invokeLater(() -> {
			error = failure;
			mode = failure == null ? Mode.IDLE : returnMode;
			render();
		});
	}

	private void busy(String text) {
		returnMode = mode;
		busyText = text;
		error = null;
		mode = Mode.BUSY;
		render();
	}

	private void switchTo(Mode next) {
		error = null;
		mode = next;
		render();
	}

	// ---- Small pieces ----

	private static Component gap(int h) {
		return Box.createRigidArea(new Dimension(0, h));
	}

	/** Thin rounded thumb, no track or arrow buttons. */
	private static void slimScrollBar(JScrollBar bar) {
		bar.setOpaque(false);
		bar.setPreferredSize(new Dimension(8, 0));
		bar.setUI(new javax.swing.plaf.basic.BasicScrollBarUI() {
			@Override
			protected JButton createDecreaseButton(int orientation) { return noButton(); }

			@Override
			protected JButton createIncreaseButton(int orientation) { return noButton(); }

			@Override
			protected void paintTrack(Graphics g, JComponent c, Rectangle r) { }

			@Override
			protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
				if (r.isEmpty()) return;
				Graphics2D g2 = (Graphics2D) g.create();
				g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				g2.setColor(UIConstants.TEXT_MUTED);
				g2.fillRoundRect(r.x + 4, r.y, r.width - 4, r.height, 4, 4); // 4px gap from the text
				g2.dispose();
			}

			private JButton noButton() {
				JButton b = new JButton();
				b.setPreferredSize(new Dimension(0, 0));
				return b;
			}
		});
	}

	private static JButton fullWidthButton(String text, Color color) {
		JButton b = new AccentButton(text, color);
		b.setAlignmentX(Component.LEFT_ALIGNMENT);
		b.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
		b.setPreferredSize(new Dimension(100, 28));
		return b;
	}

	/** Small rounded status chip. */
	private static JLabel pill(String text, Color color) {
		JLabel l = new JLabel(text) {
			@Override
			protected void paintComponent(Graphics g) {
				Graphics2D g2 = (Graphics2D) g.create();
				g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				g2.setColor(Colors.withAlpha(color, 26));
				g2.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
				g2.dispose();
				super.paintComponent(g);
			}
		};
		l.setFont(FontManager.getRunescapeSmallFont());
		l.setForeground(color);
		l.setBorder(new EmptyBorder(3, 7, 3, 7));
		return l;
	}

	/** One flag option: a dot and a short word in a rounded pill. */
	static final class FlagChip extends JComponent {
		final Flag flag;
		private boolean selected;

		FlagChip(Flag flag) {
			this.flag = flag;
			setFont(FontManager.getRunescapeSmallFont());
			setPreferredSize(new Dimension(50, 24));
			setToolTipText(flag.meaning);
		}

		void setSelected(boolean value) {
			selected = value;
			repaint();
		}

		@Override
		protected void paintComponent(Graphics g) {
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			int w = getWidth(), h = getHeight();
			g2.setColor(selected ? Colors.withAlpha(flag.color, 45) : UIConstants.ROW_BG);
			g2.fillRoundRect(0, 0, w, h, 8, 8);
			g2.setColor(selected ? flag.color : UIConstants.BORDER_COLOR);
			g2.drawRoundRect(0, 0, w - 1, h - 1, 8, 8);

			FontMetrics fm = g2.getFontMetrics(getFont());
			int dot = 7, gapPx = 5;
			int textW = fm.stringWidth(flag.chip);
			int x = (w - dot - gapPx - textW) / 2;
			g2.setColor(selected ? flag.color : Colors.withAlpha(flag.color, 150));
			g2.fillOval(x, (h - dot) / 2, dot, dot);
			g2.setFont(getFont());
			g2.setColor(selected ? UIConstants.TEXT_PRIMARY : UIConstants.TEXT_SECONDARY);
			g2.drawString(flag.chip, x + dot + gapPx, (h - fm.getHeight()) / 2 + fm.getAscent());
			g2.dispose();
		}
	}

	/** Three-line note field with a placeholder and a hard length cap; disabled until a flag is picked. */
	static final class NoteArea extends JTextArea {
		NoteArea(String text) {
			super(text, 3, 10);
			setFont(FontManager.getRunescapeSmallFont());
			setForeground(UIConstants.TEXT_PRIMARY);
			setCaretColor(UIConstants.TEXT_PRIMARY);
			setLineWrap(true);
			setWrapStyleWord(true);
			setOpaque(false);
			setBorder(null);
			((AbstractDocument) getDocument()).setDocumentFilter(new DocumentFilter() {
				@Override
				public void replace(FilterBypass fb, int offset, int length, String text, AttributeSet attrs) throws BadLocationException {
					String clean = text == null ? "" : text.replace('\n', ' ');
					int room = NOTE_MAX - (fb.getDocument().getLength() - length);
					super.replace(fb, offset, length, clean.substring(0, Math.max(0, Math.min(room, clean.length()))), attrs);
				}

				@Override
				public void insertString(FilterBypass fb, int offset, String text, AttributeSet attr) throws BadLocationException {
					replace(fb, offset, 0, text, attr);
				}
			});
		}

		@Override
		protected void paintComponent(Graphics g) {
			super.paintComponent(g);
			if (getDocument().getLength() == 0) {
				g.setColor(UIConstants.TEXT_MUTED);
				g.setFont(getFont());
				FontMetrics fm = g.getFontMetrics();
				if (!isEnabled()) {
					g.drawString("Pick a flag to add a note", 0, fm.getAscent());
					return;
				}
				g.drawString("e.g. Away Sat-Sun, online", 0, fm.getAscent());
				g.drawString("evenings after 18:00", 0, fm.getAscent() + fm.getHeight());
			}
		}
	}
}
