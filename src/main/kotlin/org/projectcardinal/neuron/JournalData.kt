package org.projectcardinal.neuron

/** Domain rules independent of Minecraft rendering and inventory mutation. */
internal object JournalRules {
    fun mention(message:String,name:String)=name.isNotBlank() &&
        Regex("(?<![\\p{L}\\p{N}_])"+Regex.escape(name)+"(?![\\p{L}\\p{N}_])",RegexOption.IGNORE_CASE).containsMatchIn(message)
    fun channel(id:String?)=when(id) {
        "projectcardinal:party" -> "Party"
        "projectcardinal:guild" -> "Guild"
        else -> "Public"
    }
    fun remainder(xp:Int,threshold:Int)=if(threshold>0 && xp>=threshold) xp-threshold else null

    /** Capacity-aware augmenting paths allow overlapping ingredient groups (any plank + oak). */
    fun missing(counts:List<Int>,choices:List<List<Int>>):List<Int> {
        require(choices.size<=64)
        val assigned=counts.map { mutableListOf<Int>() }
        fun place(index:Int,visited:MutableSet<Int>):Boolean {
            for(slot in choices[index]) {
                if(slot !in counts.indices || !visited.add(slot)) continue
                val used=assigned[slot]
                if(used.size<counts[slot]) { used+=index;return true }
                for(i in used.indices) if(place(used[i],visited)) {used[i]=index;return true}
            }
            return false
        }
        return choices.indices.sortedBy { choices[it].size }.filterNot { place(it,mutableSetOf()) }
    }
    fun required(count:Int,limit:Int,capacity:Int):Int {
        require(count>=0 && limit>0 && capacity>=0)
        val left=(count-capacity).coerceAtLeast(0)
        return left/limit+if(left%limit==0) 0 else 1
    }
}

internal class Roster {
    data class Row(val member:VitalState.Member,val updated:Long) {
        fun age(now:Long)=((now-updated)/1000).coerceAtLeast(0)
        fun stale(now:Long)=!member.online || age(now)>=30
        val missing get()=member.health.max-member.health.hp
    }
    var rows=listOf<Row>()
        private set
    fun accept(next:List<VitalState.Member>,now:Long):String? {
        val old=rows.associateBy { it.member.name }
        val prev=rows.firstOrNull { it.member.leader }?.member?.name
        val current=next.firstOrNull { it.leader }?.name
        val order=old.keys.toList()
        rows=next.sortedBy { order.indexOf(it.name).takeIf { n->n>=0 }?:Int.MAX_VALUE }.map { m ->
            val before=old[m.name]
            if(m.online || before==null) Row(m,now) else Row(m.copy(health=before.member.health),before.updated)
        }
        return current?.takeIf { prev!=null && prev!=current }
    }
    fun priority(now:Long)=rows.filterNot { it.stale(now) }.sortedByDescending { it.missing }
}

internal class Inbox<T> {
    class Line<T>(val id:Long,val channel:String,val author:String,val text:String,val linked:T?,var saved:Boolean=false)
    private var seq=0L
    private val messages=ArrayDeque<Line<T>>()
    private val read=mutableMapOf<String,Long>()
    fun add(channel:String,author:String,text:String,linked:T?) {
        messages.addLast(Line(++seq,channel,author.take(48),text.take(512),linked))
        if(messages.size>256) messages.removeFirst()
    }
    fun list(tab:String)=messages.filter { if(tab=="Saved") it.saved else it.channel==tab }
    fun firstUnread(tab:String)=messages.firstOrNull { it.channel==tab && it.id>(read[tab]?:0L) }?.id
    fun seen(tab:String,id:Long) { read[tab]=maxOf(read[tab]?:0L,id) }
}
