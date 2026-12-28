package com.machinera.mhera.industrial;

import com.machinera.mhera.content.ChemicalReactionRecipes;
import com.machinera.mhera.content.IndustrialRecipeOverrides;
import com.machinera.mhera.network.ReactionPackets;
import com.machinera.mhera.platform.NetworkFacade;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

/** Server-owned catalog for pool menus and recipe viewers. A local game shares the server table. */
public final class ReactionSync {
    private static final ReactionPackets.Receiver RECEIVER = new ReactionPackets.Receiver();
    private static NetworkFacade link;

    private ReactionSync() {}

    /** Verified connection identity supplied by the receiving loader. */
    public interface Endpoint extends NetworkFacade.Peer {
        /** Authenticated server-side menu owner, never a player id from the request. */
        ServerPlayer player();

        /** True only for the integrated server's local connection. */
        boolean local();
    }

    /** Declares bounded catalog fragments and menu requests before protocol registration closes. */
    public static void install(NetworkFacade network) {
        link = network;
        network.register(ReactionPackets.CATALOG);
        network.register(ReactionPackets.SELECT);
        network.bindReceiver(
                ReactionPackets.CATALOG,
                (fragment, peer) -> {
                    if (!(peer instanceof Endpoint endpoint) || endpoint.local()) return;
                    var complete = RECEIVER.receive(fragment);
                    if (complete == null) return;
                    if (ChemicalReactionRecipes.revision(complete) != fragment.revision())
                        throw new IllegalArgumentException("Inconsistent server reaction catalog");
                    ChemicalReactionRecipes.useRemote(complete);
                });
        network.bindReceiver(
                ReactionPackets.SELECT,
                (choice, peer) -> {
                    if (!(peer instanceof Endpoint endpoint)) return;
                    var player = endpoint.player();
                    if (player != null && player.containerMenu instanceof ChemicalPoolMenu menu)
                        menu.choose(player, choice);
                });
    }

    /** Encodes a coherent projection for an entire login or reload. */
    public static List<byte[]> frames() {
        if (!IndustrialRecipeOverrides.active()) return List.of();
        var recipes = ChemicalReactionRecipes.all();
        return ReactionPackets.encode(ChemicalReactionRecipes.revision(recipes), recipes);
    }

    /** Clears partial and completed remote state on disconnect. */
    public static void disconnected() {
        RECEIVER.reset();
        ChemicalReactionRecipes.clearRemote();
    }

    static void select(long revision, int container, int lane, String key) {
        link.sendToServer(
                ReactionPackets.SELECT, new ReactionPackets.Choice(revision, container, lane, key));
    }
}
