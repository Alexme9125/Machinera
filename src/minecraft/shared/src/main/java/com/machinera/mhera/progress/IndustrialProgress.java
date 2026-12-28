package com.machinera.mhera.progress;

import com.machinera.mhera.crop.CropMilestone;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Public hook for actions whose native outcome has already been confirmed by the server. */
public final class IndustrialProgress {
    private IndustrialProgress() {}

    /** Records a successful, paid powered-tool hit for its attacking player. */
    public static void poweredToolHit(ServerPlayer player, ItemStack tool) {
        if (player != null && tool != null && !tool.isEmpty()) {
            ProgressPlatform.poweredToolHit(player, tool);
        }
    }

    /** Native advancement progress persists individual criteria and awards each reward once. */
    public static void crops(Player player, List<CropMilestone> milestones) {
        if (!(player instanceof ServerPlayer server)) return;
        for (var milestone : milestones)
            ProgressPlatform.award(
                    server, "industry/crops/" + milestone.node(), milestone.criterion());
    }
}
