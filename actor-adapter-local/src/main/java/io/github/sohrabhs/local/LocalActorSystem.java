package io.github.sohrabhs.local;

import io.github.sohrabhs.actor.core.actor.*;
import io.github.sohrabhs.actor.core.persistence.EventStore;
import io.github.sohrabhs.actor.core.persistence.SnapshotStore;
import io.github.sohrabhs.actor.core.shard.ShardRegion;
import io.github.sohrabhs.actor.core.system.ActorSystem;
import io.github.sohrabhs.actor.core.system.ActorSystemConfig;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;

/**
 * Local actor system implementation.
 * Suitable for Android, testing, and single-JVM deployments.
 */
public final class LocalActorSystem implements ActorSystem {

    private final ActorSystemConfig config;
    private final ExecutorService executor;
    private final ConcurrentHashMap<String, ActorRef<?>> topLevelActors = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ShardRegion<?>> shardRegions = new ConcurrentHashMap<>();

    private final ActorLogger logger;

    public LocalActorSystem(ActorSystemConfig config, ExecutorService executor) {
        this(config, executor, ActorLogger.CONSOLE);
    }

    public LocalActorSystem(ActorSystemConfig config, ExecutorService executor, ActorLogger logger) {
        this.logger = java.util.Objects.requireNonNull(logger);
        this.config = config;
        this.executor = executor;
    }

    @Override
    public <C> ActorRef<C> spawn(BehaviorFactory<C> factory, String name) {
        return spawn(factory, name, config.defaultSupervision());
    }

    @Override
    public <C> ActorRef<C> spawn(BehaviorFactory<C> factory, String name, SupervisionDecider decider) {
        ActorPath path = ActorPath.root().child(name);

        InMemoryMailbox<C> mailbox = new InMemoryMailbox<>(executor, config.defaultMailboxCapacity(), logger, path.toStringPath());
        LocalActorRef<C> ref = new LocalActorRef<>(path, null, mailbox);

        LocalActorContext<C> context = new LocalActorContext<>(
            ref, path, null, executor, decider, config.defaultMailboxCapacity(), logger
        );

        Behavior<C> behavior = factory.create(context);
        LocalActorCell<C> cell = new LocalActorCell<>(ref, context, behavior, decider);

        mailbox.start(cell::processMessage);
        topLevelActors.put(name, ref);

        return ref;
    }

    @Override
    public <C, E, S> ShardRegion<C> initShardRegion(
            String typeName,
            PersistentBehaviorFactory<C, E, S> behaviorFactory,
            EventStore<E> eventStore,
            SnapshotStore<S> snapshotStore) {

        LocalShardRegion<C, E, S> region = new LocalShardRegion<>(
            typeName, behaviorFactory, eventStore, snapshotStore,
            executor, config.defaultSupervision(), config.defaultMailboxCapacity(), logger
        );

        shardRegions.put(typeName, region);
        return region;
    }

    @Override
    public String name() {
        return config.systemName();
    }

    @Override
    public void terminate() {
        topLevelActors.values().forEach(ref -> {
            if (ref instanceof LocalActorRef) {
                ((LocalActorRef<?>) ref).mailbox().stop();
            }
        });
        executor.shutdown();
    }
}
