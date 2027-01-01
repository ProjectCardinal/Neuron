package org.projectcardinal.protocol

import com.google.gson.JsonObject

data class FloorRules(val floor:Int, val atlas:Boolean, val chat:Boolean, val social:Boolean,
                      val publishing:Boolean, val shader:String) {
    companion object {
        val OPEN=FloorRules(1,true,true,true,true,"none")
        val WAIT=FloorRules(0,false,false,false,false,"none")
        @JvmStatic fun read(json:JsonObject):FloorRules {
            fun flag(name:String)=json.getAsJsonPrimitive(name).also { require(it.isBoolean) }.asBoolean
            fun number(name:String)=json.getAsJsonPrimitive(name).also { require(it.isNumber) }.asString.toInt()
            require(number("v")==1)
            val floor=number("floor")
            require(floor in 1..100)
            val shader=json.get("shader").asString
            require(shader in setOf("none","greyscale","black_white"))
            return FloorRules(floor,flag("atlas"),flag("chat"),flag("social"),flag("publishing"),shader)
        }
    }
}
