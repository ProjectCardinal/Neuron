package org.projectcardinal.neuron

import java.nio.file.Files
import java.util.Properties
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.gui.screens.Screen
import org.projectcardinal.neuron.PlayerRig.Target

object PlayOptions {
    private val file = FabricLoader.getInstance().configDir.resolve("neuron-play.properties")
    private val prefs = Properties().apply {
        if (Files.isRegularFile(file)) runCatching { Files.newInputStream(file).use { load(it) } }
    }
    private fun flag(id: String) = prefs.getProperty(id) != "false"
    private fun option(id: String, default: Int, max: Int) =
        prefs.getProperty(id)?.toIntOrNull()?.coerceIn(0,max) ?: default
    var deadRight = option("deadRight",option("dead",15,45),45)
    var gyro = prefs.getProperty("gyro")=="true"
    var magnet = option("magnet",45,80)
    val channels = IntArray(3) { option("motor$it",100,100) }
    var modifier = option("modifier",0,2)
    val alternate = IntArray(4) { option("alternate$it",it,6) }
    var freeGain = option("freeGain",100,200).coerceAtLeast(25)
    var aimGain = option("aimGain",100,200).coerceAtLeast(25)
    var previewGain = option("previewGain",100,200).coerceAtLeast(25)
    var wheel = option("wheel",100,300).coerceAtLeast(25)
    var collapse = prefs.getProperty("collapse")=="true"
    var dualClock = prefs.getProperty("dualClock")=="true"
    var counts = flag("counts")
    val presets = listOf("Travel","Raid","Gather")
    var preset = option("preset",0,2)
    val pins = prefs.getProperty("pins","").split(",").filter { it.isNotBlank() }.take(4).toMutableList()
    var controller = flag("controller")
    var dead = option("dead",15,45)
    var strength = option("strength",80,160)
    var look = option("look",60,120)
    var rumble = flag("rumble")
    var serverFeedback = flag("serverFeedback")
    var hud = flag("hud")
    var movies = flag("movies")
    var audio = option("audio",75,100)
    var right = prefs.getProperty("right") == "true"
    var scale = option("scale",100,125).coerceAtLeast(75)
    var compact = prefs.getProperty("compact") == "true"
    val parts = listOf("Vitals","Objective","Target","Skills","Clock")
    val sizes = parts.associateWith { option(it+"Size",100,150).coerceAtLeast(75) }.toMutableMap()
    fun factor(name:String) = if (name=="Vitals") (CartridgeProfile.active?.magnification() ?: scale)/100f else sizes.getValue(name)/100f
    fun switch(index:Int) {
        if (index==preset || index !in presets.indices) return
        val old="layout.$preset."
        val new="layout.$index."
        prefs[old+"vitals"]=scale.toString()
        scale=option(new+"vitals",100,125).coerceAtLeast(75)
        for (name in parts) {
            prefs[old+name]=layout[name]?.let { "${it.first},${it.second}" }.orEmpty()
            prefs[old+name+"size"]=sizes.getValue(name).toString()
            prefs[old+name+"hidden"]=(name in hidden).toString()
            sizes[name]=option(new+name+"size",100,150).coerceAtLeast(75)
            if (prefs.getProperty(new+name+"hidden")=="true") hidden.add(name) else hidden.remove(name)
            layout.remove(name)
            val pair=prefs.getProperty(new+name,"").split(",").mapNotNull { it.toIntOrNull()?.coerceIn(0,1000) }
            if (pair.size==2) layout[name]=pair[0] to pair[1]
        }
        preset=index
        save()
    }
    val layout = mutableMapOf<String,Pair<Int,Int>>()
    val hidden = parts.filterNot(::flag).toMutableSet()
    init {
        for (name in parts) if (prefs.containsKey(name+"X"))
            layout[name] = option(name+"X",0,1000) to option(name+"Y",0,1000)
    }
    fun box(name: String, w: Int, h: Int): IntArray {
        val zoom = if(name=="Vitals") minOf(factor(name),w/355f) else factor(name)
        val (baseW,baseH) = when(name) {
            "Vitals" -> 186 to 30
            "Clock" -> (if (dualClock) 158 else 44) to 14
            "Objective" -> 124 to 24
            "Target" -> 96 to 18
            else -> 180 to 16
        }
        val bw=(baseW*zoom).toInt()
        val bh=(baseH*zoom).toInt()
        val left = if (right) w-bw-8 else 8
        val default = when(name) {
            "Vitals" -> left to 8
            "Clock" -> 8 to h-bh-8
            "Objective" -> (if (right) 8 else w-bw-8) to (h*32/100)
            "Target" -> (w-bw)/2 to h/2-42
            else -> (w-bw)/2 to h-67
        }
        val point = layout[name]
        return intArrayOf(point?.let { it.first*(w-bw)/1000 } ?: default.first,
            point?.let { it.second*(h-bh)/1000 } ?: default.second,bw,bh)
    }
    var error = false

    fun save() {
        for (name in parts) {
            prefs.setProperty(name,(name !in hidden).toString())
            prefs.remove(name+"X")
            prefs.remove(name+"Y")
            layout[name]?.let {
                prefs.setProperty(name+"X",it.first.toString())
                prefs.setProperty(name+"Y",it.second.toString())
            }
        }
        sizes.forEach { (name,value) -> prefs[name+"Size"]=value.toString() }
        channels.forEachIndexed { i,v -> prefs["motor$i"]=v.toString() }
        alternate.forEachIndexed { i,v -> prefs["alternate$i"]=v.toString() }
        val state = mapOf("deadRight" to deadRight,"gyro" to gyro,"magnet" to magnet,"modifier" to modifier,
            "freeGain" to freeGain,"aimGain" to aimGain,"previewGain" to previewGain,"wheel" to wheel,
            "pins" to pins.joinToString(","),"collapse" to collapse,"counts" to counts,"dualClock" to dualClock,"preset" to preset,
            "controller" to controller, "dead" to dead, "strength" to strength,
            "look" to look, "rumble" to rumble, "serverFeedback" to serverFeedback, "hud" to hud, "movies" to movies,
            "audio" to audio, "right" to right, "scale" to scale, "compact" to compact)
        state.forEach { (id,value) -> prefs.setProperty(id,value.toString()) }
        error = runCatching { Files.newOutputStream(file).use { prefs.store(it,"Neuron") } }.isFailure
    }
}

class PlaySettings(parent: Screen) : RigScreen(parent, "PLAY") {
    private var pad = false
    private fun state(on: Boolean) = if (on) "On" else "Off"
    private fun choice(i: Int, name: String, target: Target, change: () -> Unit) {
        nav(i,name,target) {
            change()
            PlayOptions.save()
            rebuildWidgets()
        }
    }

    override fun controls() {
        val o = PlayOptions
        if (pad) {
            choice(0,"Controller   " + state(o.controller),Target.HAND) { o.controller = !o.controller }
            choice(1,"Resistance   " + o.strength/40 + " / 4",Target.HAND) { o.strength = (o.strength + 40)%200 }
            choice(2,"Rumble   " + state(o.rumble),Target.HAND) { o.rumble = !o.rumble }
            choice(3,"Left dead zone   " + o.dead + "%",Target.ARM) { o.dead = if (o.dead>=35) 5 else o.dead+5 }
            choice(4,"Look speed   " + o.look,Target.EYE) { o.look = if (o.look>=120) 20 else o.look+20 }
            choice(5,"Server feedback   " + state(o.serverFeedback),Target.HAND) { o.serverFeedback = !o.serverFeedback }
            val half = (panelWidth - 4) / 2
            button("Devices / tuning",left,row(6),half,true) { minecraft.gui.setScreen(PadPanel(this)) }
            button("Display",left+half+4,row(6),panelWidth-half-4,false) { pad=false; rebuildWidgets() }
        } else {
            choice(0,"Neuron HUD   " + state(o.hud),Target.EYE) { o.hud = !o.hud }
            nav(1,"Edit HUD layout",Target.EYE) { minecraft.gui.setScreen(HudEditor(this)) }
            choice(2,"Position   " + if (o.right) "Right" else "Left",Target.EYE) { o.right = !o.right; o.layout.remove("Vitals"); o.layout.remove("Objective") }
            choice(3,"Compact   " + state(o.compact),Target.EYE) { o.compact = !o.compact }
            choice(4,"Optional cinematics   " + state(o.movies),Target.EYE) { o.movies = !o.movies }
            choice(5,"Server audio   " + o.audio + "%",Target.EAR) { o.audio = (o.audio + 25)%125 }
            val half=(panelWidth-4)/2
            button("Controller",left,row(6),half,false) { pad=true; rebuildWidgets() }
            button("Field guide",left+half+4,row(6),half,false) { minecraft.gui.setScreen(FieldMenu(this)) }
        }
        button(if (o.error) "Back (save failed)" else "Back",left,row(7),panelWidth,false,this::onClose)
    }
}
