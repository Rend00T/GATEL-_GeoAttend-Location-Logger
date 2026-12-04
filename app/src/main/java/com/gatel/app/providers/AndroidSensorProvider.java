package com.gatel.app.providers;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;
import com.gatel.app.models.SensorSnapshot;
import com.gatel.app.models.SensorSnapshot.State;
import com.gatel.app.models.SensorSnapshot.Type;
import com.gatel.app.sensors.SensorPolicies;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.Consumer;

public final class AndroidSensorProvider implements SensorProvider, SensorEventListener {
    private final SensorManager manager;
    private final EnumMap<Type,Sensor> devices = new EnumMap<>(Type.class);
    private final EnumMap<Type,State> states = new EnumMap<>(Type.class);
    private final EnumSet<Type> registered = EnumSet.noneOf(Type.class);
    private final EnumMap<Type,Long> subscribedAt = new EnumMap<>(Type.class);
    private Consumer<SensorSnapshot> listener;
    private long sequence;

    public AndroidSensorProvider(Context context) {
        manager=(SensorManager)context.getSystemService(Context.SENSOR_SERVICE);
        for (Type type:Type.values()) {
            Sensor device=manager==null?null:manager.getDefaultSensor(androidType(type));
            if (device!=null) devices.put(type,device);
            states.put(type,device==null?State.UNAVAILABLE:State.PAUSED);
        }
    }

    private static int androidType(Type type) {
        switch (type) {
            case LIGHT: return Sensor.TYPE_LIGHT;
            case PROXIMITY: return Sensor.TYPE_PROXIMITY;
            case GYROSCOPE: return Sensor.TYPE_GYROSCOPE;
            default: return Sensor.TYPE_ACCELEROMETER;
        }
    }

    @Override public Capability capability(Type type) {
        Sensor device=devices.get(type);
        return device==null?new Capability(false,"","",0,0):
                new Capability(true,device.getName(),device.getVendor(),device.getMaximumRange(),device.getResolution());
    }

    @Override public State state(Type type) { return states.get(type); }

    @Override public void monitor(Set<Type> required, Consumer<SensorSnapshot> observer) {
        listener=observer;
        for (Type type:Type.values()) {
            Sensor device=devices.get(type);
            if (device==null) continue;
            if (!required.contains(type)) {
                if (registered.remove(type)) {
                    subscribedAt.remove(type);
                    manager.unregisterListener(this,device);
                    states.put(type,State.PAUSED);
                }
            } else if (!registered.contains(type) && states.get(type)!=State.REGISTRATION_FAILED) {
                long started=SystemClock.elapsedRealtimeNanos();
                boolean accepted;
                try { accepted=manager.registerListener(this,device,type.vector?40_000:SensorManager.SENSOR_DELAY_NORMAL); }
                catch (RuntimeException failure) { accepted=false; }
                states.put(type,accepted?State.WAITING:State.REGISTRATION_FAILED);
                if (accepted) {
                    registered.add(type);
                    subscribedAt.put(type,started);
                }
                sequence++;
            }
        }
    }

    @Override public void onSensorChanged(SensorEvent event) {
        Type type=null;
        for (Type key:registered) if (devices.get(key).getType()==event.sensor.getType()) {type=key;break;}
        if (type==null || listener==null || event.values.length<(type.vector?3:1)) return;
        long elapsed=event.timestamp;
        long age=SystemClock.elapsedRealtimeNanos()-elapsed;
        if (age<0 || elapsed<subscribedAt.getOrDefault(type,Long.MAX_VALUE)) return;
        long time=System.currentTimeMillis()-age/1_000_000;
        Double x=type.vector?(double)event.values[0]:null;
        Double y=type.vector?(double)event.values[1]:null;
        Double z=type.vector?(double)event.values[2]:null;
        double value=type.vector?SensorPolicies.magnitude(x,y,z):event.values[0];
        SensorSnapshot sample=new SensorSnapshot(type,State.AVAILABLE,x,y,z,value,time,elapsed,"REAL",event.accuracy,sequence);
        if (!sample.wellFormed()) return;
        states.put(type,State.AVAILABLE);
        listener.accept(sample);
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) { /* Accuracy is carried on each event. */ }

    @Override public void close() {
        if (manager!=null) manager.unregisterListener(this);
        registered.clear();
        subscribedAt.clear();
        listener=null;
        for (Type type:devices.keySet()) states.put(type,State.PAUSED);
    }
}
