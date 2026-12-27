package org.projectcardinal.neuron

import kotlin.math.*

/** Map the dependency ranks into the scan area. Turning a bone never moves a button. */
internal class SkillProjection(tree: Mastery.Tree, width: Int, height: Int, zoom: Double) {
    private val cells=tree.layout
    private val regular=tree.nodes.filterNot { it.unique }.map { cells.getValue(it.id) }
    private val rows=regular.maxOfOrNull { it.row } ?: 0
    private val columns=max(2,regular.maxOfOrNull { it.column } ?: 0)
    private val standard=rows==4 && columns==2
    private val uniqueCount=tree.nodes.count { it.unique }
    val scale=min((height-28).coerceAtLeast(1)/570.0,(width-36).coerceAtLeast(1)/710.0)*zoom
    private val dx=max(12*zoom,275*scale/columns)
    private val dy=max(22*zoom,560*scale/max(1,rows))
    private val rail=max(columns*dx+23*zoom,355*scale)
    private val spacing=max(23*zoom,210*scale)
    val limitX=if (uniqueCount>0) rail else columns*dx
    val limitY=maxOf(285*scale,rows*dy/2,(uniqueCount-1)*spacing-217*scale)

    data class Anchor(val x: Double,val y: Double,val joint: SkeletonAtlas.Point?)

    fun anchor(node: Mastery.Node): Anchor {
        val (column,row)=cells.getValue(node.id)
        if (node.unique) return Anchor(rail,-217*scale+row/2*spacing,null)
        if (!standard) return Anchor(column*dx,(row-rows*.5)*dy,null)

        val x=if (abs(column)==1) column*180*scale else column*dx
        val y=when(row) { 0 -> -39; 1 -> 91; 2 -> 211; 3 -> 359; else -> 522 }
        val side=column.sign
        val joint=if(side==0) null else when(row) {
            1 -> SkeletonAtlas.Point(side*64,94)
            2 -> SkeletonAtlas.Point(side*150,216,23)
            3 -> SkeletonAtlas.Point(side*58,359,12)
            else -> null
        }
        return Anchor(x,(y-244)*scale,joint)
    }
}
