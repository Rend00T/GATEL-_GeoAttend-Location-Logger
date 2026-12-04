package com.gatel.app.ui;

import com.gatel.app.models.AttendanceLocation;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;
import java.util.stream.Collectors;

public final class AttendancePresentation {
    private AttendancePresentation() { }

    public static List<AttendanceLocation> eligibleSites(List<AttendanceLocation> sites,boolean demo) {
        return sites.stream().filter(site -> site.active() && (demo || site.confirmed()))
                .collect(Collectors.toList());
    }

    public static boolean sameDay(long first,long second) {
        Calendar date=Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta"));
        date.setTimeInMillis(first);
        int year=date.get(Calendar.YEAR), day=date.get(Calendar.DAY_OF_YEAR);
        date.setTimeInMillis(second);
        return date.get(Calendar.YEAR)==year && date.get(Calendar.DAY_OF_YEAR)==day;
    }

    public static final class LocationVisit {
        private String requestedAttempt;

        public boolean begin(String attempt) {
            if (attempt==null || attempt.equals(requestedAttempt)) return false;
            requestedAttempt=attempt;
            return true;
        }

        public boolean matches(String resultAttempt,String currentAttempt) {
            return resultAttempt!=null && resultAttempt.equals(currentAttempt) && resultAttempt.equals(requestedAttempt);
        }

        public void reset() { requestedAttempt=null; }
    }
}
