package com.gatel.app.sensors;

import android.content.Context;
import android.os.SystemClock;
import com.gatel.app.models.SensorSnapshot;
import com.gatel.app.models.SensorSnapshot.State;
import com.gatel.app.models.SensorSnapshot.Type;
import com.gatel.app.providers.AndroidSensorProvider;
import com.gatel.app.providers.DemoSensorProvider;
import com.gatel.app.providers.SensorProvider;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Consumer;

public final class SensorController {
    private final Context context;
    private final EnumMap<Type,SensorHistory> history = new EnumMap<>(Type.class);
    private final EnumMap<Type,SensorSnapshot> latest = new EnumMap<>(Type.class);
    private SensorProvider provider;
    private String source="REAL";
    private String preset="";
    private EnumSet<Type> wanted=EnumSet.noneOf(Type.class);
    private SensorPolicies.ShakeDetector shake=new SensorPolicies.ShakeDetector();
    private SensorPolicies.Stability motion=new SensorPolicies.Stability(), rotation=new SensorPolicies.Stability();
    private SensorSnapshot previousAcceleration;
    private long lastShakeAt;
    private Consumer<SensorSnapshot> historyListener = sample -> { };

    public record DeviceReadiness(SensorSnapshot acceleration, SensorSnapshot light, SensorSnapshot proximity,
                                  SensorSnapshot gyro, boolean motionStable, boolean rotationStable, boolean obstruction) { }

    public SensorController(Context context) {
        this.context=context.getApplicationContext();
        provider=new AndroidSensorProvider(this.context);
        for (Type type:Type.values()) history.put(type,new SensorHistory());
    }

    public void mode(boolean demo, String preset) {
        String next=demo?"DEMO":"REAL";
        if (source.equals(next) && (!demo || this.preset.equals(preset))) return;
        clear();
        source=next;
        this.preset=preset;
        provider=demo?new DemoSensorProvider(preset):new AndroidSensorProvider(context);
    }

    public void monitor(EnumSet<Type> required) {
        if (required.equals(wanted)) return;
        for (Type type:Type.values()) {
            if (wanted.contains(type) != required.contains(type)) {
                latest.remove(type);
                if (type==Type.ACCELEROMETER) {
                    previousAcceleration=null; motion=new SensorPolicies.Stability();
                    if (required.contains(type)) { shake=new SensorPolicies.ShakeDetector(); lastShakeAt=0; }
                }
                if (type==Type.GYROSCOPE) rotation=new SensorPolicies.Stability();
            }
        }
        wanted=required.clone();
        provider.monitor(wanted,this::receive);
    }

    private void receive(SensorSnapshot sample) {
        SensorSnapshot prior=latest.get(sample.type());
        if (!wanted.contains(sample.type()) || prior!=null && prior.elapsedNanos()>=sample.elapsedNanos()) return;
        latest.put(sample.type(),sample);
        if (sample.type()==Type.ACCELEROMETER) {
            long now=sample.elapsedNanos();
            motion.observe(SensorPolicies.quietAcceleration(previousAcceleration,sample),now);
            previousAcceleration=sample;
            if (shake.observe(sample.scalar(),now)) lastShakeAt=sample.recordedAt();
        } else if (sample.type()==Type.GYROSCOPE) {
            rotation.observe(SensorPolicies.lowRotation(sample.scalar()),sample.elapsedNanos());
        }
        if (history.get(sample.type()).add(sample)) historyListener.accept(sample);
    }

    public void onHistorySample(Consumer<SensorSnapshot> listener) {
        historyListener=listener==null?sample -> { }:listener;
    }

    public void tick() { if (provider instanceof DemoSensorProvider) ((DemoSensorProvider)provider).tick(); }
    public String source() { return source; }
    public SensorProvider.Capability capability(Type type) { return provider.capability(type); }
    public int shakeCount() { return shake.count(); }
    public long lastShakeAt() { return lastShakeAt; }

    public State state(Type type) {
        State state=provider.state(type);
        SensorSnapshot sample=latest.get(type);
        if (state==State.AVAILABLE && sample==null) return State.WAITING;
        if (state==State.AVAILABLE && type.vector && SystemClock.elapsedRealtimeNanos()-sample.elapsedNanos()>2_000_000_000L)
            return State.STALE;
        return state;
    }
    public SensorSnapshot latest(Type type) { return latest.get(type); }
    public List<SensorSnapshot> history(Type type) { return history.get(type).snapshot(); }

    public DeviceReadiness readiness() {
        SensorSnapshot proximity=latest(Type.PROXIMITY);
        return new DeviceReadiness(latest(Type.ACCELEROMETER),latest(Type.LIGHT),proximity,latest(Type.GYROSCOPE),
                motion.stable(),rotation.stable(),state(Type.PROXIMITY)==State.AVAILABLE && proximity!=null
                && SensorPolicies.near(proximity.scalar(),capability(Type.PROXIMITY).range()));
    }

    public List<SensorSnapshot> capture(long attemptStart) {
        long now=System.currentTimeMillis();
        ArrayList<SensorSnapshot> result=new ArrayList<>();
        for (Type type:Type.values()) {
            State status=state(type);
            SensorSnapshot value=latest(type);
            if (status==State.AVAILABLE && value!=null && value.recordedAt()>=attemptStart && value.recordedAt()<=now) result.add(value);
            else result.add(SensorSnapshot.missing(type,status==State.AVAILABLE?State.STALE:status,now,source));
        }
        return result;
    }

    public void stop() {
        provider.close();
        wanted.clear();
        latest.clear();
        previousAcceleration=null;
        motion=new SensorPolicies.Stability();
        rotation=new SensorPolicies.Stability();
    }

    public void clear() {
        stop();
        latest.clear();
        for (SensorHistory samples:history.values()) samples.clear();
        shake=new SensorPolicies.ShakeDetector(); lastShakeAt=0;
    }
}
