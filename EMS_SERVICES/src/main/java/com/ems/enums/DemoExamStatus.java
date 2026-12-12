package com.ems.enums;

/**
 * Where a demo sitting stands. There is no "expired": a sitting that runs out
 * of time is scored from its last autosave the next time anyone touches it, and
 * becomes {@link #SUBMITTED} like any other.
 */
public enum DemoExamStatus {
    IN_PROGRESS,
    SUBMITTED
}
