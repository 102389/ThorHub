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
    @Query("DELETE FROM Game WHERE root=:root") suspend fun clear(root:String)
    @Upsert suspend fun add(games:List<Game>)
    @Transaction suspend fun publish(root:String, games:List<Game>) {
        clear(root)
        games.chunked(200).forEach { add(it) }
    }
}
@Database(entities=[Game::class,Choice::class],version=1,exportSchema=false)
abstract class Catalog:RoomDatabase() { abstract fun library():Library }
