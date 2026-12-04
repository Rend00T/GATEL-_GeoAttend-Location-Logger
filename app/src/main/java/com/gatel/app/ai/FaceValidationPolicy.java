package com.gatel.app.ai;

import com.gatel.app.media.AttendancePhotoStore;

public final class FaceValidationPolicy {
    public enum Verdict { ACCEPT, NO_FACE, MULTIPLE_FACES, FAILED }
    private FaceValidationPolicy() { }

    public static Verdict count(int count) {
        if (count<0) return Verdict.FAILED;
        if (count==0) return Verdict.NO_FACE;
        return count==1?Verdict.ACCEPT:Verdict.MULTIPLE_FACES;
    }

    public static boolean eligible(FaceEvidence face,long user,long site,long attendance,String attempt,
                                   long started,long now,long elapsedNow,boolean debug,boolean realGps) {
        if (face==null || attempt==null || !attempt.equals(face.attemptId) || user!=face.userId
                || site!=face.siteId || attendance!=face.attendanceId || count(face.count)!=Verdict.ACCEPT
                || face.requestedAt<started || face.capturedAt<face.requestedAt || face.processedAt<face.capturedAt
                || face.processedAt>now || now-face.capturedAt>120_000) return false;
        if ("DEMO".equals(face.faceSource)) return debug && "DEMO".equals(face.cameraSource)
                && face.captureId==null && face.sha256==null;
        return "REAL".equals(face.faceSource) && "REAL".equals(face.cameraSource) && (debug || realGps)
                && AttendancePhotoStore.safeId(face.captureId) && face.sha256!=null && face.sha256.matches("[a-f0-9]{64}")
                && face.elapsedCapture>0 && elapsedNow>=face.elapsedCapture && elapsedNow-face.elapsedCapture<=120_000_000_000L;
    }
}