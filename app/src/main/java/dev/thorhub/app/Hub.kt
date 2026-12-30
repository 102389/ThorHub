package dev.thorhub.app

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.*
import androidx.room.Room
import dev.thorhub.art.Artwork
import dev.thorhub.library.*
import dev.thorhub.navigation.*
import dev.thorhub.players.apps
import dev.thorhub.storage.scan
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private val Application.settings by preferencesDataStore("settings")
data class Options(val swap:Boolean=false,val columns:Int=4,val roots:Set<String> = emptySet(),val accent:Int=0,val defaults:Map<String,String> = emptyMap())
data class Shelf(val tab:Int=0,val query:String="",val id:String="",val menu:Boolean=false)
data class Screen(val shelf:Shelf,val options:Options,val items:List<Game>,val choices:Map<String,Choice>,val index:Int){
    val selected get()=items.getOrNull(index)
}
val tabs=listOf("Games","Apps","Stars","Recent","Demo")
private val demo=List(100){ i ->
    val titles=listOf("Orbit Drift","Glass Harbor","Wild Circuit","Ember Peak","Neon Dusk","Starbound Bay","Night Relay","Polar Run","Solar Vale","Quiet Moon")
    Game("demo$i",titles[i%10]+if(i<10) "" else " "+(i/10+1),"Demo")
}
class Hub(private val app:Application):AndroidViewModel(app) {
    val art=Artwork(app)
    private val db=Room.databaseBuilder(app,Catalog::class.java,"library.db").build()
    private val repo=db.library()
    private val columns=intPreferencesKey("columns")
    private val swap=booleanPreferencesKey("swap")
    private val roots=stringSetPreferencesKey("roots")
    private val accent=intPreferencesKey("accent")
    private val last=stringPreferencesKey("last")
    private val section=intPreferencesKey("tab")
    private val opts=app.settings.data.map { p ->
        Options(p[swap]?:false,p[columns]?:4,p[roots]?:emptySet(),p[accent]?:0,
            p.asMap().entries.filter { it.key.name.startsWith("default.") }.associate { it.key.name.removePrefix("default.") to it.value.toString() })
    }
    val installed=MutableStateFlow<List<Game>>(emptyList())
    val busy=MutableStateFlow(false)
    val notices=MutableSharedFlow<String>(extraBufferCapacity=8)
    private val shelf=MutableStateFlow(Shelf())
    private val choices=repo.choices().map { list->list.associateBy { it.id } }
    private val catalog=combine(repo.games(),installed,choices){ games,apps,prefs ->
        val all=games+apps
        val favorites=all.filter { prefs[it.id]?.favorite==true }
        val recent=all.filter { (prefs[it.id]?.last?:0)>0 }.sortedByDescending { prefs[it.id]?.last }
        listOf(games,apps,favorites,recent,demo) to prefs
    }.flowOn(Dispatchers.Default)
    private val pages=combine(catalog,shelf.map { it.tab to it.query }.distinctUntilChanged()){ data,filter ->
        val list=data.first[filter.first]
        val rows=if(filter.second.isBlank()) list else list.filter { it.title.contains(filter.second,true)||it.system.contains(filter.second,true) }
        Triple(rows,data.second,rows.withIndex().associate { it.value.id to it.index })
    }.flowOn(Dispatchers.Default)
    val screen=combine(pages,shelf,opts){ page,s,o ->
        Screen(s,o,page.first,page.second,page.third[s.id]?:0)
    }.stateIn(viewModelScope,SharingStarted.Eagerly,Screen(Shelf(),Options(),emptyList(),emptyMap(),0))

    init {
        viewModelScope.launch {
            val p=app.settings.data.first()
            if(shelf.value==Shelf()) shelf.value=Shelf(tab=p[section]?:if(p[roots].isNullOrEmpty()) 1 else 0,id=p[last].orEmpty())
        }
    }
    fun refreshApps(){ viewModelScope.launch { installed.value=withContext(Dispatchers.IO){ apps(app) } } }
    fun notice(msg:String){ notices.tryEmit(msg) }
    fun tab(n:Int){ shelf.value=Shelf(tab=n.mod(tabs.size)) }
    fun search(q:String){ shelf.update { it.copy(query=q,id="") } }
    fun select(g:Game){ shelf.update { it.copy(id=g.id) } }
    fun menu(show:Boolean){ shelf.update { it.copy(menu=show) } }
    fun persist(){
        val s=shelf.value
        viewModelScope.launch { app.settings.edit { it[last]=s.id; it[section]=s.tab } }
    }
    fun configure(key:String){ viewModelScope.launch {
        app.settings.edit { p -> when(key){
            "swap" -> p[swap]=!(p[swap]?:false)
            "columns" -> p[columns]=when(p[columns]?:4){ 4->5;5->3;else->4 }
            "color" -> p[accent]=((p[accent]?:0)+1)%3
            else -> Unit
        } }
    } }
    fun defaultPlayer(system:String,name:String){ viewModelScope.launch {
        app.settings.edit { it[stringPreferencesKey("default."+system)]=name }
    } }
    fun change(g:Game,transform:(Choice)->Choice){
        val value=screen.value.choices[g.id]?:Choice(g.id)
        viewModelScope.launch { repo.save(transform(value)) }
    }
    fun remember(uri:Uri):Boolean=try {
        app.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION); true
    } catch(e:SecurityException){ notice("Choose a local folder or file with persistent access");false }
    fun scanRoots(list:Set<String>){
        if(list.isEmpty()){ notice("Add a games folder first");return }
        if(!busy.compareAndSet(false,true))return
        viewModelScope.launch {
            try {
                for(root in list){
                    try {
                        val games=scan(app.contentResolver,root)
                        if(games.isEmpty()){ notice("No supported games found. Kept your existing library.");continue }
                        repo.publish(root,games)
                        app.settings.edit { it[roots]=it[roots].orEmpty()+root }
                        tab(0)
                        notice("Indexed "+games.size+" games")
                    } catch(e:CancellationException){ throw e }
                    catch(e:Exception){ notice("Scan failed. Check storage access and reconnect the folder.") }
                }
            } finally { busy.value=false }
        }
    }
    override fun onCleared(){ art.loader.shutdown(); db.close() }
}
