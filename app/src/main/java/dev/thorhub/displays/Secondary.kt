package dev.thorhub.displays

import android.app.Presentation
import android.content.Context
import android.view.*
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

class Secondary(host:ComponentActivity, display:Display, private val keys:(KeyEvent)->Boolean,
                private val motion:(MotionEvent)->Boolean):Presentation(host,display) {
    val view=ComposeView(context)
    init {
        window!!.decorView.apply {
            setViewTreeLifecycleOwner(host)
            setViewTreeViewModelStoreOwner(host)
            setViewTreeSavedStateRegistryOwner(host)
        }
        setContentView(view)
    }
    override fun dispatchKeyEvent(event:KeyEvent)=keys(event)||super.dispatchKeyEvent(event)
    override fun dispatchGenericMotionEvent(event:MotionEvent)=motion(event)||super.dispatchGenericMotionEvent(event)
}
