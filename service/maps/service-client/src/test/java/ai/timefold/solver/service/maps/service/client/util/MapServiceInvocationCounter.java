package ai.timefold.solver.service.maps.service.client.util;

import java.util.concurrent.atomic.AtomicInteger;

import jakarta.inject.Singleton;

@Singleton
public class MapServiceInvocationCounter {

    private AtomicInteger waypointsInvocationCounter = new AtomicInteger(0);

    private volatile String lastWaypointsOptions;

    public int getWaypointsInvocationCounter() {
        return waypointsInvocationCounter.get();
    }

    public String getLastWaypointsOptions() {
        return lastWaypointsOptions;
    }

    public void resetWaypointsInvocationCounter() {
        waypointsInvocationCounter.set(0);
        lastWaypointsOptions = null;
    }

    public void incrementWaypointsInvocationCounter(String options) {
        waypointsInvocationCounter.incrementAndGet();
        lastWaypointsOptions = options;
    }
}
