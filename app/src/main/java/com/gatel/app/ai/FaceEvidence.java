package com.gatel.app.ai;

import com.gatel.app.providers.DemoVerification;

public final class FaceEvidence {
    public final long userId, siteId, attendanceId, requestedAt, capturedAt, processedAt, elapsedCapture;
    public final String attemptId, captureId, sha256, cameraSource, faceSource;
    public final int count;

    public static FaceEvidence demo(long user,long site,long attendance,String attempt,DemoVerification.FaceResult result) {
        if (result==null) return null;
        return new FaceEvidence(user,site,attendance,attempt,null,null,result.timestamp(),result.timestamp(),
                result.timestamp(),0,result.valid()?result.faceCount():-1,"DEMO","DEMO");
    }

    FaceEvidence(long userId,long siteId,long attendanceId,String attemptId,String captureId,String sha256,
                 long requestedAt,long capturedAt,long processedAt,long elapsedCapture,int count,
                 String cameraSource,String faceSource) {
        this.userId=userId; this.siteId=siteId; this.attendanceId=attendanceId;
        this.attemptId=attemptId; this.captureId=captureId; this.sha256=sha256;
        this.requestedAt=requestedAt; this.capturedAt=capturedAt; this.processedAt=processedAt;
        this.elapsedCapture=elapsedCapture; this.count=count;
        this.cameraSource=cameraSource; this.faceSource=faceSource;
    }

}
