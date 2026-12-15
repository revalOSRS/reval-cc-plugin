package com.revalclan.api.events;

import com.revalclan.api.common.ApiResponse;
import lombok.Getter;

/** Reply to signing up, withdrawing or saving a flag. */
@Getter
public class RegistrationResponse extends ApiResponse {
    private Body data;

    @Getter
    public static class Body {
        /** Admin-written message for this event (e.g. where to meet); null when none is set. */
        private String registrationMessage;
    }
}
