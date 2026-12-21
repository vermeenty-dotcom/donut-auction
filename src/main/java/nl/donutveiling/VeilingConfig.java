package nl.donutveiling;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.lwjgl.glfw.GLFW;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Instellingen, opgeslagen in .minecraft/config/donutveiling.json */
public class VeilingConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("donutveiling.json");

    public static VeilingConfig INSTANCE = new VeilingConfig();

    /** Minimumprijs: onder dit bedrag wordt het niet verkocht. 0 = geen minimum. */
    public double minPrice = 0;
    public boolean sound = true;
    public boolean overlay = true;
    /** Toets om het item onder je muis te kiezen (standaard B). */
    public int selectKey = GLFW.GLFW_KEY_B;
    /** Hoogte van het zwevende item (0 = bovenkant scherm, 1 = onderkant). */
    public float height = 0.27f;
    public float itemScale = 2.6f;
    public int configVersion = 2;
    /** Toets om het menu te openen (standaard Right Shift). */
    public int menuKey = GLFW.GLFW_KEY_RIGHT_SHIFT;
    /** Timer in seconden en de stream delay erna. */
    public int timerSeconds = 120;
    public int delaySeconds = 10;
    /** Item echt in 3D tekenen (scherp, draait echt). Zet op false als het raar staat. */
    public boolean render3D = true;
    public float item3DScale = 1.0f;
    public float item3DHeadY = 1.75f;

    /**
     * Chatberichten die een betaling betekenen. Gebruik de groepen (?<name>) en (?<amount>).
     * Werkt het niet op de server? Voeg hier het juiste bericht toe.
     */
    public List<String> paymentPatterns = new ArrayList<>(List.of(
            "(?<name>[A-Za-z0-9_.]{2,16}) paid you \\$?(?<amount>[\\d.,]+\\s*[KkMmBbTt]?)",
            "[Yy]ou (?:have )?received \\$?(?<amount>[\\d.,]+\\s*[KkMmBbTt]?) from (?<name>[A-Za-z0-9_.]{2,16})",
            "(?<name>[A-Za-z0-9_.]{2,16}) heeft je \\$?(?<amount>[\\d.,]+\\s*[KkMmBbTt]?) betaald"
    ));

    private transient List<Pattern> compiled;

    public List<Pattern> patterns() {
        if (compiled == null) {
            compiled = new ArrayList<>();
            for (String p : paymentPatterns) {
                try {
                    compiled.add(Pattern.compile(p));
                } catch (Exception e) {
                    System.err.println("[DonutVeiling] Invalid pattern: " + p);
                }
            }
        }
        return compiled;
    }

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                try (Reader r = Files.newBufferedReader(FILE)) {
                    VeilingConfig c = GSON.fromJson(r, VeilingConfig.class);
                    if (c != null) {
                        if (c.configVersion < 2) {
                            c.itemScale = 2.6f;
                            c.configVersion = 2;
                        }
                        INSTANCE = c;
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("[DonutVeiling] Could not load config: " + e);
        }
        save();
    }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            try (Writer w = Files.newBufferedWriter(FILE)) {
                GSON.toJson(INSTANCE, w);
            }
        } catch (Exception e) {
            System.err.println("[DonutVeiling] Could not save config: " + e);
        }
    }
}
