package org.projectcardinal.neuron;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class ThemePreferenceTest {
    @TempDir Path config;
    private final ThemePreference prefs = new ThemePreference();

    @Test void firstFlightUsesCyanWithoutSkippingChoice() {
        prefs.load(config);
        assertEquals(Theme.NEURON, prefs.current());
        assertTrue(prefs.needsChoice());
        assertFalse(Files.exists(config.resolve("neuron-theme.txt")));
    }

    @Test void eachChoiceSurvivesRestartIncludingExplicitDefault() throws IOException {
        prefs.load(config);
        for (Theme choice : Theme.values()) {
            prefs.save(choice);
            ThemePreference restart = new ThemePreference();
            restart.load(config);
            assertEquals(choice, restart.current());
            assertFalse(restart.needsChoice());
        }
    }

    @Test void invalidPreferenceReopensPicker() throws IOException {
        prefs.load(config);
        prefs.save(Theme.SUNSET);
        Files.writeString(config.resolve("neuron-theme.txt"), "unknown");
        prefs.load(config);
        assertTrue(prefs.needsChoice());
        assertEquals(Theme.NEURON, prefs.current());
    }

    @Test void failedWriteDoesNotApplyUntilSessionChoice() throws IOException {
        Path blocked = Files.createFile(config.resolve("blocked"));
        prefs.load(blocked);
        assertThrows(IOException.class, () -> prefs.save(Theme.NEON_GREEN));
        assertTrue(prefs.needsChoice());
        prefs.useForSession(Theme.NEON_GREEN);
        assertEquals(Theme.NEON_GREEN, prefs.current());
        assertFalse(prefs.needsChoice());
        prefs.load(blocked);
        assertTrue(prefs.needsChoice());
    }

    @Test void flightPreservesOriginalCyanAndRespectsAlpha() {
        for (int color : new int[] {0x00b9ff, 0x4afcfa, 0xb2ffff}) {
            assertEquals(color, Theme.NEURON.flight(color));
            for (Theme theme : Theme.values()) {
                assertEquals(31, Theme.alpha(theme.flight(color), 31) >>> 24);
            }
            int gray = Theme.MONOCHROME.flight(color);
            assertEquals(gray & 255, gray >> 8 & 255);
            assertEquals(gray & 255, gray >> 16 & 255);
        }
    }
}
