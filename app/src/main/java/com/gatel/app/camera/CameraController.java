package com.gatel.app.camera;

import android.content.Context;
import android.os.SystemClock;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.view.PreviewView;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;
import androidx.camera.core.CameraState;
import com.gatel.app.ai.FaceEvidence;
import com.gatel.app.ai.MlKitFaceVerifier;
import com.gatel.app.media.AttendancePhotoStore;
import java.io.File;
import java.io.IOException;
import java.util.function.Consumer;

public final class CameraController {
    public enum State { IDLE, INITIALIZING, READY, CAPTURING, ANALYZING, RESULT, ERROR }
    public record Owner(long user,long site,long attendance,String attempt) { }
    private final Context context;
    private final LifecycleOwner lifecycle;
    private final AttendancePhotoStore photos;
    private ProcessCameraProvider provider;
    private Preview preview;
    private ImageCapture capture;
    private LiveData<CameraState> cameraState;
    private Observer<CameraState> cameraObserver;
    private LiveData<PreviewView.StreamState> streamState;
    private Observer<PreviewView.StreamState> streamObserver;
    private State state=State.IDLE;
    private long generation;
    private boolean canSwitch;
    private boolean front=true;

    public CameraController(Context context,LifecycleOwner lifecycle,AttendancePhotoStore photos) {
        this.context=context;
        this.lifecycle=lifecycle;
        this.photos=photos;
    }

    public State state() {return state;}
    public boolean canSwitch() {return canSwitch;}

    public void bind(PreviewView surface,boolean switchCamera,Consumer<String> feedback) {
        release();
        long ticket=generation;
        if (switchCamera) front=!front;
        state=State.INITIALIZING;
        feedback.accept("Menyiapkan kamera…");
        var main=ContextCompat.getMainExecutor(context);
        var future=ProcessCameraProvider.getInstance(context);
        future.addListener(() -> {
            if (ticket!=generation) return;
            try {
                provider=future.get();
                boolean hasFront=provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA);
                boolean hasBack=provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA);
                canSwitch=hasFront && hasBack;
                if (!hasFront && !hasBack) throw new IllegalStateException("No camera");
                front=hasFront && (front || !hasBack);
                CameraSelector selector=front?CameraSelector.DEFAULT_FRONT_CAMERA:CameraSelector.DEFAULT_BACK_CAMERA;
                int rotation=surface.getDisplay()==null?android.view.Surface.ROTATION_0:surface.getDisplay().getRotation();
                preview=new Preview.Builder().setTargetRotation(rotation).build();
                capture=new ImageCapture.Builder().setTargetRotation(rotation)
                        .setJpegQuality(88).setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build();
                preview.setSurfaceProvider(surface.getSurfaceProvider());
                androidx.camera.core.Camera bound=provider.bindToLifecycle(lifecycle,selector,preview,capture);
                streamState=surface.getPreviewStreamState();
                streamObserver=stream -> {
                    if (ticket!=generation || state!=State.INITIALIZING && state!=State.READY) return;
                    boolean streaming=stream==PreviewView.StreamState.STREAMING;
                    state=streaming?State.READY:State.INITIALIZING;
                    feedback.accept(streaming?(front?"Kamera depan · Siap":"Kamera belakang · Siap")
                            :"Menunggu gambar kamera…");
                };
                streamState.observe(lifecycle,streamObserver);
                cameraState=bound.getCameraInfo().getCameraState();
                cameraObserver=status -> {
                    if (ticket!=generation || status.getError()==null) return;
                    state=State.ERROR;
                    feedback.accept("Kamera tidak dapat digunakan. Periksa izin, privasi kamera, atau aplikasi lain.");
                };
                cameraState.observe(lifecycle,cameraObserver);
            } catch (Exception failure) {
                state=State.ERROR;
                feedback.accept("Kamera tidak tersedia. Periksa izin, privasi kamera, atau aplikasi lain.");
            }
        },main);
    }

    public void take(Owner owner, Runnable shutterComplete, Consumer<FaceEvidence> result, Consumer<String> feedback) {
        if (state!=State.READY || capture==null) return;
        long ticket=generation;
        String id=AttendancePhotoStore.id();
        long requested=System.currentTimeMillis();
        state=State.CAPTURING;
        feedback.accept("Mengambil foto…");
        var main=ContextCompat.getMainExecutor(context);
        AttendancePhotoStore.IO.execute(() -> {
            try {
                File raw=photos.raw(id);
                main.execute(() -> {
                    if (ticket!=generation || capture==null) { abandon(id); return; }
                    try { capture.takePicture(new ImageCapture.OutputFileOptions.Builder(raw).build(),main,
                        new ImageCapture.OnImageSavedCallback() {
                            @Override public void onImageSaved(ImageCapture.OutputFileResults saved) {
                                if (ticket!=generation) {abandon(id);return;}
                                long completed=System.currentTimeMillis(), elapsed=SystemClock.elapsedRealtimeNanos();
                                shutterComplete.run();
                                state=State.ANALYZING;
                                feedback.accept("Menganalisis jumlah wajah di perangkat…");
                                AttendancePhotoStore.IO.execute(() -> analyze(raw, new MlKitFaceVerifier.Capture(
                                        owner.user(),owner.site(),owner.attendance(),owner.attempt(),id,requested,completed,elapsed),
                                        ticket,result,feedback));
                            }

                            @Override public void onError(ImageCaptureException error) {
                                abandon(id);
                                fail(ticket,feedback);
                            }
                        }); } catch (RuntimeException error) { abandon(id); fail(ticket,feedback); }
                });
            } catch (IOException failure) { main.execute(() -> fail(ticket,feedback)); }
        });
    }

    private void analyze(File raw,MlKitFaceVerifier.Capture operation,long ticket,
                         Consumer<FaceEvidence> result,Consumer<String> feedback) {
        var main=ContextCompat.getMainExecutor(context);
        try {
            File image=photos.normalize(operation.id(),raw);
            MlKitFaceVerifier detector=new MlKitFaceVerifier();
            detector.verify(image,operation, evidence -> {
                detector.close();
                main.execute(() -> {
                    if (ticket!=generation) { abandon(operation.id()); return; }
                    state=State.RESULT;
                    result.accept(evidence);
                });
            }, () -> {
                detector.close(); abandon(operation.id());
                main.execute(() -> fail(ticket,feedback));
            });
        } catch (IOException | RuntimeException failure) {
            abandon(operation.id()); main.execute(() -> fail(ticket,feedback));
        }
    }

    private void fail(long ticket,Consumer<String> feedback) {
        if (ticket!=generation) return;
        state=State.ERROR;
        feedback.accept("Foto atau deteksi wajah gagal. Coba kembali.");
    }

    private void abandon(String id) { AttendancePhotoStore.IO.execute(() -> photos.abandon(id)); }

    public void release() {
        generation++;
        state=State.IDLE;
        if (streamState!=null) streamState.removeObserver(streamObserver);
        streamState=null;
        streamObserver=null;
        if (cameraState!=null) cameraState.removeObserver(cameraObserver);
        cameraState=null;
        cameraObserver=null;
        if (provider!=null) {
            if (preview!=null) provider.unbind(preview);
            if (capture!=null) provider.unbind(capture);
        }
        preview=null;
        capture=null;
    }
}
