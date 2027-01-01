package io.github.sohrabhs.local;

import io.github.sohrabhs.actor.core.actor.*;

/**
 * The runtime cell for a local actor. Holds the current behavior and processes messages.
 *
 * DESIGN REASONING:
 * In Akka, each actor has an ActorCell that manages:
 * - Current behavior
 * - Mailbox processing
 * - Supervision
 * - Behavior switching
 *
 * We mirror this. The cell receives messages from the mailbox and delegates to the behavior.
 * If the behavior returns a new behavior, we switch. If it returns stopped, we stop.
 */
final class LocalActorCell<C> {

    private final LocalActorRef<C> self;
    private final ActorContext<C> context;
    private volatile Behavior<C> currentBehavior;
    private final SupervisionDecider supervisionDecider;

    LocalActorCell(
            LocalActorRef<C> self,
            ActorContext<C> context,
            Behavior<C> initialBehavior,
            SupervisionDecider supervisionDecider) {
        this.self = self;
        this.context = context;
        this.currentBehavior = initialBehavior;
        this.supervisionDecider = supervisionDecider;
    }

    /**
     * Called by the mailbox for each message. Guaranteed single-threaded by mailbox.
     */
    void processMessage(C message) {
        try {
            Behavior<C> next = currentBehavior.onMessage(context, message);

            if (Behaviors.isStopped(next)) {
                self.mailbox().stop();
                return;
            }

            if (!Behaviors.isSame(next)) {
                currentBehavior = next;
            }
        } catch (Exception e) {
            handleFailure(e, message);
        }
    }

    private void handleFailure(Exception e, C message) {
        SupervisionStrategy strategy = supervisionDecider.decide(e);
        if (context instanceof LocalActorContext<?> local) local.failure(strategy, e);
        else context.log("Supervision %s after %s", strategy, e.getClass().getName());
        switch (strategy) {
            case RESTART:
                // In a real restart, we'd re-run the behavior factory.
                // For simplicity in local adapter, we keep current behavior.
                break;
            case STOP:
                self.mailbox().stop();
                break;
            case RESUME:
                break;
            case ESCALATE:
                throw new RuntimeException("Escalated from actor " + self.path(), e);
        }
    }
}