package dev.thorhub.app

import android.content.*
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Bundle
import android.view.*
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import dev.thorhub.displays.Secondary
import dev.thorhub.library.Game
import dev.thorhub.navigation.*
import dev.thorhub.players.viewGame
import dev.thorhub.ui.SurfaceUI
import kotlinx.coroutines.*

class MainActivity:ComponentActivity(),DisplayManager.DisplayListener {
    val hub:Hub by viewModels()
    private val dm by lazy { getSystemService(DisplayManager::class.java)!! }
    private var second:Secondary?=null
    private var dual by mutableStateOf(false)
    private var launching=false
    private var chosenDisplay:Int?=null
    private var asked=false
    private fun targets()=dm.displays.filter {
        it.displayId!=display?.displayId && it.isValid && it.state==Display.STATE_ON
    }
    fun chooseDisplay(){
        hub.menu(false)
        val screens=targets()
        if(screens.isEmpty()){hub.notice("No other active display detected");return}
        asked=true
        android.app.AlertDialog.Builder(this)
            .setTitle("Show ThorHub on a second screen?")
            .setItems((screens.map { it.name+" · "+it.displayId }+"Single screen").toTypedArray()){_,index->
                chosenDisplay=screens.getOrNull(index)?.displayId
                attach()
            }.show()
    }
    private var held:Action?=null
    private var artworkId:String?=null
    private val folder=registerForActivityResult(OpenDocumentTree()){ u ->
        if(u!=null && hub.remember(u)) hub.scanRoots(setOf(u.toString()))
    }
    private val image=registerForActivityResult(OpenDocument()){ u ->
        val game=hub.screen.value.items.find { it.id==artworkId }
        if(u!=null && game!=null && hub.remember(u)) hub.change(game){ it.copy(art=u.toString()) }
    }
    fun pickFolder(){ hub.menu(false);folder.launch(null) }
    fun pickImage(game:Game){ artworkId=game.id;hub.menu(false);image.launch(arrayOf("image/*")) }
    override fun onCreate(saved:Bundle?){
        super.onCreate(saved)
        artworkId=saved?.getString("artwork")
        lifecycleScope.launch { hub.notices.collect { Toast.makeText(this@MainActivity,it,Toast.LENGTH_SHORT).show() } }
        setContent { SurfaceUI(this,dual,false) }
    }
    override fun onSaveInstanceState(out:Bundle){
        out.putString("artwork",artworkId)
        super.onSaveInstanceState(out)
    }
    override fun onStart(){
        super.onStart()
        dm.registerDisplayListener(this,null)
        attach()
    }
    override fun onResume(){
        super.onResume()
        launching=false
        hub.refreshApps()
        attach()
    }
    override fun onPause(){ held=null;hub.persist();super.onPause() }
    override fun onStop(){ dm.unregisterDisplayListener(this);detach();super.onStop() }
    override fun onDisplayAdded(id:Int)=attach()
    override fun onDisplayChanged(id:Int)=attach()
    override fun onDisplayRemoved(id:Int){
        if(id==chosenDisplay){chosenDisplay=null;asked=false}
        attach()
    }
    private fun detach(){ val old=second;second=null;dual=false;old?.dismiss() }
    private fun attach(){
        if(launching||isFinishing)return
        if(!asked && targets().isNotEmpty() && !isDestroyed){
            chooseDisplay()
            return
        }
        val target=targets().firstOrNull { it.displayId==chosenDisplay }
        if(target==null){detach();return}
        if(second?.display?.displayId==target.displayId && second?.isShowing==true)return
        detach()
        try {
            val p=Secondary(this,target,::key,::motion)
            p.view.setContent { SurfaceUI(this,true,true) }
            p.setOnDismissListener { if(second===p){second=null;dual=false} }
            p.show()
            second=p;dual=true
        } catch(e:RuntimeException){ detach();hub.notice("Using single screen mode") }
    }
    fun open(game:Game){
        if(launching)return
        hub.select(game)
        if(game.system=="Demo"){hub.notice("Sample tile • Add a folder to play games");return}
        val s=hub.screen.value
        val player=s.choices[game.id]?.player.orEmpty().ifEmpty { s.options.defaults[game.system].orEmpty() }
        launching=true
        lifecycleScope.launch {
        try {
            val intent=viewGame(game,player)
            if(game.system!="Android") withContext(Dispatchers.IO) {
                checkNotNull(contentResolver.openFileDescriptor(Uri.parse(game.id),"r")).close()
            }
            if(!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)){
                launching=false
                return@launch
            }
            detach()
            startActivity(intent)
            hub.change(game){it.copy(last=System.currentTimeMillis())}
        } catch(e:CancellationException){throw e}
        catch(e:Exception){
            launching=false;attach()
            hub.notice("Can't launch. Check file access or choose a compatible app in Options.")
        }
    }
    }
    fun action(a:Action){
        val s=hub.screen.value
        when(a){
            Action.Swap -> if(dual)hub.configure("swap") else hub.notice("One screen connected")
            Action.Options -> hub.menu(true)
            Action.Previous -> hub.tab(s.shelf.tab-1)
            Action.Next -> hub.tab(s.shelf.tab+1)
            Action.Open -> s.selected?.let(::open)?:pickFolder()
            Action.Back -> if(s.shelf.query.isNotEmpty())hub.search("") else if(s.shelf.tab!=0)hub.tab(0) else moveTaskToBack(true)
            else -> s.items.getOrNull(move(s.index,s.items.size,s.options.columns,a))?.let(hub::select)
        }
    }
    private fun key(e:KeyEvent):Boolean{
        if(hub.screen.value.shelf.menu)return false
        val a=when(e.keyCode){
            KeyEvent.KEYCODE_DPAD_UP->Action.Up
            KeyEvent.KEYCODE_DPAD_DOWN->Action.Down
            KeyEvent.KEYCODE_DPAD_LEFT->Action.Left
            KeyEvent.KEYCODE_DPAD_RIGHT->Action.Right
            KeyEvent.KEYCODE_BUTTON_A,KeyEvent.KEYCODE_DPAD_CENTER,KeyEvent.KEYCODE_ENTER->Action.Open
            KeyEvent.KEYCODE_BUTTON_B->Action.Back
            KeyEvent.KEYCODE_BUTTON_X->Action.Swap
            KeyEvent.KEYCODE_BUTTON_Y,KeyEvent.KEYCODE_BUTTON_START->Action.Options
            KeyEvent.KEYCODE_BUTTON_L1->Action.Previous
            KeyEvent.KEYCODE_BUTTON_R1->Action.Next
            else->return false
        }
        if(e.action==KeyEvent.ACTION_DOWN && (e.repeatCount==0||a.ordinal<4))action(a)
        return true
    }
    private fun motion(e:MotionEvent):Boolean{
        if(!e.isFromSource(InputDevice.SOURCE_JOYSTICK)||hub.screen.value.shelf.menu)return false
        val x=e.getAxisValue(MotionEvent.AXIS_X)
        val y=e.getAxisValue(MotionEvent.AXIS_Y)
        val next=when {
            x>.6f->Action.Right
            x<-.6f->Action.Left
            y>.6f->Action.Down
            y<-.6f->Action.Up
            kotlin.math.abs(x)<.35f && kotlin.math.abs(y)<.35f->null
            else->held
        }
        if(next!=held){held=next;next?.let(::action)}
        return next!=null
    }
    override fun dispatchKeyEvent(event:KeyEvent)=key(event)||super.dispatchKeyEvent(event)
    override fun dispatchGenericMotionEvent(event:MotionEvent)=motion(event)||super.dispatchGenericMotionEvent(event)
}
