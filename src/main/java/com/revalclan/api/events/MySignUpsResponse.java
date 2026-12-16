package com.revalclan.api.events;

import com.revalclan.api.common.ApiResponse;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/** GET /events/me?accountHash= : the account's own sign-ups (with flags) and requirement checks. */
@Data
@EqualsAndHashCode(callSuper = true)
public class MySignUpsResponse extends ApiResponse {
    private Body data;

    @lombok.Data
    public static class Body {
        private List<SignUp> signUps;
        private List<RequirementChecks> requirementChecks;
    }

    @lombok.Data
    public static class SignUp {
        private String eventId;
        private String status;
        private String flag;
        private String note;
        /** ISO time the account confirmed during check-in; null when it has not. */
        private String confirmedAt;
    }

    /** Checks for an open event the account has not signed up for, in the event's requirement order. */
    @lombok.Data
    public static class RequirementChecks {
        private String eventId;
        private List<Check> checks;
    }

    @lombok.Data
    public static class Check {
        private String label;
        private String have;
        private boolean met;
    }
}
