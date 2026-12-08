package net.kaleidoscope.series;

import net.momirealms.craftengine.core.plugin.CraftEngine;
import net.momirealms.craftengine.core.plugin.ResourceOperationCoordinator;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

/**
 * Shares one CE resource lease among synchronous series readers, following Cookery's CeResourceReadGate.
 * Readers enter after a generation is published and keep the lease until their guard closes.
 */
public final class SeriesResourceGate {
    private sealed interface State {}
    private record Closed() implements State {}
    private record Binding(Object generation, BooleanSupplier stillCurrent) {}
    private record Idle(Binding binding) implements State {}
    private static final class Publishing implements State {}
    private record Acquiring(Binding binding) implements State {}
    private record Epoch(Binding binding, ResourceOperationCoordinator.Lease lease) {}
    private record Active(Epoch epoch, int readers, boolean admitting) implements State {}
    private record Closing(Epoch epoch) implements State {}

    private final JavaPlugin owner;
    private final ResourceOperationCoordinator coordinator;
    private final BooleanSupplier lifecycleReady;
    private final AtomicReference<State> state = new AtomicReference<>(new Closed());
    private final AtomicReference<Throwable> failure = new AtomicReference<>();
    private final AtomicLong generation = new AtomicLong();

    public SeriesResourceGate(JavaPlugin owner) {
        this.owner = Objects.requireNonNull(owner);
        CraftEngine engine = CraftEngine.instance();
        this.coordinator = engine.resourceOperations();
        this.lifecycleReady = () -> owner.isEnabled() && !engine.isDisabled() && !engine.isStopping()
                && !engine.isEnabling() && !engine.isReloading();
    }

    /** Closes admission and publishes the next generation once CE finishes reloading. */
    public void schedulePublish() {
        invalidate();
        long expected = generation.incrementAndGet();
        long startedAt = System.nanoTime();
        Bukkit.getGlobalRegionScheduler().runAtFixedRate(owner, retry -> {
            if (!owner.isEnabled() || generation.get() != expected) { retry.cancel(); return; }
            boolean published = false;
            try {
                if (lifecycleReady.getAsBoolean()) published = publish(expected,
                        () -> generation.get() == expected && lifecycleReady.getAsBoolean());
            } catch (RuntimeException problem) {
                owner.getLogger().severe("CraftEngine 资源读门发布失败：" + problem);
                retry.cancel();
                return;
            }
            if (published) retry.cancel();
            else if (System.nanoTime() - startedAt > TimeUnit.SECONDS.toNanos(30)) {
                owner.getLogger().severe("CraftEngine 重载后 30 秒内资源读门仍处于关闭状态，相关家具操作暂停。");
                retry.cancel();
            }
        }, 1L, 1L);
    }

    private boolean publish(Object published, BooleanSupplier stillCurrent) {
        if (failure.get() != null) return false;
        State previous = state.get();
        if (!(previous instanceof Closed || previous instanceof Idle)) return false;
        Publishing publishing = new Publishing();
        if (!state.compareAndSet(previous, publishing)) return false;
        ResourceOperationCoordinator.Lease lease = null;
        try {
            lease = coordinator.acquire();
            Binding binding = new Binding(published, stillCurrent);
            if (failure.get() != null || !current(binding)) return false;
            return state.compareAndSet(publishing, new Idle(binding));
        } catch (ResourceOperationCoordinator.BusyException busy) {
            return false;
        } catch (RuntimeException | LinkageError problem) {
            poison(problem); throw problem;
        } finally {
            if (lease != null) release(lease);
            state.compareAndSet(publishing, new Closed());
        }
    }

    /** Returns an admitted guard, or null while resources are in transition. */
    public Guard tryEnter() {
        for (;;) {
            if (failure.get() != null || !owner.isEnabled()) return null;
            State observed = state.get();
            if (observed instanceof Active active) {
                if (!active.admitting() || active.readers() == Integer.MAX_VALUE) return null;
                if (!state.compareAndSet(active, new Active(active.epoch(), active.readers() + 1, true))) continue;
                Guard guard = new Guard(active.epoch());
                boolean admitted = false;
                try {
                    // Join first, then validate the captured generation while the lease stays held.
                    if (failure.get() != null) return null;
                    if (!current(active.epoch().binding())) { invalidate(); return null; }
                    admitted = true;
                    return guard;
                } catch (RuntimeException | LinkageError problem) { poison(problem); throw problem; }
                finally { if (!admitted) guard.close(); }
            }
            if (!(observed instanceof Idle idle)) return null;
            Acquiring acquiring = new Acquiring(idle.binding());
            if (!state.compareAndSet(idle, acquiring)) continue;
            ResourceOperationCoordinator.Lease lease = null;
            boolean transferred = false;
            try {
                lease = coordinator.acquire();
                if (failure.get() != null || !current(idle.binding())) return null;
                Epoch epoch = new Epoch(idle.binding(), lease);
                if (!state.compareAndSet(acquiring, new Active(epoch, 1, true))) return null;
                transferred = true;
                return new Guard(epoch);
            } catch (ResourceOperationCoordinator.BusyException busy) {
                state.compareAndSet(acquiring, idle);
                return null;
            } catch (RuntimeException | LinkageError problem) {
                poison(problem); throw problem;
            } finally {
                if (!transferred && lease != null) release(lease);
                state.compareAndSet(acquiring, new Closed());
            }
        }
    }

    /** Stops admission; admitted operations keep their lease until every guard closes. */
    public void invalidate() {
        for (;;) {
            State observed = state.get();
            State next = observed instanceof Active active
                    ? new Active(active.epoch(), active.readers(), false) : new Closed();
            if (state.compareAndSet(observed, next)) return;
        }
    }

    private boolean current(Binding binding) {
        return lifecycleReady.getAsBoolean() && binding.stillCurrent().getAsBoolean();
    }

    private void poison(Throwable problem) { failure.compareAndSet(null, problem); invalidate(); }

    private void release(ResourceOperationCoordinator.Lease lease) {
        try { lease.close(); }
        catch (RuntimeException | LinkageError problem) { poison(problem); throw problem; }
    }

    public final class Guard implements AutoCloseable {
        private final Epoch epoch;
        private final AtomicBoolean closed = new AtomicBoolean();
        private Guard(Epoch epoch) { this.epoch = epoch; }

        @Override public void close() {
            if (!closed.compareAndSet(false, true)) return;
            for (;;) {
                State observed = state.get();
                if (!(observed instanceof Active active) || active.epoch() != epoch || active.readers() <= 0) {
                    var problem = new IllegalStateException("CE read lease ownership was lost");
                    poison(problem); throw problem;
                }
                if (active.readers() > 1) {
                    if (state.compareAndSet(active, new Active(epoch, active.readers() - 1, active.admitting()))) return;
                    continue;
                }
                Closing closing = new Closing(epoch);
                if (!state.compareAndSet(active, closing)) continue;
                try { release(epoch.lease()); }
                finally {
                    State next = active.admitting() && failure.get() == null ? new Idle(epoch.binding()) : new Closed();
                    // A newer publication or invalidate() keeps priority over this final release.
                    state.compareAndSet(closing, next);
                }
                return;
            }
        }
    }
}
