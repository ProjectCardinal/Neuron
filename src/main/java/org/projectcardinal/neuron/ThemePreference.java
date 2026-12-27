package org.projectcardinal.neuron;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

final class ThemePreference {
    static final ThemePreference CLIENT = new ThemePreference();
    private Path file;
    private Theme selection;

    static Theme theme() { return CLIENT.current(); }

    Theme current() { return selection == null ? Theme.NEURON : selection; }
    boolean needsChoice() { return selection == null; }

    void load(Path config) {
        file = config.resolve("neuron-theme.txt");
        selection = null;
        try {
            if (Files.isRegularFile(file) && Files.size(file) <= 64) {
                selection = Theme.valueOf(Files.readString(file).strip().toUpperCase(Locale.ROOT));
            }
        } catch (IOException | IllegalArgumentException ignored) {
            // Missing, unreadable or obsolete setting: offer the picker again.
        }
    }

    void useForSession(Theme choice) { selection = choice; }

    void save(Theme choice) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp = Files.createTempFile(file.getParent(), "neuron-theme-", ".tmp");
        try {
            Files.writeString(tmp, choice.name().toLowerCase(Locale.ROOT) + "\n");
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            selection = choice;
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
