package wiki.creeper.plotfarm.scheduler;

public final class SystemSchedulerClock implements SchedulerClock {
    @Override
    public long currentTimeMillis() {
        return System.currentTimeMillis();
    }
}
