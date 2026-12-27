package org.projectcardinal.neuron

import net.minecraft.client.multiplayer.ServerData
import net.minecraft.client.multiplayer.resolver.ServerAddress

class Gateway(@Volatile var entry: Directory) : ServerData(entry.label, entry.address(), Type.OTHER) {
    @Volatile var link: Link? = null

    fun verified(): Boolean = link?.verified() == true

    fun expired(): Boolean = link?.expired(System.nanoTime()) != false

    fun allowsPack(url: String, hash: String): Boolean = link?.allowsPack(url, hash) == true

    init {
        setResourcePackStatus(ServerPackStatus.ENABLED)
    }

    fun matches(address: ServerAddress): Boolean = entry.host.equals(address.host, ignoreCase = true) && entry.port == address.port && (entry.address() == ip)
}
