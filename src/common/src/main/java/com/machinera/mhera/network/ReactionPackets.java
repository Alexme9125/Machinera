package com.machinera.mhera.network;

import com.machinera.mhera.content.ChemicalReactionRecipe;
import com.machinera.mhera.content.ChemicalReactionRecipe.FluidAmount;
import com.machinera.mhera.content.ChemicalReactionRecipe.ItemIngredient;
import com.machinera.mhera.content.ChemicalReactionRecipe.ItemOutput;
import com.machinera.mhera.content.HeatTier;
import com.machinera.mhera.platform.NetworkFacade;
import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Pattern;

/** Ordered reaction display snapshots and identity-based menu requests. */
public final class ReactionPackets {
    private ReactionPackets() {}

    private static final int CHUNK_SIZE = 24 * 1024;
    private static final int MAX_CHUNKS = 128;
    private static final int MAX_ENTRIES = 8192;
    private static final int MAX_STRING = 512;
    private static final Pattern KEY = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Pattern MOD = Pattern.compile("[a-z0-9_.-]+");

    /** One ordered, bounded part of a complete server projection. */
    public record Fragment(long revision, int index, int total, byte[] body) {
        public Fragment {
            if (total < 1
                    || total > MAX_CHUNKS
                    || index < 0
                    || index >= total
                    || body.length < 1
                    || body.length > CHUNK_SIZE
                    || index + 1 < total && body.length != CHUNK_SIZE) throw bad();
            body = body.clone();
        }

        @Override
        public byte[] body() {
            return body.clone();
        }
    }

    /** An empty key means an explicit release of the selected or suspended recipe. */
    public record Choice(long revision, int container, int lane, String key) {
        public Choice {
            if (container < 0 || lane < 0 || lane > 1 || key == null) throw bad();
            if (!key.isEmpty()) checkKey(key);
        }
    }

    /** Server to client only. Each complete chunk fits on Forge and NeoForge. */
    public static final NetworkFacade.MessageType<Fragment> CATALOG =
            new NetworkFacade.MessageType<>(
                    "mhera:reaction_catalog",
                    new NetworkFacade.Codec<>() {
                        @Override
                        public byte[] encode(Fragment f) {
                            return ByteBuffer.allocate(10 + f.body.length)
                                    .putLong(f.revision)
                                    .put((byte) f.index)
                                    .put((byte) f.total)
                                    .put(f.body)
                                    .array();
                        }

                        @Override
                        public Fragment decode(ByteBuffer b) {
                            if (b.remaining() < 11 || b.remaining() > CHUNK_SIZE + 10) throw bad();
                            long revision = b.getLong();
                            int index = b.get() & 255, total = b.get() & 255;
                            byte[] body = new byte[b.remaining()];
                            b.get(body);
                            return new Fragment(revision, index, total, body);
                        }
                    },
                    CHUNK_SIZE + 10,
                    NetworkFacade.Direction.SERVER_TO_CLIENT);

    /** Client to server only. The connection supplies the player, never the message. */
    public static final NetworkFacade.MessageType<Choice> SELECT =
            new NetworkFacade.MessageType<>(
                    "mhera:reaction_choice",
                    new NetworkFacade.Codec<>() {
                        @Override
                        public byte[] encode(Choice c) {
                            ByteBuffer b = ByteBuffer.allocate(15 + c.key.length());
                            b.putLong(c.revision).putInt(c.container).put((byte) c.lane);
                            put(b, c.key);
                            return b.array();
                        }

                        @Override
                        public Choice decode(ByteBuffer b) {
                            if (b.remaining() < 15) throw bad();
                            Choice c = new Choice(b.getLong(), b.getInt(), b.get() & 255, get(b));
                            if (b.hasRemaining()) throw bad();
                            return c;
                        }
                    },
                    MAX_STRING + 15,
                    NetworkFacade.Direction.CLIENT_TO_SERVER);

    /** Builds a complete set before sending the first packet. Reject over-budget catalogs. */
    public static List<byte[]> encode(long revision, List<ChemicalReactionRecipe> recipes) {
        if (recipes.size() > MAX_ENTRIES) throw bad();
        int size = Math.min(MAX_CHUNKS * CHUNK_SIZE, Math.max(CHUNK_SIZE, recipes.size() * 512));
        ByteBuffer b;
        for (; ; ) {
            try {
                b = ByteBuffer.allocate(size);
                b.putInt(recipes.size());
                for (var recipe : recipes) write(b, recipe);
                break;
            } catch (BufferOverflowException e) {
                if (size >= MAX_CHUNKS * CHUNK_SIZE) throw bad();
                size = Math.min(MAX_CHUNKS * CHUNK_SIZE, size * 2);
            }
        }
        b.flip();
        int count = (b.remaining() + CHUNK_SIZE - 1) / CHUNK_SIZE;
        var frames = new ArrayList<byte[]>(count);
        for (int i = 0; i < count; i++) {
            byte[] part = new byte[Math.min(CHUNK_SIZE, b.remaining())];
            b.get(part);
            frames.add(CATALOG.codec().encode(new Fragment(revision, i, count, part)));
        }
        return List.copyOf(frames);
    }

    /** Buffers only one revision and exposes no partial rows. Play traffic is ordered. */
    public static final class Receiver {
        private ByteBuffer buffer;
        private int next, total;
        private long revision;

        /** Drops any incomplete previous connection or revision. */
        public void reset() {
            buffer = null;
            next = total = 0;
        }

        /** Returns null until the complete projection is available. */
        public List<ChemicalReactionRecipe> receive(Fragment f) {
            if (f.index == 0) {
                reset();
                revision = f.revision;
                total = f.total;
                buffer = ByteBuffer.allocate(total * CHUNK_SIZE);
            }
            if (buffer == null || f.revision != revision || f.index != next || f.total != total) {
                reset();
                throw bad();
            }
            buffer.put(f.body);
            if (++next != total) return null;
            var data = buffer.flip();
            reset();
            try {
                int n = data.getInt();
                if (n < 0 || n > MAX_ENTRIES || n > data.remaining() / 16) throw bad();
                var seen = new HashSet<String>();
                var rows = new ArrayList<ChemicalReactionRecipe>(n);
                for (int i = 0; i < n; i++) {
                    var row = read(data);
                    if (!seen.add(row.id())) throw bad();
                    rows.add(row);
                }
                if (data.hasRemaining()) throw bad();
                return List.copyOf(rows);
            } catch (BufferUnderflowException malformed) {
                throw bad();
            }
        }
    }

    private static void write(ByteBuffer b, ChemicalReactionRecipe r) {
        put(b, checkKey(r.id()));
        b.putInt(r.duration()).putInt(r.energyPerTick()).put((byte) r.heatTier().level());
        b.put((byte) r.fluidInputs().size());
        for (var f : r.fluidInputs()) {
            put(b, checkKey(f.fluidId()));
            b.putInt(f.amountMb());
        }
        b.put((byte) r.itemInputs().size());
        for (var i : r.itemInputs()) {
            checkKey(i.isTag() ? i.tagName() : i.idOrTag());
            put(b, i.idOrTag());
            b.putInt(i.count());
        }
        b.put((byte) r.fluidOutputs().size());
        for (var f : r.fluidOutputs()) {
            put(b, checkKey(f.fluidId()));
            b.putInt(f.amountMb());
        }
        b.put((byte) r.itemOutputs().size());
        for (var i : r.itemOutputs()) {
            put(b, checkKey(i.itemId()));
            b.putInt(i.count());
        }
        if (r.requiredMods().size() > 64) throw bad();
        b.put((byte) r.requiredMods().size());
        for (String mod : r.requiredMods()) {
            if (!MOD.matcher(mod).matches()) throw bad();
            put(b, mod);
        }
    }

    private static ChemicalReactionRecipe read(ByteBuffer b) {
        String id = checkKey(get(b));
        int ticks = b.getInt(), fe = b.getInt();
        HeatTier tier = HeatTier.byLevel(count(b, 3));
        var input = fluids(b);
        var items = new ArrayList<ItemIngredient>();
        for (int n = count(b, 6); n > 0; n--) {
            String ref = get(b);
            checkKey(ref.startsWith("#") ? ref.substring(1) : ref);
            items.add(new ItemIngredient(ref, b.getInt()));
        }
        var output = fluids(b);
        var products = new ArrayList<ItemOutput>();
        for (int n = count(b, 6); n > 0; n--)
            products.add(new ItemOutput(checkKey(get(b)), b.getInt()));
        var mods = new ArrayList<String>();
        for (int n = count(b, 64); n > 0; n--) {
            String mod = get(b);
            if (!MOD.matcher(mod).matches()) throw bad();
            mods.add(mod);
        }
        return new ChemicalReactionRecipe(
                id, input, items, output, products, ticks, fe, mods, tier);
    }

    private static List<FluidAmount> fluids(ByteBuffer b) {
        var result = new ArrayList<FluidAmount>();
        for (int n = count(b, 3); n > 0; n--)
            result.add(new FluidAmount(checkKey(get(b)), b.getInt()));
        return result;
    }

    private static int count(ByteBuffer b, int limit) {
        int count = b.get() & 255;
        if (count > limit) throw bad();
        return count;
    }

    private static String checkKey(String id) {
        if (id.length() > MAX_STRING || !KEY.matcher(id).matches()) throw bad();
        return id;
    }

    private static void put(ByteBuffer b, String text) {
        if (text.length() > MAX_STRING) throw bad();
        b.putShort((short) text.length()).put(text.getBytes(StandardCharsets.US_ASCII));
    }

    private static String get(ByteBuffer b) {
        int n = b.getShort() & 65535;
        if (n > MAX_STRING || b.remaining() < n) throw bad();
        byte[] text = new byte[n];
        b.get(text);
        return new String(text, StandardCharsets.US_ASCII);
    }

    private static IllegalArgumentException bad() {
        return new IllegalArgumentException("Invalid or oversized Machinera reaction packet");
    }
}
