package dev.thorhub.ui

import android.content.ComponentName
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import dev.thorhub.app.*
import dev.thorhub.library.Game
import dev.thorhub.navigation.Action

private val Ink=Color(0xff0c0e19)
private val Panel=Color(0xff1b1e30)
private val Fog=Color(0xffacb3cc)
private val tones=listOf(Color(0xff80f0d4),Color(0xffbba5ff),Color(0xffffba87))
private val palette=listOf(0xff7562e4,0xff257c95,0xffc55268,0xff4a76c7,0xffb26345,0xff448778)
private val round=RoundedCornerShape(16.dp)

@Composable fun SurfaceUI(host:MainActivity,dual:Boolean,secondary:Boolean){
    val hub=host.hub
    val s by hub.screen.collectAsStateWithLifecycle()
    val accent=tones[s.options.accent]
    val details=dual && (secondary==s.options.swap)
    MaterialTheme(colorScheme=darkColorScheme(primary=accent,surface=Panel,background=Ink,onBackground=Color.White)){
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xff1b1833),Ink,Ink))).safeDrawingPadding()){
            if(details) Hero(hub,s,accent,Modifier.fillMaxSize())
            else BoxWithConstraints(Modifier.fillMaxSize()){
                val split=!dual && maxWidth>=700.dp && maxHeight>=300.dp
                Row(Modifier.fillMaxSize().padding(12.dp),horizontalArrangement=Arrangement.spacedBy(16.dp)){
                    if(split) Hero(hub,s,accent,Modifier.weight(.42f).fillMaxHeight())
                    Grid(host,s,accent,dual,Modifier.weight(.58f))
                }
            }
            if(!secondary){
                BackHandler { host.action(Action.Back) }
                if(s.shelf.menu) OptionsDialog(host,s,dual)
            }
        }
    }
}

@Composable private fun Hero(hub:Hub,s:Screen,accent:Color,modifier:Modifier){
    val g=s.selected
    Box(modifier.clip(round).background(Panel)){
        if(g!=null) Cover(hub,g,s.choices[g.id]?.art.orEmpty(),Modifier.fillMaxSize(),true)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(.28f),Color.Transparent,Ink.copy(.97f)))))
        Column(Modifier.fillMaxSize().padding(24.dp),verticalArrangement=Arrangement.SpaceBetween){
            Text("ϟ   THORHUB     /     "+tabs[s.shelf.tab].uppercase(),color=Color.White,letterSpacing=2.sp,fontSize=12.sp,fontWeight=FontWeight.Bold)
            Column {
                Text(g?.system?.uppercase()?:"LIBRARY",color=accent,fontWeight=FontWeight.Bold,letterSpacing=2.sp)
                Text(g?.title?:"Choose a game",fontSize=32.sp,lineHeight=36.sp,maxLines=2,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Bold,color=Color.White)
                if(g!=null) Text("${s.index+1}   /   ${s.items.size}",color=Fog)
            }
        }
    }
}

@Composable private fun Grid(host:MainActivity,s:Screen,accent:Color,dual:Boolean,modifier:Modifier){
    val hub=host.hub
    val busy by hub.busy.collectAsStateWithLifecycle()
    val state=rememberLazyGridState()
    LaunchedEffect(s.index,s.shelf.tab,s.items.size,s.options.columns){
        if(s.items.isNotEmpty()) {
            val visible=state.layoutInfo.visibleItemsInfo.firstOrNull { it.index==s.index }
            if(visible==null||visible.offset.y<0||visible.offset.y+visible.size.height>state.layoutInfo.viewportEndOffset)
                state.scrollToItem(s.index)
        }
    }
    Column(modifier.fillMaxHeight()){
        Row(verticalAlignment=Alignment.CenterVertically){
            Text("ϟ  ThorHub",color=accent,fontWeight=FontWeight.Bold,fontSize=19.sp,modifier=Modifier.weight(1f),maxLines=1)
            if(dual) Link("X  Swap"){host.action(Action.Swap)}
            Link("Y  Options"){hub.menu(true)}
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            tabs.forEachIndexed { i,name->
                val on=i==s.shelf.tab
                Text(name,modifier=Modifier.clip(round).background(if(on)accent else Color.Transparent).clickable { hub.tab(i) }.padding(horizontal=7.dp,vertical=7.dp),color=if(on)Ink else Fog,fontSize=12.sp,fontWeight=FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(8.dp))
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(s.items.isEmpty()){
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Text(when {
                    s.shelf.query.isNotBlank()->"No matches"
                    s.shelf.tab==2->"Star a game in Options"
                    s.shelf.tab==3->"Your recent launches will appear here"
                    else->"Add games to your library"
                },color=Color.White,fontSize=17.sp)
                if(s.shelf.query.isNotEmpty()) Link("Clear search"){ hub.search("") }
                Button(onClick=host::pickFolder,enabled=!busy){Text("Choose folder")}
                Link("Explore 100 demo tiles"){hub.tab(4)}
            }
        } else LazyVerticalGrid(GridCells.Fixed(s.options.columns),Modifier.weight(1f),state=state,
            verticalArrangement=Arrangement.spacedBy(7.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)){
            itemsIndexed(s.items,key={_,g->g.id}) { i,g->
                val on=i==s.index
                val scale by animateFloatAsState(if(on)1f else .94f,label="focus")
                val c=s.choices[g.id]
                Column(Modifier.graphicsLayer { scaleX=scale;scaleY=scale }.clip(round)
                    .background(if(on)accent else Panel).clickable { if(on)host.open(g) else hub.select(g) }.padding(3.dp)){
                    Box(Modifier.fillMaxWidth().aspectRatio(1.22f).clip(RoundedCornerShape(13.dp))){
                        Cover(hub,g,c?.art.orEmpty(),Modifier.fillMaxSize(),false)
                        if(c?.favorite==true) Text("★",Modifier.padding(5.dp),color=Color(0xffffe085))
                    }
                    Text(g.title,Modifier.padding(horizontal=4.dp,vertical=3.dp),color=if(on)Ink else Color.White,fontSize=11.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
            }
        }
        Row(verticalAlignment=Alignment.CenterVertically){
            Text(s.selected?.title?:"ThorHub  ·  Alpha 01",Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis,color=Fog,fontSize=12.sp)
            if(s.selected!=null) Link(if(s.selected?.system=="Demo")"A  Sample" else "A  Open"){host.action(Action.Open)}
        }
    }
}

@Composable private fun Link(label:String,click:()->Unit){
    Text(label,Modifier.clip(round).clickable(onClick=click).padding(8.dp),fontSize=12.sp,fontWeight=FontWeight.Medium,color=MaterialTheme.colorScheme.primary)
}

@Composable private fun Cover(hub:Hub,g:Game,art:String,modifier:Modifier,hero:Boolean){
    val seed=g.title.hashCode().ushr(1)
    val tone=Color(palette[seed%palette.size])
    Box(modifier.background(Brush.linearGradient(listOf(tone,tone.copy(.32f),Ink))),contentAlignment=Alignment.Center){
        if(g.system=="Android" && art.isEmpty()){
            val icon by produceState<android.graphics.drawable.Drawable?>(null,g.id){value=hub.art.icon(g.id)?.constantState?.newDrawable()}
            AsyncImage(model=icon,contentDescription=null,imageLoader=hub.art.loader,modifier=Modifier.fillMaxSize(if(hero).38f else .66f))
        } else {
            Canvas(Modifier.fillMaxSize()){
                val w=size.width;val h=size.height
                val sun=Offset(w*(.3f+seed%5*.1f),h*.39f)
                drawCircle(Color(0xffffe0ac),minOf(w,h)*.19f,sun)
                for(i in 0..2){
                    val p=Path()
                    p.moveTo(0f,h)
                    for(j in 0..8) p.lineTo(w*j/8,h*(.37f+.14f*i+((seed shr (j+i))%9)*.027f))
                    p.lineTo(w,h);p.close()
                    drawPath(p,Ink.copy(.38f+i*.21f))
                }
            }
            if(!hero) Text(g.system,Modifier.align(Alignment.BottomStart).padding(6.dp),fontSize=10.sp,color=Color.White,fontWeight=FontWeight.Bold)
        }
        if(art.isNotEmpty())AsyncImage(model=art,imageLoader=hub.art.loader,contentDescription=null,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize())
    }
}

@Composable private fun OptionsDialog(host:MainActivity,s:Screen,dual:Boolean){
    val hub=host.hub
    val g=s.selected
    val c=s.choices[g?.id]
    var q by remember { mutableStateOf(s.shelf.query) }
    var picker by remember { mutableIntStateOf(0) }
    val installed by hub.installed.collectAsStateWithLifecycle()
    AlertDialog(onDismissRequest={hub.menu(false)},title={Text(if(picker==0)"Options" else "Choose player")},text={
        Column(Modifier.verticalScroll(rememberScrollState())){
            if(picker!=0 && g!=null){
                fun use(pkg:String){
                    if(picker==1)hub.change(g){it.copy(player=pkg)} else hub.defaultPlayer(g.system,pkg)
                    picker=0
                }
                Text("Only apps that accept this file type will work.")
                TextButton(onClick={use("")}){Text(if(picker==1)"Use platform default" else "Android chooser")}
                installed.forEach { app->
                    TextButton(onClick={use(ComponentName.unflattenFromString(app.id)!!.packageName)}){Text(app.title)}
                }
            } else {
                OutlinedTextField(q,{q=it},singleLine=true,label={Text("Search current tab")})
                TextButton(onClick={hub.search(q);hub.menu(false)}){Text("Apply search")}
                if(g!=null && g.system!="Demo"){
                    Text(g.title,maxLines=1,overflow=TextOverflow.Ellipsis)
                    TextButton(onClick={hub.change(g){it.copy(favorite=!it.favorite)};hub.menu(false)}){Text(if(c?.favorite==true)"Remove star" else "★  Star this item")}
                    TextButton(onClick={host.pickImage(g)}){Text("Choose artwork")}
                    if(!c?.art.isNullOrEmpty())TextButton(onClick={hub.change(g){it.copy(art="")}}){Text("Reset artwork")}
                    if(g.system!="Android"){
                        TextButton(onClick={picker=1}){Text("Game player · "+c?.player.orEmpty().ifBlank{"Default"})}
                        TextButton(onClick={picker=2}){Text(g.system+" player · "+s.options.defaults[g.system].orEmpty().ifBlank{"Android"})}
                    }
                }
                HorizontalDivider()
                TextButton(onClick=host::pickFolder){Text("Add games folder")}
                TextButton(onClick={hub.scanRoots(s.options.roots);hub.menu(false)}){Text("Rescan folders")}
                TextButton(onClick={hub.configure("columns")}){Text("Grid · ${s.options.columns} columns")}
                TextButton(onClick={hub.configure("color")}){Text("Change accent")}
                TextButton(onClick=host::chooseDisplay){Text("Select second screen")}
                if(dual) TextButton(onClick={hub.configure("swap")}){Text("Swap screens")}
                Text("L / R  Change tab     •     B  Back",fontSize=12.sp)
            }
        }
    },confirmButton={TextButton(onClick={if(picker!=0)picker=0 else hub.menu(false)}){Text("Done")}})
}
