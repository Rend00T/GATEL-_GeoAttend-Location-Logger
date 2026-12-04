package com.gatel.app.providers;

import android.os.SystemClock;
import com.gatel.app.models.SensorSnapshot;
import com.gatel.app.models.SensorSnapshot.State;
import com.gatel.app.models.SensorSnapshot.Type;
import com.gatel.app.sensors.SensorPolicies;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.Consumer;

public final class DemoSensorProvider implements SensorProvider {
    private final String preset;
    private final EnumSet<Type> active=EnumSet.noneOf(Type.class);
    private Consumer<SensorSnapshot> observer;
    private long segment;

    public DemoSensorProvider(String preset) { this.preset=preset; }

    @Override public Capability capability(Type type) {
        return new Capability(type!=Type.LIGHT || !preset.equals("Tidak tersedia"),"Sensor simulasi","GATEL",
                type==Type.PROXIMITY?5:0,0);
    }
    @Override public State state(Type type) {
        return !capability(type).present()?State.UNAVAILABLE:active.contains(type)?State.AVAILABLE:State.PAUSED;
    }
    @Override public void monitor(Set<Type> required, Consumer<SensorSnapshot> observer) {
        if (!active.equals(required)) {active.clear(); active.addAll(required); segment++;}
        this.observer=observer;
    }
    public void tick() {
        if (observer==null) return;
        long nanos=SystemClock.elapsedRealtimeNanos(), time=System.currentTimeMillis();
        double wave=Math.sin(nanos/1_800_000_000.0);
        for (Type type:active) {
            if (!capability(type).present()) continue;
            Double x=type.vector?wave/4:null, y=type.vector?0.12:null;
            Double z=type==Type.ACCELEROMETER?Double.valueOf(9.73):type==Type.GYROSCOPE?Double.valueOf(0.03):null;
            double value=type.vector?SensorPolicies.magnitude(x,y,z):type==Type.PROXIMITY?5:
                    (preset.equals("Gelap")?18:preset.equals("Terang")?420:120)+wave*3;
            observer.accept(new SensorSnapshot(type,State.AVAILABLE,x,y,z,value,time,nanos,"DEMO",0,segment));
        }
    }
    @Override public void close() {active.clear();observer=null;segment++;}
}