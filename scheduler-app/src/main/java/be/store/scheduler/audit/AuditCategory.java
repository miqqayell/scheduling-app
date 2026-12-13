package be.store.scheduler.audit;

import java.util.Arrays;
import java.util.List;

public enum AuditCategory {
    SCHEDULE,
    AVAILABILITY,
    EMPLOYEES,
    RULES;

    static AuditCategory of(AuditAction action) {
        return switch (action) {
            case WEEK_CREATED, WEEK_DAY_HOURS_CHANGED, SCHEDULE_GENERATED, SCHEDULE_PUBLISHED, SHIFT_ADDED, SHIFT_CHANGED,
                 SHIFT_REMOVED, SHIFT_UNLOCKED, SHIFT_REMOVAL_UNDONE, SHIFT_REQUESTED, SHIFT_REQUEST_ACCEPTED,
                 SHIFT_REQUEST_DECLINED -> SCHEDULE;
            case AVAILABILITY_SUBMITTED, AVAILABILITY_CHANGED_BY_MANAGER -> AVAILABILITY;
            case SKILL_ADDED, SHIFT_TEMPLATE_ADDED, SHIFT_TEMPLATE_UPDATED, SHIFT_TEMPLATE_DELETED, SETTINGS_UPDATED,
                 STORE_HOURS_UPDATED, COVERAGE_RULE_ADDED, COVERAGE_RULE_UPDATED, COVERAGE_RULE_DELETED,
                 SHIFT_RULES_UPDATED -> RULES;
            case ADMIN_SEEDED, EMPLOYEE_INVITED, EMPLOYEE_UPDATED, INVITE_RESENT, INVITE_ACCEPTED,
                 PASSWORD_RESET_REQUESTED, PASSWORD_RESET, PRIVACY_NOTICE_ACCEPTED, EMPLOYEE_DEACTIVATED,
                 EMPLOYEE_REACTIVATED -> EMPLOYEES;
        };
    }

    public List<AuditAction> actions() {
        return Arrays.stream(AuditAction.values()).filter(a -> of(a) == this).toList();
    }
}
