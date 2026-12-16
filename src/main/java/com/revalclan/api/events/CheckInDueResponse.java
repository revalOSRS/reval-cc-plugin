package com.revalclan.api.events;

import com.revalclan.api.common.ApiResponse;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/** GET /events/checkin-due?accountHash= : events whose check-in is open and still waits for this account. */
@Data
@EqualsAndHashCode(callSuper = true)
public class CheckInDueResponse extends ApiResponse {
    private List<Due> data;

    @lombok.Data
    public static class Due {
        private String eventId;
        private String name;
        private EventsResponse.CheckIn checkIn;
    }
}
