package com.machinera.mhera.world;

import com.machinera.mhera.api.crop.minecraft.CropAccess.Action;
import com.machinera.mhera.crop.CropMilestone;
import com.machinera.mhera.industrial.WorkshopBlock;
import com.machinera.mhera.industrial.WorkshopPlatform;
import com.machinera.mhera.progress.IndustrialProgress;
import com.machinera.mhera.wrench.WrenchUse;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;

final class WorldInteractions {
    private WorldInteractions() {}

    static boolean block(
            Level level, Player player, InteractionHand hand, BlockPos pos, Direction face) {
        var stack = player.getItemInHand(hand);
        var state = level.getBlockState(pos);
        if (WorkshopBlock.isKilnPort(state))
            return !stack.isEmpty() && !(stack.getItem() instanceof BlockItem);
        String item = WorldNative.itemId(stack);
        String path = WorldNative.blockId(state.getBlock());
        if (!level.mayInteract(player, pos) || !player.mayBuild()) return false;
        boolean server = level instanceof ServerLevel;
        if (MachineAutomation.selectSide(level, player, stack, face)) return true;

        if (FoamEquip.interact(level, player, hand, item, pos, face)) return true;
        if (state.getBlock() instanceof WorldBlocks.WetFoam foam && isSand(stack)) {
            if (level instanceof ServerLevel world
                    && foam.harden(world, pos, state)
                    && !player.isCreative()) stack.shrink(1);
            return true;
        }
        if (state.hasProperty(FoamCasing.HARDENED)
                && !state.getValue(FoamCasing.HARDENED)
                && isSand(stack)) {
            if (server
                    && level.setBlockAndUpdate(pos, state.setValue(FoamCasing.HARDENED, true))
                    && !player.isCreative()) stack.shrink(1);
            return true;
        }
        if (item.equals("mhera:water_sheet") || item.equals("mhera:lava_sheet"))
            return ObscuredWall.applySheet(
                    level, pos, player, stack, state, item.equals("mhera:lava_sheet"));
        if (item.equals("mhera:obscurator"))
            return ObscuredWall.use(level, pos, player, stack, state);
        if (item.equals("mhera:insulation_tape")) return insulate(level, pos, face, player, stack);
        if (item.equals("mhera:painter")) return WorldNative.paintCable(level, pos, state, 0);
        if (item.startsWith("mhera:") && item.endsWith("_painter")) {
            String dye = item.substring("mhera:".length(), item.length() - "_painter".length());
            int color = CableColors.dye(dye);
            if (color < 0) return false;
            boolean painted = WorldNative.paintCable(level, pos, state, color);
            if (!painted && state.getBlock() instanceof PaintableTarget target) {
                painted = target.paint(level, pos, state, face, player, color);
            }
            if (!painted && level.getBlockEntity(pos) instanceof PaintableTarget target) {
                painted = target.paint(level, pos, state, face, player, color);
            }
            if (!painted
                    && (state.getBlock() instanceof WorldBlocks.PaintedWall
                            || state.getBlock() instanceof ObscuredWall)) {
                var wall = WorldNative.block("mhera:" + dye + "_wall");
                painted =
                        !state.is(wall)
                                && (!server
                                        || level.setBlockAndUpdate(pos, wall.defaultBlockState()));
            }
            if (painted && server && !player.isCreative()) {
                WorldNative.damage(stack, 1, player, hand);
                if (stack.isEmpty())
                    player.setItemInHand(hand, new ItemStack(WorldNative.item("mhera:painter")));
            }
            return painted;
        }
        if (state.getBlock() instanceof WorldBlocks.Scaffold && item.equals("mhera:iron_fence")) {
            if (path.startsWith("mhera:reinforced_")) return false;
            var reinforced =
                    WorldNative.block("mhera:reinforced_" + path.substring("mhera:".length()));
            if (server
                    && level.setBlockAndUpdate(
                            pos, WorldNative.copySharedState(state, reinforced.defaultBlockState()))
                    && !player.isCreative()) stack.shrink(1);
            return true;
        }
        if (CropFrames.use(level, player, hand, pos, face)) return true;
        if (state.getBlock() instanceof CropBlock) {
            return useCrop(level, player, hand, pos, item, stack);
        }
        if (hand == InteractionHand.MAIN_HAND && state.getBlock() instanceof WorldMachineBlock) {
            if (WrenchUse.hand(player) != null) return false;
            if (server && level.getBlockEntity(pos) instanceof WorldMachine machine) {
                if (player.mayUseItemAt(pos, face, stack)
                        && machine.exchangeHeldFluid(player, hand, face)) return true;
                machine.interact(player, face);
            }
            return true;
        }
        return false;
    }

    private static boolean insulate(
            Level level, BlockPos start, Direction face, Player player, ItemStack tape) {
        Direction along = face.getOpposite();
        if (face.getAxis().isVertical() && !player.isShiftKeyDown()) along = player.getDirection();
        int count = 0;
        for (; count < 16 && !tape.isEmpty(); count++) {
            BlockPos pos = start.relative(along, count);
            if (!level.hasChunkAt(pos)
                    || !level.mayInteract(player, pos)
                    || !player.mayUseItemAt(pos, face, tape)) break;
            var state = level.getBlockState(pos);
            String id = WorldNative.blockId(state.getBlock());
            if (!id.startsWith("mhera:")
                    || !com.machinera.mhera.industrial.CableShock.isBare(id.substring(6))) break;
            if (!(level instanceof ServerLevel)) return true;
            var block = WorldNative.block("mhera:insulated_" + id.substring(6));
            if (block == null
                    || !level.setBlockAndUpdate(
                            pos, WorldNative.copySharedState(state, block.defaultBlockState())))
                break;
            if (!player.isCreative()) tape.shrink(1);
        }
        return count > 0;
    }

    private static boolean useCrop(
            Level level,
            Player player,
            InteractionHand hand,
            BlockPos pos,
            String item,
            ItemStack stack) {
        if (item.equals("cvera:pollination_brush") || item.equals("cvera:silk_brush")) return false;
        boolean pick = hand == InteractionHand.MAIN_HAND && stack.isEmpty();
        boolean analyze = item.equals("mhera:cropnalyzer");
        if (stack.isEmpty() && !pick) return false;
        if (!(level instanceof ServerLevel world)) {
            // A remote client has the display catalog only. Suppress local item use on a plot.
            return true;
        }
        if (!(world.getBlockEntity(pos) instanceof CropPlot plot)) return false;
        if (!plot.available()) {
            CropActions.missing(player, plot.unavailableId());
            return true;
        }
        plot.claim(player);
        if (analyze) {
            CropActions.inspectPlant(world, plot, player, stack);
            return true;
        }
        if (stack.is(Items.BLAZE_POWDER) && plot.crossed() && plot.species() == null) {
            var dose = CropActions.prepare(world, plot, Action.CARE, stack, player, hand);
            if (dose != null && dose.commit()) {
                plot.breeder = player.getUUID().toString();
                plot.setChanged();
            }
            BreedingJournal.inspect(world, plot, player);
            return true;
        }
        if (stack.is(Items.SHEARS) && plot.species() != null && !plot.species().weed()) {
            boolean lift = player.isShiftKeyDown();
            String species = plot.speciesId();
            var saving = CropActions.saveSeed(world, plot, lift, false);
            if (saving != null && saving.commit()) {
                for (var bag : saving.outputs())
                    if (!player.getInventory().add(bag)) player.drop(bag, false);
                if (!player.isCreative()) WorldNative.damage(stack, 1, player, hand);
                IndustrialProgress.crops(player, CropMilestone.saved(species, lift));
            }
            return true;
        }
        if (pick
                && plot.speciesId().equals("mhera:corium")
                && plot.form() == 2
                && !plot.oldHarvest
                && plot.age() == 2
                && new CropSite(world, plot).height() > 0) {
            var context = plot.context(world);
            if (com.machinera.mhera.api.crop.CropEngine.action(
                                    context, "peel", item, java.util.Map.of())
                            .allowed()
                    && plot.setStage(world, 1)) {
                plot.harvested();
                Block.popResource(level, pos, new ItemStack(Items.LEATHER));
                com.machinera.mhera.api.crop.CropEngine.committed(context, "peel");
            }
            return true;
        }
        if ((item.equals("mhera:treetap") || item.equals("mhera:electric_treetap"))
                && plot.speciesId().equals("mhera:sticky_reed")
                && plot.form() == 2
                && plot.ripe()
                && !plot.oldHarvest) {
            boolean electric = item.equals("mhera:electric_treetap");
            if (!player.isCreative() && electric && !WorldNative.spend(stack, 200)) return true;
            if (plot.setStage(world, plot.species().maxAge() - 1)) {
                plot.harvested();
                Block.popResource(
                        level,
                        pos,
                        new ItemStack(
                                WorldNative.item("mhera:resin"),
                                1 + plot.genes.integer("mhera:gain", 1) / 10));
                if (!electric && !player.isCreative()) WorldNative.damage(stack, 1, player, hand);
            }
            return true;
        }
        Action action;
        if (pick) {
            action =
                    plot.species() != null && plot.species().weed()
                            ? Action.CLEAR_WEED
                            : Action.HARVEST;
        } else if (plot.speciesId().isEmpty()
                && (stack.getItem() instanceof CropSeed
                        || CropData.catalog()
                                        .bySeed(item, tag -> WorkshopPlatform.tagged(stack, tag))
                                != null)) {
            if (stack.getItem() instanceof CropSeed) {
                var seed = CropSeed.read(stack);
                if (seed == null) return true;
                if (!seed.available()) {
                    CropActions.missing(player, seed.speciesId());
                    return true;
                }
            }
            action = Action.PLANT;
        } else if (CropCare.supply(stack)) {
            action = Action.CARE;
        } else {
            return false;
        }
        var plan = CropActions.prepare(world, plot, action, stack, player, hand);
        if (plan != null) {
            var outputs = plan.outputs();
            // A successful pick clears the reserves and the old-harvest flag.
            int reserves = plot.reserves;
            boolean legacy = plot.oldHarvest;
            boolean committed =
                    plan.commit(
                            () -> {
                                for (var product : outputs) {
                                    if (pick) Block.popResource(level, pos, product);
                                    else if (!player.isCreative()) {
                                        if (player.getItemInHand(hand).isEmpty())
                                            player.setItemInHand(hand, product);
                                        else if (!player.getInventory().add(product))
                                            player.drop(product, false);
                                    }
                                }
                            });
            if (committed && pick && action == Action.HARVEST && !outputs.isEmpty()) {
                var first = outputs.get(0);
                IndustrialProgress.crops(
                        player,
                        CropMilestone.picked(
                                plot.speciesId(),
                                plot.form(),
                                legacy,
                                reserves,
                                WorldNative.itemId(first),
                                first.getCount()));
            }
        }
        return true;
    }

    static boolean item(Level level, Player player, InteractionHand hand) {
        var tool = player.getItemInHand(hand);
        var other =
                player.getItemInHand(
                        hand == InteractionHand.MAIN_HAND
                                ? InteractionHand.OFF_HAND
                                : InteractionHand.MAIN_HAND);
        if (MachineAutomation.filter(level, player, tool, other)) return true;
        boolean server = level instanceof ServerLevel;
        String item = WorldNative.itemId(tool);
        if (FoamEquip.interact(level, player, hand, item, null, null)) return true;
        if (item.equals("mhera:cropnalyzer")) {
            var opposite =
                    hand == InteractionHand.MAIN_HAND
                            ? InteractionHand.OFF_HAND
                            : InteractionHand.MAIN_HAND;
            var held = player.getItemInHand(opposite);
            var bag = CropSeed.read(held);
            if (bag == null) {
                if (server && player.isShiftKeyDown()) BreedingJournal.open(player);
                else if (server) AnalyzerMenu.open(player, hand);
                return true;
            }
            if (server) {
                var single = CropActions.scanBag(player, tool, held, ItemStack.EMPTY);
                if (!single.isEmpty()) {
                    if (held.isEmpty()) player.setItemInHand(opposite, single);
                    else if (!player.getInventory().add(single)) player.drop(single, false);
                }
            }
            return true;
        }
        if (item.equals("mhera:scanner") || item.equals("mhera:advanced_scanner")) {
            if (level instanceof ServerLevel world)
                scanOre(world, player, tool, item.equals("mhera:advanced_scanner"));
            return true;
        }
        return false;
    }

    static net.minecraft.world.level.block.state.BlockState stripped(
            net.minecraft.world.level.block.state.BlockState old) {
        String candidate =
                switch (WorldNative.blockId(old.getBlock())) {
                    case "mhera:rubber_log" -> "mhera:stripped_rubber_log";
                    case "mhera:rubber_wood" -> "mhera:stripped_rubber_wood";
                    default -> null;
                };
        if (candidate == null) return null;
        return WorldNative.block(candidate)
                .defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS, old.getValue(RotatedPillarBlock.AXIS));
    }

    private static void scanOre(
            ServerLevel world, Player player, ItemStack tool, boolean advanced) {
        if (!player.isCreative() && !WorldNative.spend(tool, advanced ? 1_000 : 200)) {
            WorldNative.reply(player, Component.translatable("mhera.world.empty_charge"));
            return;
        }
        int radius = advanced ? 6 : 3;
        var origin = player.blockPosition();
        var ores = new java.util.HashMap<Block, Integer>();
        for (var pos :
                BlockPos.betweenClosed(
                        origin.offset(-radius, -radius, -radius),
                        origin.offset(radius, radius, radius))) {
            if (!world.hasChunkAt(pos)) continue;
            var state = world.getBlockState(pos);
            if (Mining.ore(state)) ores.merge(state.getBlock(), 1, Integer::sum);
        }
        ScannerMenu.open(player, advanced, ores);
    }

    private static boolean isSand(ItemStack stack) {
        return stack.is(Items.SAND)
                || stack.is(ItemTags.SAND)
                || WorkshopPlatform.tagged(stack, "c:sands");
    }
}
