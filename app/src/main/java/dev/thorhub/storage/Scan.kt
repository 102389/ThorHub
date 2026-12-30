package dev.thorhub.storage

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract as D
import dev.thorhub.library.Game
import dev.thorhub.navigation.platform
import kotlinx.coroutines.*

suspend fun scan(resolver:ContentResolver, root:String):List<Game> = withContext(Dispatchers.IO) {
    val tree=Uri.parse(root)
    val queue=ArrayDeque<String>()
    queue.add(D.getTreeDocumentId(tree))
    val seen=hashSetOf<String>()
    val result=mutableListOf<Game>()
    val columns=arrayOf(D.Document.COLUMN_DOCUMENT_ID,D.Document.COLUMN_DISPLAY_NAME,D.Document.COLUMN_MIME_TYPE)
    while(queue.isNotEmpty()) {
        ensureActive()
        val id=queue.removeFirst()
        if(!seen.add(id)) continue
        val children=D.buildChildDocumentsUriUsingTree(tree,id)
        checkNotNull(resolver.query(children,columns,null,null,null)).use { c ->
            check(!c.extras.getBoolean(D.EXTRA_LOADING) && !c.extras.containsKey(D.EXTRA_ERROR))
            while(c.moveToNext()){
                ensureActive()
                val child=c.getString(0) ?: continue
                val name=c.getString(1) ?: continue
                if(c.getString(2)==D.Document.MIME_TYPE_DIR) { queue.add(child); continue }
                val system=platform(name) ?: continue
                result.add(Game(D.buildDocumentUriUsingTree(tree,child).toString(),name.substringBeforeLast('.'),system,root))
            }
        }
    }
    result
}
