package com.gatel.app;

import org.junit.Test;
import static org.junit.Assert.*;
import com.gatel.app.security.PasswordHasher;
import com.gatel.app.services.AttendancePolicy;
import com.gatel.app.services.ReportCsv;
import java.util.Calendar;
import java.util.TimeZone;

public final class PhaseTwoRulesTest {
    @Test public void derivesStandardPbkdf2KnownVector() {
        byte[] derived = new PasswordHasher().derive("password", new byte[]{115,97,108,116}, 2);
        StringBuilder hex = new StringBuilder();
        for (byte value : derived) hex.append(String.format(java.util.Locale.ROOT, "%02x", value & 255));
        assertEquals("ae4d0c95af6b46d32d0adff928f06dd02a303f8ef3c251dfd6e2d85a95474c43", hex.toString());
    }

    @Test public void saltAndWhitespaceAffectPasswordVerification() {
        PasswordHasher hasher = new PasswordHasher();
        byte[] salt = hasher.newSalt();
        assertFalse(java.util.Arrays.equals(salt,hasher.newSalt()));
        byte[] hash = hasher.derive(" pass ",salt,100);
        assertTrue(hasher.matches(" pass ",salt,100,hash));
        assertFalse(hasher.matches("pass",salt,100,hash));
    }

    @Test public void punctualityAndFreshnessUseExplicitBoundaries() {
        Calendar time = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta"));
        time.set(2026,11,4,0,10,0);
        assertEquals("LATE",AttendancePolicy.punctuality(time.getTimeInMillis(),"23:45","06:00",20));
        assertEquals("ON_TIME",AttendancePolicy.punctuality(time.getTimeInMillis(),"23:45","06:00",25));
        assertEquals("UNKNOWN",AttendancePolicy.punctuality(time.getTimeInMillis(),"xx","06:00",25));
        assertTrue(AttendancePolicy.fresh(1,120001));
        assertFalse(AttendancePolicy.fresh(1,120002));
        assertEquals(0,AttendancePolicy.seconds(2000,1000));
    }

    @Test public void spreadsheetGuardsWhitespaceControlsAndQuotes() {
        assertEquals("\"'\t =1\"",ReportCsv.field("\t =1"));
        assertEquals("\"'\u200b@SUM(1)\"",ReportCsv.field("\u200b@SUM(1)"));
        assertEquals("\"Bandung, \"\"ITS\"\"\"",ReportCsv.field("Bandung, \"ITS\""));
    }
}