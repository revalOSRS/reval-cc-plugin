package com.revalclan.api.events;

import com.revalclan.api.common.ApiResponse;
import com.revalclan.util.DateTimeUtil;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Response wrapper for GET /plugin/events
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class EventsResponse extends ApiResponse {
    private EventsData data;

    @Data
    public static class EventsData {
        private List<EventSummary> events;
    }

    @Getter
    @Setter
    public static class EventSummary {
        private String id;
        private String name;
        private String description;
        private String eventType;  // 'bingo', 'battleship_bingo', etc.
        private String status;     // 'active', 'completed'
        private String startDate;  // ISO 8601
        private String endDate;    // ISO 8601
        private List<EventRegistration> registrations;
        /** Admin-set buy-in in GP; null or 0 when the event is free. */
        private Long buyInGp;
        /** This account's own sign-up from GET /events/me (the public list is cached and by nickname). */
        private transient boolean mineLoaded;
        private transient String myStatus;
        private transient String myFlag;
        private transient String myNote;
        /** When this account confirmed it is still in; null until it does. */
        private transient String myConfirmedAt;

        /** Admin-set check-in window; null when the event has none. */
        private CheckIn checkIn;

        /** Admin-set sign-up requirements; have/met are filled per account from GET /events/me. */
        private List<Requirement> requirements;

        public boolean isCurrentlyActive() {
            return "active".equals(status);
        }

        /** Scheduled (sign-ups open) and planning (sign-ups closed, draft running) both list as upcoming. */
        public boolean isUpcoming() {
            return "scheduled".equals(status) || isPlanning();
        }

        public boolean isPlanning() {
            return "planning".equals(status);
        }

        public boolean isSignUpOpen() {
            return "scheduled".equals(status);
        }

        /** Signed up (by GET /events/me), not confirmed yet, and the check-in window is open. */
        public boolean needsMyCheckIn() {
            return mineLoaded && myConfirmedAt == null && checkIn != null && checkIn.isOpen()
                && ("pending".equalsIgnoreCase(myStatus) || "registered".equalsIgnoreCase(myStatus));
        }

        /** Active sign-ups (pending or registered): the check-in total. */
        public int getSignUpCount() {
            if (registrations == null) return 0;
            return (int) registrations.stream().filter(r -> r.isPending() || r.isRegistered()).count();
        }

        public boolean isLeaguesBingo() {
            return "leagues_bingo".equalsIgnoreCase(eventType);
        }

        public boolean isBingo() {
            return "bingo".equalsIgnoreCase(eventType);
        }

        /** Boards exist once the event has left the scheduled stage. */
        public boolean hasOpenableBoards() {
            return (isLeaguesBingo() || isBingo()) && !"scheduled".equals(status);
        }
        
        public String getFormattedStartDate() {
            return DateTimeUtil.formatShort(startDate);
        }

        public String getFormattedEndDate() {
            return DateTimeUtil.formatShort(endDate);
        }

        public String getDuration() {
            try {
                Instant start = DateTimeUtil.parseToInstant(startDate);
                Instant end = DateTimeUtil.parseToInstant(endDate);
                long days = ChronoUnit.DAYS.between(start, end);
                long hours = ChronoUnit.HOURS.between(start, end) % 24;

                if (days > 0) {
                    return days + " day" + (days != 1 ? "s" : "") +
                           (hours > 0 ? " " + hours + "h" : "");
                } else {
                    return hours + " hour" + (hours != 1 ? "s" : "");
                }
            } catch (Exception e) {
                return "Unknown";
            }
        }

        public String getTimeUntilStart() {
            try {
                Instant start = DateTimeUtil.parseToInstant(startDate);
                Instant now = Instant.now();

                if (now.isAfter(start)) return "Started";

                long days = ChronoUnit.DAYS.between(now, start);
                long hours = ChronoUnit.HOURS.between(now, start) % 24;

                if (days > 0) {
                    return "Starts in " + days + "d " + hours + "h";
                } else if (hours > 0) {
                    return "Starts in " + hours + "h";
                } else {
                    long minutes = ChronoUnit.MINUTES.between(now, start);
                    return "Starts in " + minutes + "m";
                }
            } catch (Exception e) {
                return "";
            }
        }

        public int getActiveRegistrationCount() {
            if (registrations == null) return 0;
            return (int) registrations.stream()
                .filter(EventRegistration::isActive)
                .count();
        }
        
        public String getEventTypeDisplay() {
            if (eventType == null) return "Event";
            switch (eventType.toLowerCase()) {
                case "bingo": return "Bingo";
                case "battleship_bingo": return "Battleship Bingo";
                case "leagues_bingo": return "Leagues Bingo";
                case "skilling": return "Skilling Competition";
                case "boss": return "Boss Competition";
                case "pvp": return "PvP Event";
                default: return eventType.substring(0, 1).toUpperCase() + eventType.substring(1);
            }
        }
    }

    @Getter
    @Setter
    public static class EventRegistration {
        private String osrsNickname;
        private String status;
        
        public boolean isPending() {
            return "pending".equals(status);
        }
        
        public boolean isRegistered() {
            return "registered".equals(status);
        }
        
        public boolean isScheduled() {
            return "scheduled".equals(status);
        }
        
        public boolean isActive() {
            return isPending() || isRegistered() || isScheduled();
        }
    }

    /** Window in which signed-up players confirm they are still in. */
    @Getter
    @Setter
    public static class CheckIn {
        private String opensAt;
        private String closesAt;
        /** Sign-ups that have confirmed so far. */
        private int confirmed;

        public boolean isOpen() {
            Instant now = Instant.now();
            Instant opens = instant(opensAt), closes = instant(closesAt);
            return opens != null && closes != null && !now.isBefore(opens) && now.isBefore(closes);
        }

        public boolean isClosed() {
            Instant closes = instant(closesAt);
            return closes != null && !Instant.now().isBefore(closes);
        }

        /** Open, with a day or less to go. */
        public boolean isLastCall() {
            return isOpen() && Duration.between(Instant.now(), instant(closesAt)).compareTo(Duration.ofHours(24)) <= 0;
        }

        /** "2d 4h", "5h", "40m" until the window closes. */
        public String getTimeLeft() {
            Instant closes = instant(closesAt);
            return closes == null ? "" : DateTimeUtil.formatRemaining(Duration.between(Instant.now(), closes));
        }

        private static Instant instant(String iso) {
            try {
                return iso == null ? null : DateTimeUtil.parseToInstant(iso);
            } catch (RuntimeException e) {
                return null;
            }
        }
    }

    /** One sign-up requirement, e.g. "Slayer 85" or "Vorkath 50 KC". */
    @Getter
    @Setter
    public static class Requirement {
        private String label;
        /** The player's own value ("87", "12", "Done"); null when unknown. */
        private transient String have;
        /** Null when the backend could not check it for this account. */
        private transient Boolean met;
    }
}
