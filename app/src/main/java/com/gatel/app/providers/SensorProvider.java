package com.gatel.app.providers;

import com.gatel.app.models.SensorSnapshot;
import com.gatel.app.models.SensorSnapshot.Type;
import java.util.Set;
import java.util.function.Consumer;

public interface SensorProvider {
    record Capability(boolean present, String name, String vendor, float range, float resolution) { }

    Capability capability(Type type);
    SensorSnapshot.State state(Type type);
    void monitor(Set<Type> required, Consumer<SensorSnapshot> observer);
    void close();
}