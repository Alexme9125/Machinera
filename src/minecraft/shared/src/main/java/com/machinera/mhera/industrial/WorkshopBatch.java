package com.machinera.mhera.industrial;

import com.machinera.mhera.content.BatchMigration;
import com.machinera.mhera.content.BatchMigration.State;
import com.machinera.mhera.content.IndustrialRecipeOverrides;
import java.util.TreeMap;

/** Reconciles a workshop's uncommitted solid feed and metered gas before any new heat draw. */
final class WorkshopBatch {
    long signature;
    int gasSpent;
    State reason = State.READY;
    private WorkshopRecipes.Recipe last;
    private long lastStamp;

    static String baseKey(String key) {
        int vessel = key.indexOf("/container/");
        return vessel < 0 ? key : key.substring(0, vessel);
    }

    boolean enabled(WorkshopNode node) {
        if (!IndustrialRecipeOverrides.active()) return false;
        return switch (node.kind) {
            case CENTRIFUGE, BLAST_FURNACE, ORE_WASHER, ALLOY_FURNACE, BLOCK_CUTTER, METAL_FORMER ->
                    true;
            case CANNER -> node.mode == 3 || node.mode == 0;
            default -> false;
        };
    }

    private static WorkshopRecipes.Recipe find(WorkshopNode node, String key, boolean original) {
        String group = node.kind.recipes(node.mode);
        var rows =
                original ? WorkshopRecipes.builtinForType(group) : WorkshopRecipes.forType(group);
        for (var row : rows) if (row.id().equals(key)) return row;
        return null;
    }

    private static long identity(WorkshopRecipes.Recipe row) {
        return BatchMigration.stamp(
                row.inputs() + "|" + row.outputs() + "|" + new TreeMap<>(row.requirements()));
    }

    private boolean waitFor(WorkshopNode node, State reason) {
        if (this.reason != reason) {
            this.reason = reason;
            node.setChanged();
        }
        return false;
    }

    boolean before(WorkshopNode node) {
        if (!enabled(node)) return true;
        if (reason.held()) return false;
        if (node.progress == 0) return true;
        String id = baseKey(node.lastRecipe);
        if (id.isEmpty()) return waitFor(node, State.UNKNOWN);
        var original = signature == 0 ? find(node, id, true) : null;
        if (node.kind == WorkshopKind.BLAST_FURNACE && gasSpent == 0 && original != null) {
            gasSpent =
                    (int)
                            Math.min(
                                    Integer.MAX_VALUE,
                                    (long) node.progress * original.value("fluid"));
            node.setChanged();
        }
        if (IndustrialRecipeOverrides.retired(id)) return waitFor(node, State.RETIRED);
        var current = find(node, id, false);
        if (current == null) {
            if (node.kind == WorkshopKind.CANNER && id.startsWith("canner_bottle/food/"))
                return true;
            return waitFor(node, State.RETIRED);
        }
        if (node.kind == WorkshopKind.BLAST_FURNACE) {
            var charge = node.inventory.getItem(0);
            int slot = WorkshopPlans.blastItemStart(current);
            if (!charge.isEmpty()
                    && (slot >= current.inputs().size()
                            || !WorkshopPlans.matches(charge, current.inputs().get(slot))))
                return waitFor(node, State.WRONG_INPUT);
            if (node.inlet.amount > 0
                    && !WorkshopThermal.matchesCanonical(
                            node.inlet.id, WorkshopPlans.blastGasId(current)))
                return waitFor(node, State.WRONG_INPUT);
        }
        if (signature == 0 && !IndustrialRecipeOverrides.changed(id)) {
            if (original == null || identity(original) != identity(current))
                return waitFor(node, State.UNKNOWN);
        }
        return true;
    }

    boolean validate(WorkshopNode node, WorkshopPlans.Job job, boolean space) {
        if (!enabled(node)) return true;
        if (job == null) {
            if (node.progress > 0) return waitFor(node, State.INPUT);
            reason = State.READY;
            return true;
        }
        String id = baseKey(job.key());
        if (node.progress > 0 && !node.lastRecipe.equals(job.key()))
            return waitFor(node, State.WRONG_INPUT);
        if (IndustrialRecipeOverrides.retired(id)) return waitFor(node, State.RETIRED);
        var current = find(node, id, false);
        if (current != null) {
            if (last != current) {
                last = current;
                lastStamp = identity(current);
            }
            if (node.progress > 0
                    && (signature == 0
                            ? IndustrialRecipeOverrides.changed(id)
                            : signature != lastStamp)) {
                // Previously debited gas and heat remain spent. No refund, no completed product.
                node.progress = 0;
                node.cycleDuration = 0;
                gasSpent = 0;
                node.setChanged();
            }
            signature = lastStamp;
        }
        if (!space) return waitFor(node, State.OUTPUT);
        if (job.product().amount() > 0
                && node.outlet.fill(job.product().id(), job.product().amount(), true)
                        != job.product().amount()) return waitFor(node, State.OUTPUT);
        if (job.gasPerTick().amount() > 0
                && !node.inlet.has(job.gasPerTick().id(), job.gasPerTick().amount()))
            return waitFor(node, State.INPUT);
        reason = State.READY;
        return true;
    }

    void release() {
        signature = 0;
        gasSpent = 0;
        reason = State.READY;
        last = null;
    }
}
