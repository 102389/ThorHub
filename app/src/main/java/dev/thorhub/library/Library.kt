package dev.thorhub.library

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity
data class Game(@PrimaryKey val id:String, val title:String, val system:String, val root:String="")
@Entity
data class Choice(@PrimaryKey val id:String, val favorite:Boolean=false, val last:Long=0, val art:String="", val player:String="")
@Dao
interface Library {
    @Query("SELECT * FROM Game ORDER BY title COLLATE NOCASE,id") fun games():Flow<List<Game>>
    @Query("SELECT * FROM Choice") fun choices():Flow<List<Choice>>
    @Upsert suspend fun save(choice:Choice)
    @Query("SELECT * FROM Game WHERE root=:root") suspend fun byRoot(root:String):List<Game>
    @Query("DELETE FROM Game WHERE root=:root AND id IN (:ids)") suspend fun remove(root:String,ids:List<String>)
    @Upsert suspend fun add(games:List<Game>)
    @Transaction suspend fun publish(root:String, games:List<Game>) {
        require(games.isNotEmpty() && games.all { it.root == root })
        val previous=byRoot(root).associateBy { it.id }
        val incoming=games.associateBy { it.id }
        val changed=incoming.values.filter { previous[it.id] != it }
        val removed=previous.keys.filter { it !in incoming }
        changed.chunked(200).forEach { add(it) }
        removed.chunked(200).forEach { remove(root,it) }
    }
}
@Database(entities=[Game::class,Choice::class],version=1,exportSchema=false)
abstract class Catalog:RoomDatabase() { abstract fun library():Library }
