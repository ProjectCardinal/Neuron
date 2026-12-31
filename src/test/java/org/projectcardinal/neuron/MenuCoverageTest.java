package org.projectcardinal.neuron;

import java.io.IOException;
import java.lang.classfile.ClassFile;
import java.lang.classfile.instruction.InvokeInstruction;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Check the actual game dependency without starting a window or loading a profile. */
class MenuCoverageTest {
    private static Set<String> options(Class<?> screen) throws IOException {
        Set<String> names = new HashSet<>();
        try (var bytes = screen.getResourceAsStream(screen.getSimpleName() + ".class")) {
            assertNotNull(bytes);
            var model = ClassFile.of().parse(bytes.readAllBytes());
            for (var method : model.methods()) {
                if (method.code().isEmpty()) continue;
                for (var instruction : method.code().get()) {
                    if (instruction instanceof InvokeInstruction call
                            && call.owner().asInternalName().equals("net/minecraft/client/Options")
                            && call.type().equalsString("()Lnet/minecraft/client/OptionInstance;")) {
                        names.add(call.name().stringValue());
                    }
                }
            }
        }
        return names;
    }

    @Test void allVanillaAccessibilityOptionsHaveControls() throws IOException {
        var vanilla = options(AccessibilityOptionsScreen.class);
        assertEquals(24, vanilla.size());
        assertEquals(vanilla, options(AccessibilityPanel.class));
    }

    @Test void skinAndBehaviorKeepVanillaOptions() throws IOException {
        assertEquals(7, PlayerModelPart.values().length);
        assertEquals(Set.of("mainHand"), options(SkinCustomizationScreen.class));
        assertEquals(options(SkinCustomizationScreen.class), options(SkinPanel.class));
        assertEquals(options(ControlsScreen.class), options(ControlsPanel.class));
    }
}
