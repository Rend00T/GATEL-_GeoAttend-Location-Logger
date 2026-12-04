package com.gatel.app;

import com.gatel.app.models.AttendanceLocation;
import com.gatel.app.ui.AttendancePresentation;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public final class AttendancePresentationTest {
    @Test public void activeConfirmedLocationsControlSelection() {
        var inactive=site(1,false,true);
        var sample=site(2,true,false);
        var confirmed=site(3,true,true);
        var second=site(4,true,true);
        assertTrue(AttendancePresentation.eligibleSites(List.of(inactive,sample),false).isEmpty());
        assertEquals(List.of(confirmed),AttendancePresentation.eligibleSites(List.of(inactive,sample,confirmed),false));
        assertEquals(List.of(confirmed,second),AttendancePresentation.eligibleSites(List.of(confirmed,second),false));
        assertEquals(List.of(sample,confirmed),AttendancePresentation.eligibleSites(List.of(inactive,sample,confirmed),true));
    }

    @Test public void automaticFixRunsOnceAndRejectsOldAttempt() {
        var visit=new AttendancePresentation.LocationVisit();
        assertTrue(visit.begin("check-in"));
        assertFalse(visit.begin("check-in"));
        assertTrue(visit.matches("check-in","check-in"));
        visit.reset();
        assertFalse(visit.matches("check-in","check-in"));
        assertTrue(visit.begin("checkout"));
        assertFalse(visit.matches("check-in","checkout"));
        assertTrue(visit.matches("checkout","checkout"));
    }

    @Test public void dayChangesAtJakartaMidnight() {
        long midnight=java.time.Instant.parse("2026-12-04T17:00:00Z").toEpochMilli();
        assertFalse(AttendancePresentation.sameDay(midnight-1,midnight));
        assertTrue(AttendancePresentation.sameDay(midnight,midnight+1));
    }

    private AttendanceLocation site(long id,boolean active,boolean confirmed) {
        return new AttendanceLocation(id,"Site","",0,0,100,"07:00","17:00",0,active,!confirmed,confirmed);
    }
}
