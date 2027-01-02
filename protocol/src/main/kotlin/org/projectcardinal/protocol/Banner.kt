package org.projectcardinal.protocol

import com.google.gson.JsonObject

/** Presentation only. Arrival packets never authorize travel or grant access. */
data class Banner(val kind:String,val title:String,val recommended:Int?=null,val floor:Int?=null) {
    init {
        require(kind in setOf("area","floor","announcement","gate"))
        require((kind=="gate" && title.isEmpty()) || (kind!="gate" && title.isNotBlank()))
        require(title.length <= (if(kind=="announcement") 300 else 80))
        require(title.none { it.isISOControl() || it=='§' })
        require(if(kind=="floor") floor!=null && floor in 1..100 else floor==null)
        require(recommended==null || (kind in setOf("area","floor") && recommended in 1..999999))
    }
    fun bytes()=JsonObject().apply {
        addProperty("v",1)
        addProperty("kind",kind)
        addProperty("title",title)
        recommended?.let { addProperty("recommended",it) }
        floor?.let { addProperty("floor",it) }
    }.toString().encodeToByteArray().also { require(it.size<=MAX) }

    companion object {
        const val CHANNEL="projectcardinal:banner"
        const val MAX=2048
        @JvmStatic fun read(json:JsonObject):Banner {
            fun str(key:String)=json.getAsJsonPrimitive(key).also { require(it.isString) }.asString
            fun number(key:String)=json.getAsJsonPrimitive(key)?.let { require(it.isNumber);it.asString.toInt() }
            require(number("v")==1)
            return Banner(str("kind"),str("title"),number("recommended"),number("floor"))
        }
        @JvmStatic fun announcement(text:String)=Banner("announcement",text)
        @JvmStatic fun area(name:String,recommended:Int?)=Banner("area",name,recommended)
        @JvmStatic fun gate()=Banner("gate","")
    }
}
