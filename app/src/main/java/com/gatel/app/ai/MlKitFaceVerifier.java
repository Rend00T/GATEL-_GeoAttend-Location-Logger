package com.gatel.app.ai;

import android.graphics.Bitmap;
import android.os.SystemClock;
import com.gatel.app.media.AttendancePhotoStore;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;
import java.io.File;
import java.util.function.Consumer;

public final class MlKitFaceVerifier implements AutoCloseable {
    private final FaceDetector detector=FaceDetection.getClient(new FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_NONE)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE).build());

    public record Capture(long user,long site,long attendance,String attempt,String id,long requested,
                          long completed,long elapsed) { }

    public void verify(File image,Capture capture,Consumer<FaceEvidence> result,Runnable error) {
        try {
            Bitmap bitmap=AttendancePhotoStore.decode(image,1280);
            if (bitmap==null) { error.run(); return; }
            String sha;
            try { sha=AttendancePhotoStore.digest(image); }
            catch (java.io.IOException failure) { bitmap.recycle(); error.run(); return; }
            try {
                detector.process(InputImage.fromBitmap(bitmap,0))
                        .addOnCompleteListener(AttendancePhotoStore.IO,task -> {
                            bitmap.recycle();
                            if (!task.isSuccessful()) { error.run(); return; }
                            result.accept(new FaceEvidence(capture.user(),capture.site(),capture.attendance(),
                                    capture.attempt(),capture.id(),sha,capture.requested(),capture.completed(),
                                    System.currentTimeMillis(),capture.elapsed(),task.getResult().size(),"REAL","REAL"));
                        });
            } catch (RuntimeException failure) { bitmap.recycle(); error.run(); }
        } catch (RuntimeException failure) { error.run(); }
    }

    @Override public void close() { detector.close(); }
}