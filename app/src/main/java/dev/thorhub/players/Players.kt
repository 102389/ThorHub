package dev.thorhub.players

import android.content.*
import android.net.Uri
import dev.thorhub.library.Game

fun apps(c:Context):List<Game> {
    val pm=c.packageManager
    val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent,0).filter { it.activityInfo.packageName!=c.packageName }
        .map { Game(ComponentName(it.activityInfo.packageName,it.activityInfo.name).flattenToString(),it.loadLabel(pm).toString(),"Android") }
        .distinctBy { it.id }.sortedBy { it.title.lowercase() }
}

fun viewGame(game:Game, player:String):Intent {
    if(game.system=="Android") return Intent.makeMainActivity(ComponentName.unflattenFromString(game.id)!!)
    return Intent(Intent.ACTION_VIEW,Uri.parse(game.id)).apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if(player.isNotBlank()) setPackage(player)
    }
}
