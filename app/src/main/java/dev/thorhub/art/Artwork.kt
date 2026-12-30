package dev.thorhub.art

import android.content.Context
import android.graphics.drawable.Drawable
import android.content.ComponentName
import android.util.LruCache
import coil.ImageLoader
import coil.memory.MemoryCache
import kotlinx.coroutines.*

class Artwork(private val app:Context) {
    val loader=ImageLoader.Builder(app).memoryCache {
        MemoryCache.Builder(app).maxSizeBytes(minOf(32L*1024*1024,Runtime.getRuntime().maxMemory()/8).toInt()).build()
    }.build()
    private val icons=LruCache<String,Drawable>(40)
    suspend fun icon(id:String)=withContext(Dispatchers.IO) {
        icons.get(id) ?: runCatching {
            app.packageManager.getActivityIcon(ComponentName.unflattenFromString(id)!!).also { icons.put(id,it) }
        }.getOrNull()
    }
}
