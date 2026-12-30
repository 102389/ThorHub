package dev.thorhub
import dev.thorhub.navigation.*
import org.junit.Assert.assertEquals
import org.junit.Test
class NavigationTest {
    @Test fun edges(){
        assertEquals(0,move(0,0,4,Action.Down))
        assertEquals(0,move(0,7,4,Action.Left))
        assertEquals(6,move(3,7,4,Action.Down))
        assertEquals(3,move(8,100,5,Action.Up))
    }
    @Test fun files(){
        assertEquals("GBA",platform("hello.World.GbA"))
        assertEquals(null,platform("game.nds.txt"))
        assertEquals("Disc",platform("disk.iso"))
    }
}
