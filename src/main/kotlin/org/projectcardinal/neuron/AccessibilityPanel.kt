package org.projectcardinal.neuron

import net.minecraft.client.OptionInstance
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.CycleButton
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.screens.ConfirmLinkScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.util.CommonLinks
import net.minecraft.world.flag.FeatureFlags
import org.projectcardinal.neuron.PlayerRig.Target

class AccessibilityPanel(parent: Screen) : RigScreen(parent, "ACCESSIBILITY") {
    private enum class Group(val label: String, val part: Target) {
        VISION("Vision", Target.EYE),
        AUDIO("Hearing & speech", Target.EAR),
        MOTION("Motion", Target.LEG),
        CHAT("Chat & text", Target.MOUTH),
        INTERFACE("Interface", Target.HAND)
    }

    private val motion: PreviewMotion = PreviewMotion(System.nanoTime())
    private val sliders: MutableList<OptionInstance.OptionInstanceSliderButton<*>> = ArrayList<OptionInstance.OptionInstanceSliderButton<*>>()
    private var group: Group? = null

    override fun controls() {
        // Resizing also rebuilds widgets, without navigating away from the category.
        applySliders()
        narratorButton = null
        val selected = group
        if (selected == null) {
            for (item in Group.entries) {
                nav(item.ordinal, item.label, item.part, {
                    group = item
                    rebuildWidgets()
                })
            }
            nav(5, "Controls", Target.ARM, { minecraft.gui.setScreen(ControlsPanel(this)) })
            nav(6, "Help", Target.HEAD, { ConfirmLinkScreen.confirmLinkNow(this, CommonLinks.ACCESSIBILITY_HELP) })
        } else {
            button("<  " + selected.label, left, row(0), panelWidth, true, this::onClose)
            details()
        }
        button(if (group == null) "Back" else "All categories", left, row(7), panelWidth, false, this::onClose)
    }

    private fun details() {
        val o = minecraft.options
        when (group ?: return) {
            Group.VISION -> {
                val contrast = option(1, o.highContrast(), Target.EYE)
                if (!minecraft.resourcePackRepository.availableIds.contains("high_contrast")) {
                    contrast.active = false
                    contrast.setTooltip(Tooltip.create(Component.translatable("options.accessibility.high_contrast.error.tooltip")))
                }
                option(2, o.highContrastBlockOutline(), Target.EYE)
                option(3, o.hideLightningFlash(), Target.EYE)
                option(4, o.darknessEffectScale(), Target.EYE)
                option(5, o.glintSpeed(), Target.HAND)
                option(6, o.glintStrength(), Target.HAND)
            }
            Group.AUDIO -> {
                val narrator = option(1, o.narrator(), Target.MOUTH)
                if (narrator is CycleButton<*>) {
                    @Suppress("UNCHECKED_CAST")
                    val status = (narrator as CycleButton<net.minecraft.client.NarratorStatus>)
                    narratorButton = status
                }
                narrator.active = minecraft.narrator.isActive
                option(2, o.narratorHotkey(), Target.HAND)
                option(3, o.showSubtitles(), Target.EAR)
            }
            Group.MOTION -> {
                option(1, o.bobView(), Target.LEG)
                option(2, o.screenEffectScale(), Target.HEAD)
                option(3, o.fovEffectScale(), Target.EYE)
                option(4, o.damageTiltStrength(), Target.CHEST)
                option(5, o.panoramaSpeed(), Target.HEAD)
                option(6, o.rotateWithMinecart(), Target.LEG).active = minecraft.level?.enabledFeatures()?.contains(FeatureFlags.MINECART_IMPROVEMENTS) == true
            }
            Group.CHAT -> {
                option(1, o.textBackgroundOpacity(), Target.EYE)
                option(2, o.backgroundForChatOnly(), Target.MOUTH)
                option(3, o.chatOpacity(), Target.MOUTH)
                option(4, o.chatLineSpacing(), Target.EYE)
                option(5, o.chatDelay(), Target.MOUTH)
            }
            Group.INTERFACE -> {
                option(1, o.menuBackgroundBlurriness(), Target.EYE)
                option(2, o.notificationDisplayTime(), Target.HAND)
                option(3, o.darkMojangStudiosBackground(), Target.HEAD)
                option(4, o.hideSplashTexts(), Target.HEAD)
            }
        }
    }

    // Use the original widgets for localized labels, narration, value ranges and callbacks.
    private fun option(index: Int, option: OptionInstance<*>, part: Target): AbstractWidget {
        val widget = option.createButton(minecraft.options, left, row(index), panelWidth)
        if (widget is OptionInstance.OptionInstanceSliderButton<*>) sliders.add(widget)
        return link(addRenderableWidget(widget), part)
    }

    private fun applySliders() {
        for (slider in sliders) slider.applyUnsavedValue()
        sliders.clear()
    }

    private fun flush() {
        applySliders()
        minecraft.options.save()
    }

    override fun camera(target: Target?): PreviewMotion.Frame {
        val part = target ?: group?.part
        val focus = (if (part == null) PreviewMotion.Frame.SKELETON else when (part) {
            Target.EYE, Target.HEAD, Target.EAR, Target.MOUTH -> PreviewMotion.Frame(1f, 2.22f, part.x * 0.55f, 26f)
            Target.LEG, Target.RIGHT_LEG -> PreviewMotion.Frame(1f, 2f, part.x.toFloat(), 7f)
            Target.HAND, Target.ARM, Target.LEFT_ARM -> PreviewMotion.Frame(1f, 2.05f, part.x * 0.8f, 16f)
            Target.CHEST, Target.BACK -> PreviewMotion.Frame(1f, 1.85f, 0f, 18f)
        })
        return motion.sample(System.nanoTime(), focus, minecraft.options.screenEffectScale().get() == 0.0)
    }

    override fun onClose() {
        if (motion.leaving()) return
        if (group != null) {
            flush()
            group = null
            rebuildWidgets()
        } else if (minecraft.options.screenEffectScale().get() == 0.0) {
            super.onClose()
        } else {
            motion.exit(System.nanoTime())
            for (child in children()) if (child is AbstractWidget) child.active = false
        }
    }

    override fun tick() {
        super.tick()
        if (motion.done(System.nanoTime())) super.onClose()
    }

    override fun removed() {
        flush()
    }
}
