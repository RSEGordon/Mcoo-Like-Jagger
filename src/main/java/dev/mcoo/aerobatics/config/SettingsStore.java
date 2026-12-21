package dev.mcoo.aerobatics.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.slf4j.LoggerFactory;

/** File format and atomic replacement are independent of vehicle selection. */
final class SettingsStore {
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();

    private SettingsStore() {}

    static Settings load(Path path) {
        if (Files.exists(path)) {
            try (var in = Files.newBufferedReader(path)) {
                Settings result = JSON.fromJson(in, Settings.class);
                if (result != null) {
                    result.validate();
                    return result;
                }
            } catch (IOException | JsonParseException ex) {
                LoggerFactory.getLogger(Settings.class).warn("Cannot load {}, using defaults", path, ex);
            }
        }
        return new Settings();
    }

    static void save(Path path, Settings snapshot) throws IOException {
        Files.createDirectories(path.toAbsolutePath().getParent());
        Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
        Files.writeString(tmp, JSON.toJson(snapshot));
        try {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
