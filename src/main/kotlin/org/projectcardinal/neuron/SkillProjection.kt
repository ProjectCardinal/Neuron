package org.projectcardinal.neuron

import kotlin.math.*

/** The magnified shaft runs from -halfLength to +halfLength, with ranks along its axis. */
internal class SkillProjection(tree: Mastery.Tree,width: Int,height: Int,zoom: Double) {
    private val regular=tree.nodes.filterNot { it.unique }.map { tree.layout.getValue(it.id) }
    private val rows=regular.maxOfOrNull { it.row } ?: 0
    private val columns=max(2,regular.maxOfOrNull { it.column } ?: 0)
    private val cells=tree.layout
    private val uniqueCount=tree.nodes.count { it.unique }
    val halfLength=(height/2.0-19).coerceAtLeast(34.0)*zoom
    private val dx=max(12*zoom,min((width/2.0-39)*zoom,halfLength*.88)/columns)
    private val dy=max(23*zoom,2*halfLength/max(1,rows))
    private val rail=columns*dx+24*zoom
    private val spacing=max(23*zoom,halfLength*.74)
    val limitX=if (uniqueCount>0) rail else columns*dx
    val limitY=maxOf(halfLength,rows*dy/2,(uniqueCount-1)*spacing-halfLength*.84)

    data class Anchor(val x: Double,val y: Double)
    fun anchor(node: Mastery.Node): Anchor {
        val (column,row)=cells.getValue(node.id)
        if (node.unique) return Anchor(rail,-halfLength*.84+row/2*spacing)
        return Anchor(column*dx,(row-rows*.5)*dy)
    }
}
