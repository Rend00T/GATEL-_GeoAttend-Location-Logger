package com.gatel.app;

import org.junit.Test;
import static org.junit.Assert.*;

public final class DemoRulesTest {
    @Test public void acceptsCheckInAndCheckOutOnlyInTheRightSessionState() {
        assertTrue(DemoRules.canConfirm(0, 0, false, false));
        assertTrue(DemoRules.canConfirm(0, 0, true, true));
        assertFalse(DemoRules.canConfirm(0, 0, false, true));
        assertFalse(DemoRules.canConfirm(0, 0, true, false));
    }

    @Test public void rejectedLocationAndSelfieScenariosCannotCompleteAttendance() {
        for (int failedScenario = 1; failedScenario <= 5; failedScenario++) {
            assertFalse(DemoRules.canConfirm(failedScenario, 0, false, false));
            assertFalse(DemoRules.canConfirm(0, failedScenario, true, true));
        }
    }

    @Test public void trackingPointsRespectTheSelectedInterval() {
        assertEquals(12, DemoRules.recordedPoints(63, "5 detik"));
        assertEquals(6, DemoRules.recordedPoints(63, "10 detik"));
        assertEquals(2, DemoRules.recordedPoints(63, "30 detik"));
        assertEquals(0, DemoRules.recordedPoints(-1, "5 detik"));
    }

    @Test public void csvEscapesTextAndDefangsFormulaPrefixes() {
        assertEquals("\"Kampus, \"\"ITS\"\"\"", DemoRules.csvField("Kampus, \"ITS\""));
        assertEquals("\"'=1+1\"", DemoRules.csvField("=1+1"));
    }
}