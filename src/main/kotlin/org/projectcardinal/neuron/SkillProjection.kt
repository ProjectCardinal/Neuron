package org.projectcardinal.neuron

import kotlin.math.*

/** Coordinates relative to the centre of the viewport, before the user's pan. */
class SkillProjection(tree: Mastery.Tree, width: Int, height: Int, zoom: Double, general: General? = null) {
    data class Anchor(val x: Double, val y: Double)
    val radius: Double
    val limitX: Double
    val limitY: Double
    private val anchors: Map<String,Anchor>
    fun anchor(node: Mastery.Node) = anchors.getValue(node.id)

    init {
        if (general != null) {
            val ex = general.picks.values.maxOf { abs(it.slot.x) } / 10.0
            val ey = general.picks.values.maxOf { abs(it.slot.y) } / 10.0
            val dx = max(13.0,(width-6)/(2*ex+1.4))*zoom
            val dy = max(13.0,(height-6)/(2*ey+1.4))*zoom
            radius = min(15.0,min(dx,dy)*.39)
            anchors = tree.nodes.associate { n ->
                val cell = general.picks[n.id]?.slot
                n.id to Anchor((cell?.x ?: 0)*dx/10,(cell?.y ?: 0)*dy/10)
            }
        } else {
            val public = tree.nodes.filterNot { it.unique }
            val last = public.maxOfOrNull { tree.layout.getValue(it.id).row } ?: 0
            val spread = public.maxOfOrNull { abs(tree.layout.getValue(it.id).column) } ?: 0
            val dx = max(32.0,(width-42.0)/max(1,last))*zoom
            // Reserve a separate lane for discoveries so they never shift the public path.
            val dy = max(28.0,(height-46.0)/max(3,spread+1))*zoom
            // Leave a full line for level labels between adjacent tiers.
            radius = min(17.0,min(dx*.35,(dy-16)*.5)).coerceAtLeast(7.0)
            var bonus = 0
            anchors = tree.nodes.associate { n ->
                val cell = tree.layout.getValue(n.id)
                n.id to if (n.unique) Anchor(-last*.5*dx + bonus++*max(32.0,dx*.72), (spread*.5+.5)*dy)
                else Anchor((cell.row-last*.5)*dx,(cell.column*.5-.5)*dy)
            }
        }
        val pad = radius + 6
        limitX = max(0.0,(anchors.values.maxOfOrNull { abs(it.x) } ?: 0.0)+pad-width*.5)
        limitY = max(0.0,(anchors.values.maxOfOrNull { abs(it.y) } ?: 0.0)+pad-height*.5)
    }
}
