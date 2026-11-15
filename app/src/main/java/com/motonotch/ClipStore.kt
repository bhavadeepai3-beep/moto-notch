package com.motonotch

import android.content.Context
import java.io.File

/** Keeps the last few clipboard items, encrypted on this phone. */
object ClipStore {
    const val MAX_ITEMS = 5

    class Item(val image: Boolean, val data: ByteArray)

    private fun dir(c: Context) = File(c.filesDir, "clips").apply { mkdirs() }

    fun add(c: Context, image: Boolean, bytes: ByteArray) {
        val last = list(c).firstOrNull()
        if (last != null && last.image == image && last.data.contentEquals(bytes)) return
        val f = File(dir(c), "${System.currentTimeMillis()}_${if (image) "i" else "t"}.bin")
        f.writeBytes(Crypto.encrypt(bytes))
        dir(c).listFiles()?.sortedByDescending { it.name }?.drop(MAX_ITEMS)?.forEach { it.delete() }
    }

    fun list(c: Context): List<Item> =
        dir(c).listFiles()?.sortedByDescending { it.name }?.mapNotNull { f ->
            try {
                Item(f.name.endsWith("_i.bin"), Crypto.decrypt(f.readBytes()))
            } catch (e: Exception) {
                null
            }
        } ?: emptyList()

    fun clear(c: Context) {
        dir(c).listFiles()?.forEach { it.delete() }
    }
}
