package org.projectcardinal.neuron

import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.gui.screens.CreditsAndAttributionScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.options.*
import net.minecraft.client.gui.screens.packs.PackSelectionScreen
import net.minecraft.client.gui.screens.telemetry.TelemetryInfoScreen
import net.minecraft.network.chat.Component
import org.projectcardinal.neuron.PlayerRig.Target

class SettingsScreen @JvmOverloads constructor(parent: Screen, private val more: Boolean = false) :
    RigScreen(parent, if (more) "MORE SETTINGS" else "SETTINGS") {
    override fun controls() {
        val options = minecraft.options
        val gui = minecraft.gui
        if (!more) {
            nav(0, "Video", Target.EYE, this::video)
            nav(1, "Sound", Target.EAR) { gui.setScreen(InputPanel(this, Target.EAR)) }
            nav(2, "Mouse", Target.ARM) { gui.setScreen(InputPanel(this, Target.ARM)) }
            nav(3, "Controls", Target.HAND) { gui.setScreen(ControlsPanel(this)) }
            nav(4, "Skin", Target.CHEST) { gui.setScreen(SkinPanel(this)) }
            nav(5, "Accessibility", Target.LEG) { gui.setScreen(AccessibilityPanel(this)) }
            nav(6, "More settings", Target.HEAD) { gui.setScreen(SettingsScreen(this, true)) }
            val half = (panelWidth - 4) / 2
            link(button("Themes", left, row(7), half, false, { gui.setScreen(ThemeScreen(this)) }), Target.EYE)
            button("Back", left + half + 4, row(7), panelWidth - half - 4, false, this::onClose)
        } else {
            link(addRenderableWidget(options.fov().createButton(options, left, row(0), panelWidth)), Target.EYE)
            nav(1, "Language", Target.MOUTH) { gui.setScreen(LanguageSelectScreen(this, options, minecraft.languageManager)) }
            nav(2, "Chat", Target.MOUTH) { gui.setScreen(ChatOptionsScreen(this, options)) }
            nav(3, "Resource packs", Target.CHEST) {
                gui.setScreen(PackSelectionScreen(
                    minecraft.resourcePackRepository,
                    { packs ->
                        options.updateResourcePacks(packs)
                        gui.setScreen(this)
                    },
                    minecraft.resourcePackDirectory,
                    Component.translatable("resourcePack.title")
                ))
            }
            nav(4, "Online", Target.HEAD) { gui.setScreen(OnlineOptionsScreen(this, options)) }
            nav(5, "Telemetry", Target.HEAD) { gui.setScreen(TelemetryInfoScreen(this, options)) }.active = minecraft.allowsTelemetry()
            val half = (panelWidth - 4) / 2
            button("Credits",left,row(6),half,false) { gui.setScreen(CreditsAndAttributionScreen(this)) }
            link(button("Play",left+half+4,row(6),half,true) { gui.setScreen(PlaySettings(this)) },Target.HAND)
            button("Downloads",left,row(7),half,false) { gui.setScreen(CacheScreen(this)) }.active = minecraft.level == null
            button("Back",left+half+4,row(7),half,false,this::onClose)
        }
    }

    private fun video() {
        if (FabricLoader.getInstance().isModLoaded("sodium")) {
            minecraft.gui.setScreen(net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen.createScreen(this))
        } else {
            minecraft.gui.setScreen(VideoSettingsScreen(this, minecraft, minecraft.options))
        }
    }

    override fun removed() {
        minecraft.options.save()
    }
}
