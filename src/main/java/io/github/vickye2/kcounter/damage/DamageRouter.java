package io.github.vickye2.kcounter.damage;

import io.github.vickye2.kcounter.player.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.UUID;

import static io.github.vickye2.kcounter.damage.DamageTicketGenerator.listerFromSource;

public final class DamageRouter {

    public static final DamageClassifier CLASSIFIER =
            new DamageClassifier();

    private static final DamagePolicy POLICY =
            new DamagePolicy();

    public static final DamageTracker TRACKER =
            DamageTracker.INSTANCE;
    private static final Logger LOGGER = LogManager.getLogger();

    private DamageRouter() {}

    public static boolean route(
            Player victim,
            DamageSource source,
            float originalDamage,
            HitboxEntity.Region... regions
    ) {
        if (victim == null || source == null) {
            return false;
        }

        if (victim.level().isClientSide) {
            return false;
        }

        // Never route an already-delegated operation again.
        if (source instanceof DelegatedHitboxDamageSource) {
            return false;
        }

        // 1. Classify the original damage.
        var plan = CLASSIFIER.classify(
                victim,
                source,
                regions
        );

        // 2. Apply damage policies.
        var decision = POLICY.evaluate(
                victim,
                source,
                originalDamage,
                plan
        );

        // 3. Determine attacker identity.
        UUID attacker = CLASSIFIER.resolveAttacker(source, victim);

        // 4. Create exactly one ticket for this operation.
        DamageTicket ticket = new DamageTicket(
                DamageTicketGenerator.toDeterministicUuid(source),
                victim.getUUID(),
                attacker,
                CLASSIFIER.attackerName(source),
                CLASSIFIER.attackerType(source),
                CLASSIFIER.attackerIsPlayer(source),
                CLASSIFIER.getDamageType(source),
                originalDamage,
                decision.finalDamage(),
                listerFromSource(source),
                victim.level().getGameTime(),
                plan.regions().toArray(
                        HitboxEntity.Region[]::new
                )
        );

        // 5. Register the pending ticket.
        if (!TRACKER.begin(ticket)) return false;

        // 6. Damage policy can reject the operation.
        if (!decision.allowed()) {
            TRACKER.finish(
                    ticket,
                    DamageTicket.DamageState.CANCELLED
            );

            return false;
        }

        // 7. Apply damage through the delegated path.
        boolean accepted = victim.hurt(
                DelegatedHitboxDamageSource.createFrom(source, ticket),
                ticket.getFinalDamage()
        );

        // A lethal event may already have finalized this ticket.
        if (ticket.isPending()) {
            TRACKER.finish(
                    ticket,
                    accepted
                            ? DamageTicket.DamageState.APPLIED
                            : DamageTicket.DamageState.REJECTED
            );
        }

        return accepted;
    }

    public static boolean route(
            Player victim,
            DamageSource source,
            float originalDamage,
            DamageClassifier.DamagePlan plan
    ) {
        if (victim == null || source == null) {
            return false;
        }

        if (victim.level().isClientSide) {
            return false;
        }

        // Never route an already-delegated operation again.
        if (source instanceof DelegatedHitboxDamageSource) {
            return false;
        }

        // 2. Apply damage policies.
        var decision = POLICY.evaluate(
                victim,
                source,
                originalDamage,
                plan
        );

        LOGGER.debug("[DamageRouter] Evaluated policy {}", decision);

        // 3. Determine attacker identity.
        UUID attacker = CLASSIFIER.resolveAttacker(source, victim);

        // 4. Create exactly one ticket for this operation.
        DamageTicket ticket = new DamageTicket(
                DamageTicketGenerator.toDeterministicUuid(source),
                victim.getUUID(),
                attacker,
                CLASSIFIER.attackerName(source),
                CLASSIFIER.attackerType(source),
                CLASSIFIER.attackerIsPlayer(source),
                CLASSIFIER.getDamageType(source),
                originalDamage,
                decision.finalDamage(),
                listerFromSource(source),
                victim.level().getGameTime(),
                plan.regions().toArray(
                        HitboxEntity.Region[]::new
                )
        );

        LOGGER.debug("[DamageRouter] Created Ticket -- {}", attacker);

        // 5. Register the pending ticket.
        if (!TRACKER.begin(ticket)) {
            LOGGER.debug("[DamageRouter] Ticket evaluation fell through");
            return false;
        }

        // 6. Damage policy can reject the operation.
        if (!decision.allowed()) {
            LOGGER.debug("[DamageRouter] Policy evaluation fell through");

            TRACKER.finish(
                    ticket,
                    DamageTicket.DamageState.CANCELLED
            );

            return false;
        }

        // 7. Apply damage through the delegated path.
        boolean accepted = victim.hurt(
                DelegatedHitboxDamageSource.createFrom(source, ticket),
                ticket.getFinalDamage()
        );

        LOGGER.debug("[DamageRouter] Application of damage to player resulted in {}", accepted);

        // A lethal event may already have finalized this ticket.
        if (ticket.isPending()) {
            LOGGER.debug("[DamageRouter] Finalized ticket");
            TRACKER.finish(
                    ticket,
                    accepted
                            ? DamageTicket.DamageState.APPLIED
                            : DamageTicket.DamageState.REJECTED
            );
        }

        return accepted;
    }
}
