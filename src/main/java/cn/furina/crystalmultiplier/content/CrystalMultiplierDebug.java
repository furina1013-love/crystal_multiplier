package cn.furina.crystalmultiplier.content;

import cn.furina.crystalmultiplier.CrystalMultiplierMod;
import cn.furina.crystalmultiplier.config.CrystalMultiplierConfig;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

/**
 * Debug dump written when {@code debugMode} is on.
 *
 * <p>Everything lands in {@code config/crystal_multiplier-debug.txt} (next to the normal config so a
 * player can find it without digging through logs). Each data pack reload truncates the file and
 * writes a fresh report, so it always describes the current state:</p>
 * <ul>
 *   <li>the adapted recipe sources and, for every adapted output item, its registry name plus the
 *       complete tag list (that is what decides whether an {@code Ingredient} with a tag matches);</li>
 *   <li>the dynamic side texture state: how many candidates were found, how many were stitched, and
 *       which sprite each face ended up with.</li>
 * </ul>
 *
 * <p>The class is deliberately boring: plain string building and one write at the end of each
 * section. Nothing here runs unless the option is on.</p>
 */
public final class CrystalMultiplierDebug {

    private static final String FILE_NAME = "crystal_multiplier-debug.txt";
    /** The client writes its own file: the server reload would otherwise overwrite the texture dump. */
    private static final String CLIENT_FILE_NAME = "crystal_multiplier-debug-client.txt";
    private static String targetFile = FILE_NAME;
    private static final List<String> BUFFER = new ArrayList<>();
    private static boolean started;

    private CrystalMultiplierDebug() {
    }

    /** True when the debug dump is enabled in the config. */
    public static boolean enabled() {
        return CrystalMultiplierConfig.debugMode();
    }

    /** Starts a new report, truncating the previous one. Call once per reload / client model bake. */
    /** Client side variant: a separate file, so a server reload cannot erase the texture dump. */
    public static synchronized void resetClient(String trigger) {
        resetTo(trigger, CLIENT_FILE_NAME);
    }

    public static synchronized void reset(String trigger) {
        resetTo(trigger, FILE_NAME);
    }

    private static synchronized void resetTo(String trigger, String file) {
        if (!enabled()) {
            return;
        }
        targetFile = file;
        BUFFER.clear();
        started = true;
        BUFFER.add("# crystal_multiplier debug dump");
        BUFFER.add("# trigger: " + trigger);
        BUFFER.add("# mod: " + CrystalMultiplierMod.MODID);
        BUFFER.add("");
    }

    public static synchronized void section(String title) {
        if (!enabled() || !started) {
            return;
        }
        BUFFER.add("");
        BUFFER.add("## " + title);
    }

    public static synchronized void line(String text) {
        if (!enabled() || !started) {
            return;
        }
        BUFFER.add(text);
    }

    /**
     * Appends one adapted item: its registry id and every tag it currently carries. A tag that is
     * missing here is exactly why an ingredient using that tag never matches.
     */
    public static synchronized void adaptedItem(String source, ItemStack stack) {
        if (!enabled() || !started || stack.isEmpty()) {
            return;
        }
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        BUFFER.add("- " + id + "  (from " + source + ", count " + stack.getCount() + ")");
        BUFFER.add("    tags: " + tags(stack));
    }

    /** All tags of an item stack, sorted, or {@code (none)}. */
    public static String tags(ItemStack stack) {
        if (stack.isEmpty()) {
            return "(none)";
        }
        Map<String, Boolean> tags = new TreeMap<>();
        try (Stream<TagKey<Item>> stream = stack.getTags()) {
            stream.forEach(tag -> tags.put("#" + tag.location(), Boolean.TRUE));
        } catch (RuntimeException ignored) {
            return "(unavailable)";
        }
        return tags.isEmpty() ? "(none)" : String.join(", ", tags.keySet());
    }

    /** Writes the buffered report to disk. Safe to call repeatedly; a failure never breaks a reload. */
    public static synchronized void flush() {
        if (!enabled() || !started) {
            return;
        }
        // Keep accumulating: later hooks (texture resolution) append to the same report and simply
        // rewrite the file, which is cheap and only happens while debugMode is on.
        Path path = FMLPaths.CONFIGDIR.get().resolve(targetFile);
        try {
            Files.createDirectories(path.getParent());
            Files.write(path, BUFFER, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException ignored) {
            // A read-only config directory only means no dump; the game keeps running.
        }
    }

    /** Convenience: {@code key=value} line. */
    public static void value(String key, @Nullable Object value) {
        line(key + " = " + value);
    }
}
