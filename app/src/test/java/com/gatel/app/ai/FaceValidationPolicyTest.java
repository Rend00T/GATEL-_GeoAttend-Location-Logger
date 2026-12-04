package com.gatel.app.ai;

import org.junit.Test;
import static org.junit.Assert.*;

public final class FaceValidationPolicyTest {
    private static final String ID="4db89739-2ddc-4a71-b525-073752bd0e91";
    private FaceEvidence face(int count,String capture,String source,long processed) {
        return new FaceEvidence(7,2,5,"attempt",capture,capture==null?null:
                "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                1_000,1_100,processed,100,count,source,source);
    }

    @Test public void countDistinguishesFailureNoFaceAndMultipleFaces() {
        assertEquals(FaceValidationPolicy.Verdict.FAILED,FaceValidationPolicy.count(-1));
        assertEquals(FaceValidationPolicy.Verdict.NO_FACE,FaceValidationPolicy.count(0));
        assertEquals(FaceValidationPolicy.Verdict.ACCEPT,FaceValidationPolicy.count(1));
        assertEquals(FaceValidationPolicy.Verdict.MULTIPLE_FACES,FaceValidationPolicy.count(2));
    }

    @Test public void bindsOwnerLocationSessionAttemptAndTiming() {
        FaceEvidence result=face(1,ID,"REAL",1_200);
        assertTrue(FaceValidationPolicy.eligible(result,7,2,5,"attempt",1_000,1_300,300,false,true));
        assertFalse(FaceValidationPolicy.eligible(result,8,2,5,"attempt",1_000,1_300,300,false,true));
        assertFalse(FaceValidationPolicy.eligible(result,7,3,5,"attempt",1_000,1_300,300,false,true));
        assertFalse(FaceValidationPolicy.eligible(result,7,2,6,"attempt",1_000,1_300,300,false,true));
        assertFalse(FaceValidationPolicy.eligible(result,7,2,5,"retake",1_000,1_300,300,false,true));
        assertFalse(FaceValidationPolicy.eligible(result,7,2,5,"attempt",1_000,1_300,121_000_000_000L,false,true));
        assertFalse(FaceValidationPolicy.eligible(face(1,ID,"REAL",1_301),7,2,5,"attempt",1_000,1_300,300,false,true));
    }

    @Test public void releaseRejectsDemoGpsAndDemoSelfie() {
        assertFalse(FaceValidationPolicy.eligible(face(1,ID,"REAL",1_200),7,2,5,"attempt",1_000,1_300,300,false,false));
        assertFalse(FaceValidationPolicy.eligible(face(1,null,"DEMO",1_200),7,2,5,"attempt",1_000,1_300,300,false,true));
        assertTrue(FaceValidationPolicy.eligible(face(1,null,"DEMO",1_200),7,2,5,"attempt",1_000,1_300,300,true,false));
        assertFalse(FaceValidationPolicy.eligible(face(1,"../../private","REAL",1_200),7,2,5,"attempt",1_000,1_300,300,true,true));
        assertFalse(FaceValidationPolicy.eligible(face(1,ID,"MIXED",1_200),7,2,5,"attempt",1_000,1_300,300,true,true));
    }
}