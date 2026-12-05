package cn.furina.crystalmultiplier.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Gives the five non-front faces of the machine a random crystal block texture taken from the
 * installed mods.
 *
 * <p>The textures are picked exactly once and written to
 * {@code config/crystal_multiplier_side_textures.json}; every later launch reads that file, so the
 * machine keeps the same five faces. The pick itself happens lazily, on the first
 * {@link #picks()} call from the model wrapper, because that is the point where the block atlas is
 * guaranteed to be stitched and sprite lookups work.</p>
 *
 * <p>Model replacement has to match the baked model keys by namespace + path: since 1.19 the baked
 * model map is keyed by {@code ModelResourceLocation} (model path + variant string), and
 * {@code ModelResourceLocation.equals} also compares the variant, so looking a model up with a plain
 * {@code ResourceLocation} silently returns nothing.</p>
 */
@Mod.EventBusSubscriber(modid = "crystal_multiplier", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class RandomSideTextures {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** The front face in model space; the blockstate rotates the whole model around it. */
    private static final Direction FRONT = Direction.NORTH;

    /**
     * Version of the saved choice. 1 = raw file scan, 2 = model textures stored as file paths (the
     * block atlas never resolves those, so every face fell back to the machine texture), 3 = sprite
     * names, 4 = sprite names picked lazily once the atlas is stitched. An older file is re-picked.
     */
    private static final int PICK_VERSION = 4;

    /** The five faces that get a random crystal texture, in a stable order. */
    private static final List<Direction> SIDES = List.of(Direction.UP, Direction.DOWN, Direction.EAST,
            Direction.WEST, Direction.SOUTH);

    private static final String MOD_ID = "crystal_multiplier";

    private static final String[] TIER_MODELS = {"crystal_multiplier", "crystal_multiplier_advanced",
            "crystal_multiplier_elite", "crystal_multiplier_ultimate"};

    /** Mods whose textures are never used as side faces. */
    private static final Set<String> SKIP_NAMESPACES = Set.of("minecraft", "crystal_multiplier", "mekanism");

    /** Resolved once, on first use (the atlas is stitched by then). */
    private static Map<Direction, ResourceLocation> cachedPicks;
    private static boolean picksResolved;

    private RandomSideTextures() {
    }

    @SubscribeEvent
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        try {
            applyBake(event);
        } catch (Throwable throwable) {
            // A failure here only costs the random side textures: never let it escape the event bus.
            LOGGER.error("crystal_multiplier: could not wrap the machine models for the random side textures", throwable);
        }
    }

    private static void applyBake(ModelEvent.ModifyBakingResult event) {
        // The baked map is keyed by ModelResourceLocation, not by a plain ResourceLocation, so a
        // direct get("crystal_multiplier:block/x") never matches. On 1.20.1 that class still extends
        // ResourceLocation, so keys can be read as one - but they must not be *cast* through the map
        // type, that inserts a checkcast the other loader does not satisfy (1.21.1 keys are records).
        Map<Object, BakedModel> models = (Map<Object, BakedModel>) (Map) event.getModels();
        List<Object> targets = new ArrayList<>();
        for (Object key : models.keySet()) {
            ResourceLocation id = modelPath(key);
            if (id == null || !MOD_ID.equals(id.getNamespace())) {
                continue;
            }
            // Baked block models are keyed by the block id (crystal_multiplier:crystal_multiplier,
            // #facing=north,active=false); item models use block/<name>. Accept both shapes.
            String path = id.getPath();
            String name = path.startsWith("block/") ? path.substring("block/".length()) : path;
            if (isTierModel(name)) {
                targets.add(key);
            }
        }
        if (targets.isEmpty()) {
            LOGGER.warn("crystal_multiplier: no machine model found to re-texture (looked for {} block models)",
                    MOD_ID + ":block/...");
            return;
        }
        for (Object key : targets) {
            BakedModel original = models.get(key);
            if (original != null) {
                models.put(key, new SidedModel(original));
            }
        }
        LOGGER.info("crystal_multiplier: wrapped {} machine model(s) for the random side textures", targets.size());
        cn.furina.crystalmultiplier.content.CrystalMultiplierDebug.resetClient("client model bake");
        cn.furina.crystalmultiplier.content.CrystalMultiplierDebug.section("dynamic side textures");
        cn.furina.crystalmultiplier.content.CrystalMultiplierDebug.value("wrapped models", targets.size());
        cn.furina.crystalmultiplier.content.CrystalMultiplierDebug.value("bake map size", models.size());
        cn.furina.crystalmultiplier.content.CrystalMultiplierDebug.flush();
        int shown = 0;
        for (Object key : models.keySet()) {
            String text = String.valueOf(key);
            if (text.contains(MOD_ID) && shown < 6) {
                cn.furina.crystalmultiplier.content.CrystalMultiplierDebug.line("- bake key: " + text
                        + " class=" + key.getClass().getSimpleName());
                shown++;
            }
        }
        // Resolve the pick here as well: the machine may never be rendered during a session (menu
        // preview, chunk culling), and then the lazy sprite path would never report anything.
        Map<Direction, ResourceLocation> resolved = picks();
        LOGGER.info("crystal_multiplier: side textures at bake: {}", resolved);
        cn.furina.crystalmultiplier.content.CrystalMultiplierDebug.section("side textures at bake");
        resolved.forEach((side, id) -> cn.furina.crystalmultiplier.content.CrystalMultiplierDebug.line(
                "- " + side.getSerializedName() + " = " + id));
        cn.furina.crystalmultiplier.content.CrystalMultiplierDebug.flush();
    }

    /** Reads the model path out of a baked model key (1.20.1: the key is already a ResourceLocation). */
    @Nullable
    private static ResourceLocation modelPath(Object key) {
        if (key instanceof ResourceLocation location) {
            return location;
        }
        // Defensive fallback for a key type that is not a ResourceLocation: parse "ns:path#variant".
        String text = String.valueOf(key);
        int hash = text.indexOf('#');
        return ResourceLocation.tryParse(hash < 0 ? text : text.substring(0, hash));
    }

    private static boolean isTierModel(String name) {
        for (String tier : TIER_MODELS) {
            if (name.equals(tier) || name.equals(tier + "_active")) {
                return true;
            }
        }
        return false;
    }

    /** The five picked textures, resolved (and persisted) on first use. */
    private static Map<Direction, ResourceLocation> picks() {
        if (!picksResolved) {
            picksResolved = true;
            cachedPicks = loadOrPick();
        }
        return cachedPicks;
    }

    /** Reads the saved choice, or picks (and stores) a new one when there is none yet. */
    private static Map<Direction, ResourceLocation> loadOrPick() {
        Map<Direction, ResourceLocation> saved = readChoice();
        if (!saved.isEmpty()) {
            return saved;
        }
        Map<Direction, ResourceLocation> picked = pick();
        if (!picked.isEmpty()) {
            writeChoice(picked);
            LOGGER.info("crystal_multiplier: side textures: {}", picked);
            cn.furina.crystalmultiplier.content.CrystalMultiplierDebug.section("chosen side textures");
            picked.forEach((side, id) -> cn.furina.crystalmultiplier.content.CrystalMultiplierDebug.line(
                    "- " + side.getSerializedName() + " = " + id));
        }
        return picked;
    }

    private static Path choiceFile() {
        return FMLPaths.CONFIGDIR.get().resolve("crystal_multiplier_side_textures.json");
    }

    private static Map<Direction, ResourceLocation> readChoice() {
        Map<Direction, ResourceLocation> result = new EnumMap<>(Direction.class);
        Path file = choiceFile();
        if (!Files.isRegularFile(file)) {
            return result;
        }
        try {
            String json = Files.readString(file, StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            if (!root.has("version") || root.get("version").getAsInt() < PICK_VERSION) {
                return result;
            }
            for (Direction side : SIDES) {
                if (root.has(side.getSerializedName())) {
                    ResourceLocation id = ResourceLocation.tryParse(root.get(side.getSerializedName()).getAsString());
                    if (id != null) {
                        result.put(side, atlasId(id));
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            result.clear();
        }
        return result;
    }

    private static void writeChoice(Map<Direction, ResourceLocation> picks) {
        JsonObject root = new JsonObject();
        root.addProperty("version", PICK_VERSION);
        for (Direction side : SIDES) {
            ResourceLocation id = picks.get(side);
            if (id != null) {
                root.addProperty(side.getSerializedName(), id.toString());
            }
        }
        try {
            Path file = choiceFile();
            Files.createDirectories(file.getParent());
            Files.writeString(file, root.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            // A missing config directory only means the choice is picked again next launch.
        }
    }

    /**
     * Picks five distinct crystal-block faces; repeats one only when fewer than five exist.
     *
     * <p>A "crystal block" is found through its block model, not through a file name scan: every
     * {@code models/block/**.json} whose name mentions crystal / quartz / gem / shard / budding is
     * parsed and the textures its model actually references are collected. Those values are already
     * block atlas sprite names ({@code modid:block/x}), which is exactly what the atlas expects.</p>
     */
    private static Map<Direction, ResourceLocation> pick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.getResourceManager() == null) {
            return new EnumMap<>(Direction.class);
        }
        Set<ResourceLocation> candidates = new LinkedHashSet<>();
        Map<ResourceLocation, ?> models = minecraft.getResourceManager()
                .listResources("models/block", path -> path.getPath().endsWith(".json"));
        for (Map.Entry<ResourceLocation, ?> entry : models.entrySet()) {
            ResourceLocation file = entry.getKey();
            String path = file.getPath();
            String name = path.substring("models/block/".length(), path.length() - ".json".length());
            if (!looksLikeCrystal(name)) {
                continue;
            }
            collectModelTextures(file, candidates);
        }
        if (candidates.isEmpty()) {
            LOGGER.warn("crystal_multiplier: no crystal block model found, keeping the machine textures");
            return new EnumMap<>(Direction.class);
        }
        List<ResourceLocation> stitched = new ArrayList<>();
        for (ResourceLocation id : candidates) {
            if (isStitched(minecraft, id)) {
                stitched.add(id);
            }
        }
        LOGGER.info("crystal_multiplier: {} candidate texture(s), {} stitched", candidates.size(), stitched.size());
        cn.furina.crystalmultiplier.content.CrystalMultiplierDebug.section("texture candidates");
        cn.furina.crystalmultiplier.content.CrystalMultiplierDebug.value("candidates", candidates.size());
        cn.furina.crystalmultiplier.content.CrystalMultiplierDebug.value("stitched", stitched.size());
        List<ResourceLocation> pool = new ArrayList<>(stitched.isEmpty() ? candidates : stitched);
        pool.sort(null);
        // Face assignment lives in a Minecraft free helper so it can be unit tested offline.
        int[] order = SideFaceAssignment.faceOrder(pool.size(), System.nanoTime());
        Map<Direction, ResourceLocation> picks = new EnumMap<>(Direction.class);
        for (int i = 0; i < Math.min(SIDES.size(), order.length); i++) {
            picks.put(SIDES.get(i), pool.get(order[i]));
        }
        return picks;
    }

    /** Block names that read as crystal / quartz / gem blocks in any mod. */
    private static boolean looksLikeCrystal(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.contains("crystal") || lower.contains("quartz") || lower.contains("gem")
                || lower.contains("shard") || lower.contains("budding");
    }

    /** Parses one block model and adds every texture id it references to {@code out}. */
    private static void collectModelTextures(ResourceLocation modelFile, Set<ResourceLocation> out) {
        try (var reader = Minecraft.getInstance().getResourceManager().getResource(modelFile)
                .orElseThrow().openAsReader()) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            JsonObject textures = root.getAsJsonObject("textures");
            if (textures == null) {
                return;
            }
            for (String key : textures.keySet()) {
                String value = textures.get(key).getAsString();
                if (value.startsWith("#")) {
                    continue;
                }
                ResourceLocation id = ResourceLocation.tryParse(value);
                if (id == null || SKIP_NAMESPACES.contains(id.getNamespace())) {
                    continue;
                }
                // A model texture value ("ae2:block/quartz_block") already IS the atlas sprite name;
                // TextureAtlas#getSprite wants exactly that, not a "textures/...png" file path.
                out.add(id);
            }
        } catch (RuntimeException | java.io.IOException e) {
            // A broken or conditional model simply contributes no faces.
        }
    }

    /** True when the block atlas actually contains that sprite. */
    private static boolean isStitched(Minecraft minecraft, ResourceLocation texture) {
        try {
            TextureAtlasSprite sprite = minecraft.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(texture);
            return sprite != null && !"missingno".equals(sprite.contents().name().getPath());
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Accepts legacy saved ids ("textures/block/x.png") as well as atlas sprite names. */
    private static ResourceLocation atlasId(ResourceLocation id) {
        String path = id.getPath();
        if (!path.startsWith("textures/")) {
            return id;
        }
        path = path.substring("textures/".length());
        if (path.endsWith(".png")) {
            path = path.substring(0, path.length() - ".png".length());
        }
        return new ResourceLocation(id.getNamespace(), path);
    }

    /** Baked model wrapper that swaps the sprite of every side quad. */
    private static final class SidedModel implements BakedModel {
        private final BakedModel base;
        private final Map<Direction, TextureAtlasSprite> sprites = new EnumMap<>(Direction.class);
        /** Rebuilding the quads on every frame clones every vertex again; cache per state and side. */
        private final Map<BlockState, Map<Direction, List<BakedQuad>>> quadCache = new HashMap<>();

        SidedModel(BakedModel base) {
            this.base = base;
        }

        @Override
        public @NotNull List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction direction,
                                                 @NotNull RandomSource random) {
            Map<Direction, List<BakedQuad>> byDirection = this.quadCache.computeIfAbsent(state,
                    ignored -> new HashMap<>());
            List<BakedQuad> cached = byDirection.get(direction);
            if (cached != null) {
                return cached;
            }
            List<BakedQuad> quads = this.base.getQuads(state, direction, random);
            if (quads.isEmpty()) {
                byDirection.put(direction, quads);
                return quads;
            }
            List<BakedQuad> out = new ArrayList<>(quads.size());
            for (BakedQuad quad : quads) {
                // Faces without a cullface come back from the null-direction bucket, so the face has to
                // be taken from the quad itself; otherwise those sides keep the machine texture.
                Direction face = direction != null ? direction : quad.getDirection();
                TextureAtlasSprite sprite = face == null || face == FRONT ? null : spriteFor(face);
                if (sprite == null) {
                    out.add(quad);
                    continue;
                }
                out.add(new BakedQuad(quad.getVertices().clone(), quad.getTintIndex(), quad.getDirection(), sprite,
                        true, true));
            }
            byDirection.put(direction, out);
            return out;
        }

        @Nullable
        private TextureAtlasSprite spriteFor(Direction side) {
            if (this.sprites.containsKey(side)) {
                return this.sprites.get(side);
            }
            ResourceLocation id = picks().get(side);
            if (id == null) {
                return null;
            }
            TextureAtlasSprite sprite = Minecraft.getInstance()
                    .getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(atlasId(id));
            if (sprite == null || "missingno".equals(sprite.contents().name().getPath())) {
                cn.furina.crystalmultiplier.content.CrystalMultiplierDebug.line("- sprite MISSING for " + side
                        + " id=" + id);
                cn.furina.crystalmultiplier.content.CrystalMultiplierDebug.flush();
                return null;
            }
            this.sprites.put(side, sprite);
            cn.furina.crystalmultiplier.content.CrystalMultiplierDebug.line("- sprite OK for " + side
                    + " id=" + id + " -> " + sprite.contents().name());
            cn.furina.crystalmultiplier.content.CrystalMultiplierDebug.flush();
            return sprite;
        }

        @Override
        public boolean useAmbientOcclusion() {
            return this.base.useAmbientOcclusion();
        }

        @Override
        public boolean isGui3d() {
            return this.base.isGui3d();
        }

        @Override
        public boolean usesBlockLight() {
            return this.base.usesBlockLight();
        }

        @Override
        public boolean isCustomRenderer() {
            return this.base.isCustomRenderer();
        }

        @Override
        public @NotNull TextureAtlasSprite getParticleIcon() {
            return this.base.getParticleIcon();
        }

        @Override
        public @NotNull ItemTransforms getTransforms() {
            return this.base.getTransforms();
        }

        @Override
        public @NotNull ItemOverrides getOverrides() {
            return this.base.getOverrides();
        }
    }
}
