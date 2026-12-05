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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLPaths;
import org.jetbrains.annotations.Nullable;

/**
 * Debug dump written when {@code debugMode} is on (1.21.1 flavour).
 *
 * <p>Everything lands in {@code config/crystal_multiplier-debug.txt}. Each data pack reload truncates
 * the file and writes a fresh report with the adapted recipe sources, every adapted output item plus
 * its complete tag list, and the dynamic side texture state.</p>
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

    public static boolean enabled() {
        return CrystalMultiplierConfig.debugMode();
    }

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

    public static synchronized void adaptedItem(String source, ItemStack stack) {
        if (!enabled() || !started || stack.isEmpty()) {
            return;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        BUFFER.add("- " + id + "  (from " + source + ", count " + stack.getCount() + ")");
        BUFFER.add("    tags: " + tags(stack));
    }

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
            // A read-only config directory only means no dump.
        }
    }

    public static void value(String key, @Nullable Object value) {
        line(key + " = " + value);
    }
}
