package com.gatel.app.location;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Looper;
import com.gatel.app.models.LocationFix;
import com.google.android.gms.location.*;
import com.google.android.gms.tasks.CancellationTokenSource;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.function.Consumer;

public final class FusedPosition {
    private final FusedLocationProviderClient client;
    private CancellationTokenSource request;
    private LocationCallback subscription;
    private final android.os.Handler handler = new android.os.Handler(Looper.getMainLooper());
    private Runnable watchdog;
    private int generation;
    private int requestGeneration;

    public FusedPosition(Context context) {
        client = LocationServices.getFusedLocationProviderClient(context.getApplicationContext());
    }

    public void cancelFix() {
        requestGeneration++;
        if (request != null) { request.cancel(); request = null; }
    }

    @SuppressLint("MissingPermission")
    public void current(Consumer<LocationFix> callback, Runnable failure) {
        cancelFix();
        int ticket = requestGeneration;
        request = new CancellationTokenSource();
        try {
            client.getCurrentLocation(new CurrentLocationRequest.Builder()
                    .setPriority(Priority.PRIORITY_HIGH_ACCURACY).setMaxUpdateAgeMillis(5_000)
                    .setDurationMillis(15_000).build(), request.getToken())
                    .addOnSuccessListener(location -> {
                        if (ticket != requestGeneration) return;
                        if (location == null) failure.run(); else callback.accept(LocationFix.from(location));
                    }).addOnFailureListener(error -> { if (ticket == requestGeneration) failure.run(); });
        } catch (SecurityException denied) { failure.run(); }
    }

    @SuppressLint("MissingPermission")
    public void start(int interval, Consumer<LocationFix> sample, Runnable failure) {
        stop();
        int ticket = generation;
        long timeout = Math.max(45, interval * 3) * 1000L;
        watchdog = () -> { if (ticket == generation) failure.run(); };
        handler.postDelayed(watchdog, timeout);
        subscription = new LocationCallback() {
            @Override public void onLocationResult(LocationResult result) {
                if (ticket != generation) return;
                ArrayList<android.location.Location> batch = new ArrayList<>(result.getLocations());
                batch.sort(Comparator.comparingLong(android.location.Location::getElapsedRealtimeNanos));
                for (android.location.Location point : batch) {
                    if (ticket != generation) return;
                    LocationFix fix = LocationFix.from(point);
                    if (GeofenceValidator.quality(fix, android.os.SystemClock.elapsedRealtimeNanos())
                            == GeofenceValidator.Status.INSIDE) {
                        handler.removeCallbacks(watchdog);
                        handler.postDelayed(watchdog, timeout);
                    }
                    sample.accept(fix);
                }
            }
        };
        try {
            client.requestLocationUpdates(new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, interval * 1000L)
                    .setMinUpdateIntervalMillis(interval * 1000L).build(), subscription, Looper.getMainLooper())
                    .addOnFailureListener(error -> { if (ticket == generation) failure.run(); });
        } catch (SecurityException denied) { failure.run(); }
    }

    public void stop() {
        generation++;
        if (watchdog != null) { handler.removeCallbacks(watchdog); watchdog = null; }
        if (subscription != null) { client.removeLocationUpdates(subscription); subscription = null; }
    }
}