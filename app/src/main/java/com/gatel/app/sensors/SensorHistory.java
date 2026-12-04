package com.gatel.app.sensors;

import com.gatel.app.models.SensorSnapshot;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

public final class SensorHistory {
    private final ArrayDeque<SensorSnapshot> points=new ArrayDeque<>();

    public void add(SensorSnapshot sample) {
        SensorSnapshot last=points.peekLast();
        if (last!=null && sample.elapsedNanos()<=last.elapsedNanos()) return;
        if (last==null || sample.elapsedNanos()-last.elapsedNanos()>=200_000_000L || sample.segment()!=last.segment())
            points.addLast(sample);
        while (!points.isEmpty() && (points.size()>240
                || sample.elapsedNanos()-points.getFirst().elapsedNanos()>45_000_000_000L)) points.removeFirst();
    }

    public List<SensorSnapshot> snapshot() { return new ArrayList<>(points); }
    public void clear() { points.clear(); }
}