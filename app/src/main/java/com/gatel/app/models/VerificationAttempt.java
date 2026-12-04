package com.gatel.app.models;

import com.gatel.app.providers.DemoVerification.FaceResult;
import com.gatel.app.ai.FaceEvidence;

public record VerificationAttempt(long userId, long siteId, long attendanceId, String attemptId,
                                  long startedAt, LocationFix gps, int demoScenario, FaceEvidence face,
                                  java.util.List<SensorSnapshot> sensors) {
    public VerificationAttempt(long userId,long siteId,long attendanceId,String attemptId,long startedAt,
                               LocationFix gps,int demoScenario,FaceResult face) {
        this(userId,siteId,attendanceId,attemptId,startedAt,gps,demoScenario,face,java.util.Collections.emptyList());
    }
    public VerificationAttempt(long userId,long siteId,long attendanceId,String attemptId,long startedAt,
                               LocationFix gps,int demoScenario,FaceResult face,java.util.List<SensorSnapshot> sensors) {
        this(userId,siteId,attendanceId,attemptId,startedAt,gps,demoScenario,
                FaceEvidence.demo(userId,siteId,attendanceId,attemptId,face),sensors);
    }
    public boolean real() { return gps != null; }
}