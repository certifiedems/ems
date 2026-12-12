package com.ems.config;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

/**
 * Shape of the free demo exam, bound from {@code app.demo-exam.*}.
 *
 * <p>Deliberately smaller than a real paper: the demo is for trying the exam
 * screen, the timer and the proctoring checks, not for rehearsing a full
 * sitting.</p>
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.demo-exam")
public class DemoExamProperties {

    /** Master switch. Off hides the demo from candidates and refuses every demo call. */
    private boolean enabled = true;

    /** Questions on a demo paper; fewer if the level's demo pool is smaller. */
    private int questionCount = 10;

    private int durationMinutes = 15;

    private BigDecimal passingPercentage = new BigDecimal("60");

    /**
     * Demo sittings one candidate may start per level per UTC day. Caps how
     * fast the demo pool can be walked, and the scoring load of a script.
     */
    private int dailyLimitPerLevel = 5;

    /**
     * Allowance after the timer runs out in which a submit still counts as on
     * time, for a request already in flight when the clock hit zero.
     */
    private int submitGraceSeconds = 30;
}
