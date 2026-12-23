package app.genrix.offline

import android.content.ActivityNotFoundException
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel

import androidx.compose.animation.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.semantics.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextOverflow
import app.genrix.offline.R.drawable as I

private val typeface=FontFamily(
    Font(R.font.jakarta400),Font(R.font.jakarta500,FontWeight.Medium),
    Font(R.font.jakarta600,FontWeight.SemiBold), Font(R.font.jakarta700,FontWeight.Bold),
    Font(R.font.jakarta800,FontWeight.ExtraBold))
private val night=darkColorScheme(primary=Color(0xffc4baff),onPrimary=Color(0xff271551),
    secondary=Color(0xff7fe7c2), surface=Color(0xff11121b), background=Color(0xff11121b),
    surfaceVariant=Color(0xff20212e),onSurfaceVariant=Color(0xffb7bbcf),
    onSurface=Color(0xfff7f6ff),outlineVariant=Color(0xff343545))
private val day=lightColorScheme(primary=Color(0xff5941ce),onPrimary=Color.White,secondary=Color(0xff087452),
    background=Color.White,surface=Color.White,surfaceVariant=Color(0xfff5f6fa),
    onSurface=Color(0xff191929),onSurfaceVariant=Color(0xff65677b),outlineVariant=Color(0xffe8e8f0))
private val c @Composable get()=MaterialTheme.colorScheme
private val darkUI @Composable get()=c.surface.luminance()<.5f
private fun round(dp:Int)=RoundedCornerShape(dp.dp)
private val bold=FontWeight.Bold
private val heavy=FontWeight.ExtraBold
private val medium=FontWeight.Medium
private val strong=FontWeight.SemiBold
private val pages=listOf("Home","Chat","History","Settings")
private val icons=listOf(I.ic_house,I.ic_message_circle,I.ic_history,I.ic_settings_2)
private val halo=Color(0xff9378ff)
private val sky=Color(0xff7bd8f3)
private val rose=Color(0xfffcabb7)
private val leaf=Color(0xff6be3c0)

@Composable private fun Glyph(id:Int,label:String?=null,size:Int=22,ink:Color=c.onSurface) {
    Icon(painterResource(id),label,Modifier.size(size.dp),tint=ink)
}
@Composable private fun Tool(id:Int,label:String,enabled:Boolean=true,action:()->Unit) {
    IconButton(action,enabled=enabled) { Glyph(id,label,22,c.onSurface.copy(if(enabled)1f else .32f)) }
}
@Composable private fun Title(text:String,size:Int=27) {
    Text(text,fontSize=size.sp,lineHeight=(size+7).sp,fontWeight=heavy,letterSpacing=(-.75).sp)
}
@Composable private fun Hint(text:String,mod:Modifier=Modifier) {
    Text(text,mod,color=c.onSurfaceVariant,fontSize=13.sp,lineHeight=20.sp,fontWeight=medium)
}
@Composable private fun HaloBox(id:Int,color:Color) {
    Box(Modifier.size(44.dp).background(color.copy(.2f),round(15)),contentAlignment=Alignment.Center) {
        Glyph(id,size=21,ink=if(darkUI) Color.White else Color(0xff27283d))
    }
}
@Composable private fun Wordmark() {
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
        Image(painterResource(I.genrix),null,Modifier.size(34.dp).clip(round(11)))
        Text("Genrix",fontWeight=heavy,fontSize=24.sp,letterSpacing=(-.95).sp)
    }
}
@Composable private fun Badge() {
    Row(Modifier.background(leaf.copy(.15f),CircleShape).padding(horizontal=12.dp,vertical=7.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        Box(Modifier.size(7.dp).background(c.secondary,CircleShape))
        Text("Offline",fontSize=12.sp,color=c.secondary,fontWeight=bold)
    }
}
@Composable private fun HeroSurface(mod:Modifier,content:@Composable BoxScope.()->Unit) {
    Box(mod.clip(round(30)).background(Brush.linearGradient(
        if(darkUI) listOf(Color(0xff252039),Color(0xff242941),Color(0xff163944))
        else listOf(Color(0xfff3efff),Color(0xffe7e9ff),Color(0xffddf7ff))))
        .drawBehind {
            drawCircle(Brush.radialGradient(listOf(rose.copy(.31f),Color.Transparent),
                Offset(size.width*.65f,0f),size.width*.5f),size.width*.5f,Offset(size.width*.65f,0f))
        },content=content)
}

class MainActivity: ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs=getSharedPreferences("ui",MODE_PRIVATE)
        setContent {
            var dark by remember { mutableStateOf(prefs.getBoolean("dark",false)) }
            var motion by remember { mutableStateOf(prefs.getBoolean("motion",true)) }
            SideEffect {
                androidx.core.view.WindowCompat.getInsetsController(window,window.decorView).apply {
                    isAppearanceLightStatusBars=!dark
                    isAppearanceLightNavigationBars=!dark
                }
            }
            MaterialTheme(colorScheme=if(dark) night else day) {
                Surface(Modifier.fillMaxSize()) {
                    val vm:Chat=viewModel()
                    CompositionLocalProvider(Motion provides motion) {
                        ProvideTextStyle(TextStyle(fontFamily=typeface,fontSize=16.sp,lineHeight=23.sp,color=c.onSurface)) {
                            Box(Modifier.safeDrawingPadding().imePadding().fillMaxSize(),contentAlignment=Alignment.TopCenter) {
                                Column(Modifier.widthIn(max=620.dp).fillMaxSize()) {
                                    if(!vm.ready) ModelStore(vm) else Shell(vm,dark,motion,
                                        {dark=it;prefs.edit().putBoolean("dark",it).apply()},
                                        {motion=it;prefs.edit().putBoolean("motion",it).apply()})
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
@Composable private fun Notice(vm:Chat) {
    if(vm.error.isNotBlank()) Row(Modifier.fillMaxWidth().padding(horizontal=14.dp),verticalAlignment=Alignment.CenterVertically){
        Text(vm.error,Modifier.weight(1f),color=c.error,fontSize=13.sp)
        Tool(I.ic_x,"Dismiss"){vm.error=""}
    }
}

@Composable private fun Dock(page:Int,go:(Int)->Unit) {
    Row(Modifier.padding(horizontal=15.dp,vertical=10.dp).fillMaxWidth()
        .shadow(15.dp,round(29),ambientColor=Color(0xff9286bf),spotColor=Color(0xffa498ce))
        .background(c.surface,round(29)).border(1.dp,c.outlineVariant,round(29)).padding(7.dp)) {
        pages.forEachIndexed { i,title ->
            val selected=i==page
            val color by animateColorAsState(if(selected)c.primary else c.onSurfaceVariant,label="Selected tab")
            val fill by animateColorAsState(if(selected)c.primary.copy(.11f) else Color.Transparent,label="Highlight")
            Column(Modifier.weight(1f).clip(round(22)).background(fill).semantics {this.selected=selected}
                .clickable(role=Role.Tab){go(i)}.padding(vertical=8.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Glyph(icons[i],size=21,ink=color)
                Text(title,color=color,fontSize=11.sp,lineHeight=17.sp,fontWeight=if(selected)heavy else strong)
            }
        }
    }
}

@Composable private fun ColumnScope.Shell(vm:Chat,dark:Boolean,motion:Boolean,
        setDark:(Boolean)->Unit,setMotion:(Boolean)->Unit) {
    var page by rememberSaveable {mutableIntStateOf(0)}
    var confirm by rememberSaveable {mutableStateOf("")}
    var picker by rememberSaveable {mutableStateOf(false)}
    var focus by remember {mutableIntStateOf(0)}
    val context=LocalContext.current
    val cameraUri=remember {FileProvider.getUriForFile(context,"app.genrix.offline.camera",vm.capture)}
    val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) {
        if(it) {page=1;vm.attach(cameraUri,true)} else vm.capture.delete()
    }
    val gallery=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri->
        if(uri!=null) {page=1;vm.attach(uri)}
    }
    val keyboard=LocalSoftwareKeyboardController.current
    val navigate:(Int)->Unit={ keyboard?.hide(); focus=0; page=it }
    val start:(String)->Unit={ text ->
        if(!vm.busy) {
            vm.open()
            vm.draft=text
            page=1
            focus++
        }
    }
    val select:(String)->Unit={ key-> if(!vm.busy){vm.open(key);navigate(1)} }
    if(vm.showModels) { ModelStore(vm);return }
    val photoAction:()->Unit={
        if(vm.active.photos) picker=true else vm.browseModels("Select a Text + photos model to attach an image.")
    }
    BackHandler(page!=0) {navigate(0)}
    AnimatedContent(targetState=page,modifier=Modifier.fillMaxWidth().weight(1f),
        transitionSpec={
            if(motion) (fadeIn(tween(185))+slideInVertically(tween(215)){it/32}) togetherWith fadeOut(tween(100))
            else EnterTransition.None togetherWith ExitTransition.None
        },label="Pages") { dest ->
        when(dest) {
            0->Home(vm,navigate,start,select,photoAction)
            1->Conversation(vm,focus,{navigate(0)},{navigate(2)},{start("")},photoAction) {
                if(!vm.active.photos) vm.browseModels("Choose a photo model first.") else
                try { gallery.launch("image/*") }
                catch(e:ActivityNotFoundException) {vm.error="No gallery is available."}
            }
            2->History(vm,select,{confirm=it},{start("")})
            3->Preferences(vm,dark,motion,setDark,setMotion){vm.browseModels()}
        }
    }
    Notice(vm)
    if(page!=1) Dock(page,navigate)
    if(picker) Dialog(onDismissRequest={picker=false}) {
        Column(Modifier.fillMaxWidth().background(c.surface,round(28)).padding(20.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Title("Add a photo",22)
                Spacer(Modifier.weight(1f))
                Tool(I.ic_x,"Close"){picker=false}
            }
            Hint("Choose a photo to discuss on this device.")
            Spacer(Modifier.height(16.dp))
            listOf("Photo library","Take a photo").forEachIndexed {i,label->
                Row(Modifier.padding(vertical=4.dp).fillMaxWidth().clip(round(18)).background(c.surfaceVariant)
                    .clickable {
                        picker=false
                        try {if(i==0) gallery.launch("image/*") else camera.launch(cameraUri)}
                        catch(e:ActivityNotFoundException){vm.error="This action is unavailable on this phone."}
                    }.padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                    HaloBox(if(i==0) I.ic_image else I.ic_camera,if(i==0)halo else leaf)
                    Text(label,Modifier.padding(start=12.dp),fontSize=15.sp,fontWeight=bold)
                }
            }
        }
    }
    if(confirm.isNotEmpty()) AlertDialog(onDismissRequest={confirm=""},
        title={Title("Delete chat?",22)},
        text={Text("This removes the messages and attached photo copies from Genrix.",fontFamily=typeface)},
        confirmButton={TextButton({
            vm.delete(confirm)
            confirm=""
        }){Text("Remove",color=c.error)}},dismissButton={TextButton({confirm=""}){Text("Cancel")}})
}

@Composable private fun Home(vm:Chat,go:(Int)->Unit,start:(String)->Unit,select:(String)->Unit,attach:()->Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=20.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical=20.dp),verticalAlignment=Alignment.CenterVertically) {
            Wordmark();Spacer(Modifier.weight(1f));Badge();Tool(I.ic_download,"Models",!vm.busy){vm.browseModels()}
        }
        HeroSurface(Modifier.fillMaxWidth().heightIn(min=216.dp)) {
            BoxWithConstraints(Modifier.matchParentSize()) {
                Sculpture(Modifier.align(Alignment.CenterEnd).offset(x=6.dp,y=(-8).dp).size(maxWidth*.49f))
            }
            Column(Modifier.padding(22.dp)) {
                Text("What’s on\nyour mind?",fontSize=28.sp,fontWeight=heavy,lineHeight=35.sp,letterSpacing=(-1).sp)
                Spacer(Modifier.height(13.dp))
                Text("Private, on-device AI",fontSize=13.sp,fontWeight=medium,color=if(darkUI)c.onSurface else Color(0xff484965))
                Spacer(Modifier.height(19.dp))
                Row(Modifier.clip(CircleShape).background(Color(0xff1b1b31))
                    .clickable {if(vm.busy)go(1) else start("")}.padding(horizontal=18.dp,vertical=13.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text(if(vm.busy)"Open chat" else "New chat",color=Color.White,fontSize=14.sp,fontWeight=bold)
                    Glyph(I.ic_arrow_up_right,size=19,ink=Color.White)
                }
            }
        }
        Spacer(Modifier.height(24.dp));Title("Quick actions",20);Spacer(Modifier.height(13.dp))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            listOf("Photo\nchat","Write a\ncaption","Explain\nsimply").forEachIndexed {i,label->
                val tint=listOf(leaf,Color(0xffffb18e),halo)[i]
                Column(Modifier.weight(1f).clip(round(21)).background(tint.copy(if(darkUI).19f else .23f))
                    .clickable(enabled=!vm.busy) {when(i){
                        0->attach()
                        1->start("Write a short caption for ")
                        else->start("Explain in simple words: ")
                    }}.padding(horizontal=13.dp,vertical=15.dp)) {
                    Box(Modifier.size(35.dp).background(c.surface.copy(.78f),CircleShape),contentAlignment=Alignment.Center){
                        Glyph(listOf(I.ic_image,I.ic_pencil_line,I.ic_sparkles)[i],size=19)
                    }
                    Spacer(Modifier.height(15.dp))
                    Text(label,fontWeight=bold,fontSize=14.sp,lineHeight=19.sp,letterSpacing=(-.25).sp)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
            Title("Recent chats",20); Spacer(Modifier.weight(1f))
            TextButton({go(2)}){Text("View all",color=c.primary,fontFamily=typeface,fontSize=13.sp,fontWeight=bold)}
        }
        if(vm.history.isEmpty()) Row(Modifier.fillMaxWidth().clip(round(20)).background(c.surfaceVariant)
            .clickable{go(1)}.padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
            HaloBox(I.ic_messages_square,sky)
            Column(Modifier.weight(1f).padding(horizontal=13.dp)) {
                Text("Start a conversation",fontSize=15.sp,fontWeight=bold)
                Hint("Your chats will appear here.")
            }
            Glyph(I.ic_chevron_right,size=18)
        } else vm.history.take(3).forEach { row-> ChatRow(row,!vm.busy,select) }
        Spacer(Modifier.height(14.dp))
    }
}
@Composable private fun ChatRow(item:ThreadInfo,enabled:Boolean,select:(String)->Unit,delete:((String)->Unit)?=null) {
    Row(Modifier.fillMaxWidth().clip(round(14)).clickable(enabled=enabled){select(item.id)}
        .padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
        HaloBox(if(item.hasPhoto) I.ic_image else I.ic_message_circle,if(item.hasPhoto)leaf else halo)
        Column(Modifier.weight(1f).padding(horizontal=12.dp)) {
            Text(item.title,fontSize=15.sp,fontWeight=strong,maxLines=1,overflow=TextOverflow.Ellipsis)
            Hint(item.date)
        }
        if(delete!=null) Tool(I.ic_trash_2,"Delete chat",enabled){delete(item.id)}
        else Glyph(I.ic_chevron_right,size=18,ink=c.onSurfaceVariant)
    }
}
@Composable private fun History(vm:Chat,select:(String)->Unit,delete:(String)->Unit,new:()->Unit) {
    var query by rememberSaveable {mutableStateOf("")}
    Column(Modifier.fillMaxSize().padding(horizontal=20.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical=14.dp),verticalAlignment=Alignment.CenterVertically) {
            Title("History");Spacer(Modifier.weight(1f));Tool(I.ic_plus,"New chat",!vm.busy,new)
        }
        Row(Modifier.fillMaxWidth().background(c.surfaceVariant,round(18)).padding(horizontal=15.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Glyph(I.ic_search,size=20,ink=c.onSurfaceVariant)
            BasicTextField(query,{query=it},Modifier.weight(1f).padding(14.dp),singleLine=true,
                textStyle=LocalTextStyle.current.copy(fontSize=15.sp),cursorBrush=SolidColor(c.primary),
                decorationBox={if(query.isEmpty())Hint("Search chat titles");it()})
            if(query.isNotEmpty()) Tool(I.ic_x,"Clear search"){query=""}
        }
        Spacer(Modifier.height(16.dp))
        val matches=vm.history.filter {it.title.contains(query.trim(),ignoreCase=true)}
        if(matches.isEmpty()) {
            Spacer(Modifier.height(35.dp))
            Hint(if(query.isBlank())"No chats yet. Tap + to start one." else "No titles match your search.")
        } else LazyColumn {
            items(matches,key={it.id}) {entry-> ChatRow(entry,!vm.busy,select,delete);HorizontalDivider(color=c.outlineVariant)}
        }
    }
}
@Composable private fun Preferences(vm:Chat,dark:Boolean,motion:Boolean,
    setDark:(Boolean)->Unit,setMotion:(Boolean)->Unit,browse:()->Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=20.dp)) {
        Spacer(Modifier.height(21.dp));Title("Settings");Spacer(Modifier.height(24.dp))
        Title("Appearance",18)
        Column(Modifier.padding(vertical=14.dp).fillMaxWidth().background(c.surfaceVariant,round(23)).padding(17.dp)) {
            listOf("Dark mode","3D motion").forEachIndexed {i,label->
                val change=if(i==0)setDark else setMotion
                val on=if(i==0)dark else motion
                Row(Modifier.fillMaxWidth().heightIn(min=62.dp).clickable{change(!on)},verticalAlignment=Alignment.CenterVertically) {
                    Glyph(if(i==0) I.ic_moon else I.ic_sparkles,size=20,ink=c.primary)
                    Text(label,Modifier.weight(1f).padding(start=12.dp),fontSize=15.sp,fontWeight=strong)
                    Switch(checked=on,onCheckedChange=change)
                }
            }
        }
        Spacer(Modifier.height(7.dp));Title("Offline model",18)
        Column(Modifier.padding(vertical=14.dp).fillMaxWidth().border(1.dp,c.outlineVariant,round(23)).padding(18.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically){
                HaloBox(I.ic_zap,leaf)
                Column(Modifier.weight(1f).padding(start=12.dp)) {
                    Text(vm.active.name,fontWeight=bold)
                    Hint(bytesLabel(vm.active.size)+"  ·  "+vm.active.type)
                }
            }
            Spacer(Modifier.height(13.dp))
            Hint("Download another model or switch between the ones on your phone.")
            Button(browse,enabled=!vm.busy){Text("Hugging Face models",color=LocalContentColor.current,fontFamily=typeface)}
        }
        Row(Modifier.fillMaxWidth().padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f).padding(end=12.dp)){
                Text("Quick chat",fontWeight=bold)
                Hint("Use the last 2 turns instead of 5 to reduce processing.")
            }
            Switch(vm.quick,vm::toggleQuick)
        }
        Row(Modifier.padding(top=6.dp),verticalAlignment=Alignment.CenterVertically) {
            Glyph(I.ic_lock_keyhole,size=17,ink=c.secondary)
            Hint("Chats and photos stay on this phone.",Modifier.padding(start=10.dp))
        }
        Column(Modifier.fillMaxWidth().padding(vertical=23.dp),horizontalAlignment=Alignment.CenterHorizontally){
            Hint("Genrix Offline  ·  0.5.0")
            Text(buildAnnotatedString {
                append("Made by ")
                withStyle(SpanStyle(color=c.primary,fontWeight=heavy)){append("Syed Irrfan")}
            },fontFamily=typeface,fontSize=16.sp,fontWeight=medium,modifier=Modifier.padding(top=5.dp))
        }
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Conversation(vm:Chat,focus:Int,back:()->Unit,history:()->Unit,new:()->Unit,photo:()->Unit,library:()->Unit) {
    val requester=remember { FocusRequester() }
    val keyboard=LocalSoftwareKeyboardController.current
    LaunchedEffect(focus) {
        if(focus>0 && vm.turns.isEmpty() && vm.image==null){
            requester.requestFocus()
            keyboard?.show()
        }
    }
    val scroll=rememberLazyListState()
    val clip=LocalClipboardManager.current
    var follow by remember {mutableStateOf(true)}
    val floating=remember {mutableStateOf<android.graphics.Bitmap?>(null)}
    val recent=vm.turns.lastIndex
    LaunchedEffect(scroll){
        snapshotFlow {scroll.isScrollInProgress to scroll.canScrollForward}.collect { (active,more) ->
            if(active) follow=!more
        }
    }
    LaunchedEffect(recent,vm.generating){
        follow=true
        if(recent>=0)scroll.scrollToItem(recent,100000)
    }
    LaunchedEffect(vm.reply,scroll.layoutInfo.viewportEndOffset) {
        if(follow && recent>=0)scroll.scrollToItem(recent,100000)
    }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(
        if(darkUI)listOf(c.surface,Color(0xff1d2032),c.surface)
        else listOf(Color.White,Color(0xfff6f5ff),Color(0xfff0f9fc),Color.White)))) {
        Row(Modifier.fillMaxWidth().padding(horizontal=6.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically){
            Tool(I.ic_arrow_left,"Back home",action=back)
            Column(Modifier.weight(1f).clickable(enabled=!vm.busy){vm.browseModels()}.padding(start=4.dp)) {
                Text("Genrix",fontSize=20.sp,fontWeight=heavy,letterSpacing=(-.5).sp)
                Text("●  Offline  ·  "+vm.active.name+"  ▾",maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=12.sp,lineHeight=18.sp,fontWeight=bold,color=c.secondary)
            }
            Tool(I.ic_history,"Chat history",!vm.busy,history)
            Tool(I.ic_plus,"New chat",!vm.busy,new)
        }
        HorizontalDivider(color=c.outlineVariant.copy(.7f))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if(vm.turns.isEmpty()) Column(
                Modifier.align(Alignment.Center).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                horizontalAlignment=Alignment.CenterHorizontally) {
                Sculpture(Modifier.size(120.dp))
                Spacer(Modifier.height(13.dp));Title("How can I help?",25)
                Spacer(Modifier.height(7.dp));Hint("Ask a question or attach a photo.")
                if(vm.draft.isBlank() && vm.image==null){
                    Spacer(Modifier.height(20.dp))
                    listOf("Write a quick reply","Summarize my notes").forEachIndexed {i,label->
                        Row(Modifier.padding(vertical=4.dp).border(1.dp,c.outlineVariant,CircleShape)
                            .clip(CircleShape).background(c.surface.copy(.7f)).clickable {
                                vm.draft=if(i==0)"Write a friendly reply to: " else "Summarize these notes: "
                                requester.requestFocus();keyboard?.show()
                            }.padding(horizontal=16.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically,
                            horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                            Glyph(if(i==0) I.ic_pencil_line else I.ic_text_quote,size=17,ink=c.primary)
                            Text(label,fontWeight=strong,fontSize=14.sp)
                        }
                    }
                }
            } else LazyColumn(Modifier.fillMaxSize(),state=scroll,contentPadding=PaddingValues(17.dp)) {
                itemsIndexed(vm.turns) {index,turn->
                    val live=index==recent && vm.generating
                    val answer=if(live) vm.reply else turn.answer
                    val mine=RoundedCornerShape(24.dp,24.dp,6.dp,24.dp)
                    val theirs=RoundedCornerShape(7.dp,24.dp,24.dp,24.dp)
                    Column(Modifier.fillMaxWidth().padding(bottom=15.dp)) {
                        Box(Modifier.fillMaxWidth(.86f).align(Alignment.End),contentAlignment=Alignment.CenterEnd){
                            Column(Modifier.clip(mine).background(Brush.linearGradient(
                                if(darkUI)listOf(Color(0xff534284).copy(.81f),Color(0xff314b7d).copy(.88f))
                                else listOf(Color(0xffe2dbff).copy(.85f),Color(0xffd6e6ff).copy(.84f))))
                                .border(1.dp,halo.copy(.14f),mine).padding(horizontal=16.dp,vertical=13.dp)) {
                                if(turn.photo.isNotBlank()){
                                    val file=vm.photo(turn.photo)
                                    val bitmap=produceState<android.graphics.Bitmap?>(null,file,live) {
                                        value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                            BitmapFactory.decodeFile(file.path)
                                        }
                                    }.value
                                    if(bitmap!=null){
                                        Image(bitmap.asImageBitmap(),"Open sent photo",Modifier.heightIn(max=214.dp)
                                            .clip(round(15)).clickable {floating.value=bitmap})
                                        Spacer(Modifier.height(8.dp))
                                    }
                                }
                                SelectionContainer {Text(turn.question,fontWeight=medium,lineHeight=24.sp)}
                            }
                        }
                        Row(Modifier.padding(top=19.dp,bottom=9.dp),verticalAlignment=Alignment.CenterVertically,
                            horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            Image(painterResource(I.genrix),null,Modifier.size(24.dp).clip(round(8)))
                            Text("Genrix",fontSize=14.sp,fontWeight=bold)
                        }
                        Column(Modifier.widthIn(max=490.dp).clip(theirs).background(c.surface.copy(if(darkUI).68f else .82f))
                            .border(1.dp,c.outlineVariant.copy(.87f),theirs).padding(horizontal=16.dp,vertical=14.dp)) {
                            if(live && answer.isBlank()) Row(verticalAlignment=Alignment.CenterVertically,
                                horizontalArrangement=Arrangement.spacedBy(12.dp)){
                                CircularProgressIndicator(Modifier.size(16.dp),strokeWidth=2.dp)
                                Hint(if(turn.photo.isBlank())"Thinking…" else "Reading photo…")
                            }
                            if(answer.isNotBlank()) SelectionContainer {Text(remember(answer,live){styled(answer,live)},lineHeight=25.sp)}
                            if(turn.note.isNotBlank()) Hint(turn.note)
                            if(!live && answer.isBlank() && turn.note.isBlank())Hint("Reply interrupted. Tap retry.")
                        }
                        if(!live) Row(verticalAlignment=Alignment.CenterVertically) {
                            if(answer.isNotBlank()) Tool(I.ic_copy,"Copy answer"){clip.setText(AnnotatedString(answer))}
                            if(index==recent) Tool(I.ic_refresh_cw,"Retry answer",!vm.busy){vm.send(true)}
                        }
                    }
                }
            }
            if(vm.busy && !vm.generating) CircularProgressIndicator(Modifier.align(Alignment.BottomCenter).padding(8.dp).size(22.dp))
        }
        Column(Modifier.padding(horizontal=14.dp,vertical=8.dp).fillMaxWidth()
            .shadow(12.dp,round(28),ambientColor=halo.copy(.24f),spotColor=halo.copy(.24f))
            .background(c.surface,round(28)).border(1.dp,c.outlineVariant,round(28))) {
            vm.image?.let {bitmap->
                Box(Modifier.padding(start=13.dp,top=12.dp)){
                    Image(bitmap.asImageBitmap(),"View selected photo",Modifier.size(86.dp).clip(round(15))
                        .clickable{floating.value=bitmap},contentScale=ContentScale.Crop)
                    IconButton({vm.image=null},Modifier.size(34.dp).align(Alignment.TopEnd).background(Color.Black.copy(.65f),CircleShape)){
                        Glyph(I.ic_x,"Remove photo",18,Color.White)
                    }
                }
            }
            Row(Modifier.padding(6.dp),verticalAlignment=Alignment.CenterVertically){
                Tool(I.ic_plus,"Add a photo",!vm.busy,photo)
                BasicTextField(vm.draft,{if(it.length<=4000)vm.draft=it},
                    Modifier.weight(1f).focusRequester(requester).padding(vertical=10.dp),maxLines=5,
                    textStyle=LocalTextStyle.current.copy(color=c.onSurface,fontSize=16.sp),cursorBrush=SolidColor(c.primary),
                    decorationBox={field->
                        if(vm.draft.isEmpty()) Text(if(vm.image==null)"Message Genrix" else "Ask about this photo",color=c.onSurfaceVariant,fontSize=15.sp)
                        field()
                    })
                if(vm.draft.isBlank() && vm.image==null && !vm.generating)
                    Tool(I.ic_image,"Choose from gallery",!vm.busy,library)
                FilledIconButton(onClick={if(vm.generating) Engine.cancel() else vm.send()},
                    enabled=vm.generating || (!vm.busy && (vm.draft.isNotBlank() || vm.image!=null)),
                    colors=IconButtonDefaults.filledIconButtonColors(disabledContainerColor=c.primary.copy(.45f))) {
                    if(vm.generating) Glyph(I.ic_circle_stop,"Stop reply",23,c.onPrimary)
                    else Glyph(I.ic_arrow_up,"Send",23,c.onPrimary)
                }
            }
        }
        if(!WindowInsets.isImeVisible) Text("On-device AI can make mistakes.",Modifier.align(Alignment.CenterHorizontally).padding(bottom=9.dp),
            color=c.onSurfaceVariant,fontSize=11.sp,lineHeight=16.sp)
    }
    floating.value?.let { bmp-> Dialog(onDismissRequest={floating.value=null}) {
        Box(Modifier.fillMaxWidth().clip(round(20)).background(Color.Black)){
            Image(bmp.asImageBitmap(),"Photo preview",Modifier.fillMaxWidth(),contentScale=ContentScale.Fit)
            IconButton({floating.value=null},Modifier.align(Alignment.TopEnd).background(Color.Black.copy(.6f),CircleShape)){
                Glyph(I.ic_x,"Close preview",22,Color.White)
            }
        }
    }}
}

private fun styled(text:String,live:Boolean):AnnotatedString=buildAnnotatedString {
    var code=false
    text.lines().forEachIndexed {i,line->
        if(line.trim().startsWith("```")) {code=!code;return@forEachIndexed}
        if(i>0 && length>0)append("\n")
        val header=Regex("^#{1,4} +").find(line)
        if(code) withStyle(SpanStyle(fontFamily=FontFamily.Monospace,fontSize=14.sp)){append(line)}
        else {
            if(header!=null)pushStyle(SpanStyle(fontSize=19.sp,fontWeight=heavy))
            val s=line.removePrefix(header?.value?:"").replace(Regex("^[-*] +"),"• ")
            var from=0
            Regex("""\*\*(.+?)\*\*|`([^`]+)`""").findAll(s).forEach {m->
                append(s.substring(from,m.range.first))
                if(m.groupValues[1].isNotEmpty())withStyle(SpanStyle(fontWeight=bold)){append(m.groupValues[1])}
                else withStyle(SpanStyle(fontFamily=FontFamily.Monospace,fontSize=14.sp)){append(m.groupValues[2])}
                from=m.range.last+1
            }
            val tail=s.substring(from)
            val opening=if(live) tail.indexOf("**") else -1
            if(opening>=0) {
                append(tail.substring(0,opening))
                withStyle(SpanStyle(fontWeight=bold)){append(tail.substring(opening+2).removeSuffix("*"))}
            } else append(tail)
            if(header!=null)pop()
        }
    }
}

private fun Chat.browseModels(message:String="") {
    browsing=false;clearSearch();query="";alert=message;showModels=true
}

@Composable private fun ModelStore(vm:Chat) {
    var local by rememberSaveable { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Choice?>(null) }
    val focus=LocalFocusManager.current
    val saved=remember(vm.lastChange,vm.transfer) {
        vm.models.known().filter { vm.models.pack(it).progress()>0 || it.key==vm.transfer?.key }
    }
    val detail=vm.selectedRepo.isNotEmpty()
    val finding=vm.browsing || detail || vm.repos.isNotEmpty() || vm.lookupMessage.isNotEmpty() || vm.loading
    var typing by remember {mutableStateOf(false)}
    val clear:()->Unit={typing=false;vm.browsing=false;vm.clearSearch();vm.query="";focus.clearFocus()}
    val back:()->Unit={
        if(detail && vm.repos.isNotEmpty()) vm.clearSearch(true)
        else if(finding || vm.query.isNotEmpty()) clear()
        else vm.showModels=false
    }
    val submit:()->Unit={typing=false;focus.clearFocus();local=false;vm.lookup()}
    val canBack=vm.ready || finding || vm.query.isNotEmpty()
    BackHandler(canBack,back)
    val list=rememberLazyListState()
    var menu by remember {mutableStateOf(false)}
    var grouped by rememberSaveable {mutableStateOf(false)}
    LaunchedEffect(vm.query,typing){
        if(typing){kotlinx.coroutines.delay(450);typing=false;vm.lookup()}
    }
    LaunchedEffect(local,vm.selectedRepo,vm.filter,vm.query,vm.browsing) {
        if(!detail || vm.repos.isEmpty()) list.scrollToItem(0)
    }
    val device=vm.device
    LaunchedEffect(vm.selectedRepo,local,vm.browsing){vm.refreshDevice()}
    val resultsList=rememberLazyListState()
    LaunchedEffect(vm.filter,vm.query,vm.browsing){resultsList.scrollToItem(0)}
    Column(Modifier.fillMaxSize().padding(horizontal=18.dp)) {
        Row(Modifier.fillMaxWidth().padding(top=12.dp,bottom=15.dp),verticalAlignment=Alignment.CenterVertically) {
            if(canBack) Tool(I.ic_arrow_left,"Back",action=back)
            Column(Modifier.weight(1f)) {
                Title(if(finding)"Hugging Face" else "Models",23)
                Hint(bytesLabel(device.ram)+" RAM  ·  "+bytesLabel(device.free)+" free")
            }
            Box {
                Tool(I.ic_menu,"Model filters"){menu=true}
                DropdownMenu(menu,{menu=false}){
                    fun closeMenu(){menu=false;clear()}
                    DropdownMenuItem(text={Text(if(vm.compatible)"✓ Compatible with my phone" else "Compatible with my phone")},onClick={
                        menu=false;vm.refreshDevice();vm.compatible=!vm.compatible
                        if(!finding) local=false
                    })
                    DropdownMenuItem(text={Text("Hugging Face Models")},onClick={closeMenu();submit()})
                    DropdownMenuItem(text={Text("Downloaded Models")},onClick={closeMenu();local=true})
                    DropdownMenuItem(text={Text(if(grouped)"Ungroup models" else "Group by Model Type")},onClick={closeMenu();grouped=!grouped})
                    HorizontalDivider()
                    DropdownMenuItem(text={Text("Reset Models List")},onClick={closeMenu();local=false;grouped=false;vm.compatible=false;vm.filter=Filter()})
                }
            }
            if(!finding) FilledIconButton({submit()}){Glyph(I.ic_plus,size=22,ink=c.onPrimary)}
        }
        if(!detail)
        Row(Modifier.fillMaxWidth().background(c.surfaceVariant,round(19)).padding(start=14.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Glyph(I.ic_search,size=20,ink=c.onSurfaceVariant)
            BasicTextField(vm.query,{ vm.query=it.take(200);vm.browsing=true;local=false;vm.clearSearch();typing=true },
                Modifier.weight(1f).padding(horizontal=10.dp,vertical=15.dp).semantics{contentDescription="Find a Hugging Face model"},
                textStyle=TextStyle(color=c.onSurface,fontSize=14.sp,fontFamily=typeface,fontWeight=medium),
                cursorBrush=SolidColor(c.primary),singleLine=true,
                keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(imeAction=androidx.compose.ui.text.input.ImeAction.Search),
                keyboardActions=androidx.compose.foundation.text.KeyboardActions(onSearch={submit()}),
                decorationBox={inner->
                    Box {if(vm.query.isEmpty()) Text("Search Hugging Face models",fontSize=13.sp,color=c.onSurfaceVariant,maxLines=1)
                        inner()}
                })
            if(vm.query.isNotEmpty()) Tool(I.ic_x,"Clear search",action=clear)
            Tool(I.ic_arrow_up_right,"Search Hub",vm.query.isNotBlank(),submit)
        }
        if(finding && !detail) CatalogFilters(vm)
        if(!finding) Row(Modifier.fillMaxWidth().padding(top=14.dp,bottom=6.dp).background(c.surfaceVariant,round(18)).padding(4.dp)) {
            listOf("Featured","On device ("+saved.size+")").forEachIndexed {index,label->
                val selected=local==(index==1)
                Box(Modifier.weight(1f).clip(round(15)).background(if(selected)c.surface else Color.Transparent)
                    .clickable { local=index==1;clear() }.padding(vertical=10.dp),contentAlignment=Alignment.Center){
                    Text(label,fontSize=14.sp,fontWeight=bold,color=if(selected)c.primary else c.onSurfaceVariant)
                }
            }
        }
        if(vm.alert.isNotBlank()) Row(Modifier.fillMaxWidth().padding(top=6.dp).background(halo.copy(.11f),round(16)).padding(start=12.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Hint(vm.alert,Modifier.weight(1f))
            Tool(I.ic_x,"Dismiss"){vm.alert=""}
        }
        if(vm.downloading) vm.transfer?.let { target->
            val frac=(vm.progress.toFloat()/target.size).coerceIn(0f,1f)
            Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(target.name,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=14.sp,fontWeight=bold)
                    Hint(if(vm.checking)"Checking file…" else bytesLabel(vm.progress)+" / "+bytesLabel(target.size)+"  "+vm.speed)
                    LinearProgressIndicator(progress={frac},modifier=Modifier.fillMaxWidth())
                }
                TextButton({vm.pause()}) {Text("Pause")}
            }
        }
        val filtered=vm.compatible && (!local || finding)
        val allChoices=when {finding->vm.variants;local->saved;else->vm.models.featured}
        val choices=if(!filtered) allChoices else allChoices.filter {
            it.supported && device.fits(it.size) && device.hasSpace(it.size-vm.models.pack(it).progress())
        }
        val entries=if(!filtered) vm.repos else vm.repos.filter {
            !it.gated && it.family in families && device.fits(it.sample) && device.hasSpace(it.sample)
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=if(finding && !detail)resultsList else list,contentPadding=PaddingValues(top=9.dp,bottom=24.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            item {
                when {
                    detail -> Title(vm.selectedRepo,17)
                    finding -> Title("Hugging Face results",18)
                    local -> Hint(if(saved.isEmpty())"Download a model from Featured to chat offline." else "Switch models offline. Removing a model keeps your chats.")
                    else -> Hint("Download once, then chat offline. Search and downloads connect to Hugging Face.")
                }
            }
            if(!local || finding) item {
                Column(Modifier.fillMaxWidth().background(c.surfaceVariant,round(19)).padding(horizontal=13.dp,vertical=10.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text("Compatible with my phone",Modifier.weight(1f),fontSize=14.sp,fontWeight=bold)
                        Switch(filtered,{vm.refreshDevice();vm.compatible=it})
                    }
                    Hint(device.chip+" · "+device.cores+" cores · "+bytesLabel(device.available)+" available RAM")
                    Hint("Suggested size ≤ "+bytesLabel(device.budget)+" · Estimate only")
                    if(filtered && finding && !detail) Hint("Based on the listed GGUF sample. Open a model to check each size.")
                }
            }
            if(filtered && !vm.loading && vm.lookupMessage.isEmpty() && choices.isEmpty() && entries.isEmpty()) item {
                Hint("No estimated matches here. Turn off the filter to view all sizes.")
            }
            if(detail && !vm.loading && choices.none {it.supported && device.fits(it.size) && device.hasSpace(it.size)}){
                item {
                    TextButton({vm.compatible=false;clear();local=false}){Text("Explore smaller Featured models")}
                }
            }
            if(!detail) items(entries,key={it.id}) {entry->
                val repo=entry.id
                Column(Modifier.fillMaxWidth().clickable{focus.clearFocus();vm.lookup(repo)}.padding(horizontal=5.dp)){
                    Hint(repo.substringBefore('/'))
                    Text(repo.substringAfter('/'),fontWeight=bold,fontSize=16.sp,lineHeight=22.sp,modifier=Modifier.padding(vertical=4.dp))
                    val labels=listOfNotNull(if(entry.vision)"Vision" else null,if(entry.gguf)"GGUF" else null,
                        if(entry.gated)"Restricted" else null,entry.date.takeIf {it.isNotBlank()})
                    if(labels.isNotEmpty()) Text(labels.joinToString("  ·  "),color=c.primary,fontSize=12.sp,fontWeight=medium)
                    Hint("↓ "+metric(entry.downloads)+" downloads    ♡ "+metric(entry.likes)+" likes")
                    HorizontalDivider(Modifier.padding(top=12.dp),color=c.outlineVariant)
                }
            }
            if(vm.loading) item {LinearProgressIndicator(Modifier.fillMaxWidth())}
            if(vm.lookupMessage.isNotBlank()) item {
                Hint(vm.lookupMessage)
                TextButton({vm.lookup(vm.selectedRepo.ifBlank {null},!detail && vm.nextPage!=null)}){Text("Retry")}
            } else if(!detail && !vm.loading && vm.nextPage!=null) item {
                if(filtered) TextButton({vm.lookup(more=true)}){Text("Check next page")}
                else {
                    LaunchedEffect(vm.nextPage){vm.lookup(more=true)}
                    Hint("Loading more models…")
                }
            }
            val groups=if(grouped) choices.groupBy {it.type} else mapOf("" to choices)
            groups.forEach { (group,options)->
                if(group.isNotBlank()) item {Title(group,17)}
                items(options,key={it.key}) { item -> ModelCard(vm,item,detail){removing=item} }
            }
            item {Hint("Check the publisher and license. Model size and chat support vary. Your conversations stay on this phone.")}
        }
    }
    vm.overrideChoice?.let {target->
        val installed=vm.models.pack(target).ready()
        AlertDialog(onDismissRequest={vm.overrideChoice=null},title={Title("Above your RAM estimate",20)},
            text={Text(target.name+" requires "+bytesLabel(target.size)+" of model files. Suggested size is "+bytesLabel(vm.device.budget)+". Android may close Genrix, or replies may be slow. Try a smaller variant first.")},
            confirmButton={TextButton({vm.overrideChoice=null;vm.request(target,true)}){Text(if(installed)"Try anyway" else "Download anyway")}},
            dismissButton={TextButton({vm.overrideChoice=null}){Text("Cancel")}})
    }
    removing?.let { item->
        AlertDialog(onDismissRequest={removing=null},title={Title("Remove "+item.name+"?",21)},
            text={Text("This deletes the model files from this phone. Your chats will stay here.")},
            confirmButton={TextButton({vm.remove(item);removing=null}){Text("Remove",color=c.error)}},
            dismissButton={TextButton({removing=null}){Text("Cancel")}})
    }
}

@Composable private fun ModelCard(vm:Chat,item:Choice,detail:Boolean,remove:()->Unit) {
    val pack=remember(item){vm.models.pack(item)}
    val complete=remember(vm.lastChange){pack.ready()}
    val partial=remember(vm.lastChange){pack.progress()}
    val installed=vm.ready && vm.active.key==item.key
    val running=vm.downloading && vm.transfer?.key==item.key
    val large=!vm.device.fits(item.size)
    val room=vm.device.hasSpace(item.size-partial)
    val index=vm.models.featured.indexOfFirst {it.key==item.key}
    val tint=when {item.photos->halo;index==1->leaf;index==2->Color(0xffffb350);else->sky}
    val description=when {
        item.parts>1 -> item.parts.toString()+" parts · Downloaded and verified together"
        detail || index<0 -> item.files.first().name
        index==0 -> "Everyday chat and image questions"
        index==1 -> "Lightweight option for everyday chat"
        index==2 -> "Smallest download · Basic English"
        index==3 -> "Short answers in English"
        index==4 -> "Compact multilingual chat"
        else -> "Larger photo model · Higher memory use"
    }
    Column(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(tint.copy(.10f),c.surface)),round(23))
        .border(1.dp,if(installed)c.primary else c.outlineVariant,round(23)).padding(15.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            HaloBox(if(item.photos)I.ic_image else if(index==1)I.ic_zap else I.ic_message_circle,tint)
            Column(Modifier.weight(1f).padding(start=12.dp)) {
                Text(item.name,fontWeight=heavy,fontSize=17.sp,lineHeight=22.sp)
                Hint(item.repo.substringBefore('/')+"  ·  "+item.quant)
            }
            if(partial>0 && !running) Tool(I.ic_trash_2,"Remove "+item.name,!vm.busy && !vm.downloading,remove)
        }
        Hint(description,Modifier.padding(top=9.dp,bottom=7.dp))
        val slow=vm.device.slow(item.size)
        Text(when {
            !item.supported->if(item.arch.isBlank()) "Missing GGUF architecture" else "Unsupported engine type · "+item.arch
            !room->"Insufficient storage · Keep 64 MB spare"
            large->"High RAM use · May fail to load"
            slow->"May run slowly"
            else->"Recommended size"
        },
            color=when {large || !item.supported || !room->c.error;slow->c.primary;else->c.secondary},fontSize=13.sp,fontWeight=bold)
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(bytesLabel(item.size),fontSize=15.sp,fontWeight=bold)
                Hint(item.type)
            }
            when {
                installed -> Text("✓  Active",color=c.secondary,fontWeight=bold,fontSize=14.sp)
                running -> Hint("Downloading…")
                !item.supported || !room -> Hint("Unavailable")
                else -> Button({vm.download(item)},enabled=!vm.busy && !vm.downloading,
                    contentPadding=PaddingValues(horizontal=19.dp,vertical=10.dp)) {
                    Text(when {large->"Review";complete->"Use";partial>0->"Resume";else->"Download"},color=LocalContentColor.current,fontWeight=bold,fontFamily=typeface)
                }
            }
        }
    }
}

@Composable private fun Picker(label:String, choices:List<String>,select:(String)->Unit){
    var open by remember {mutableStateOf(false)}
    Box {
        OutlinedButton({open=true},contentPadding=PaddingValues(horizontal=13.dp)){
            Text("$label  ▾",fontSize=13.sp,fontFamily=typeface)
        }
        DropdownMenu(open,{open=false}){
            choices.forEach {choice->DropdownMenuItem(text={Text(choice)},onClick={open=false;select(choice)})}
        }
    }
}
@Composable private fun CatalogFilters(vm:Chat){
    var edit by remember {mutableStateOf(false)}
    val filter=vm.filter
    fun apply(next:Filter){vm.filter=next;vm.lookup()}
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(7.dp)){
        OutlinedButton({edit=true},contentPadding=PaddingValues(horizontal=13.dp)){
            Text(filter.author.ifEmpty {"Author"}+"  ▾",fontSize=13.sp,maxLines=1)
        }
        Picker(filter.sort,listOf("Relevance","Trending","Downloads","Likes","Latest")){apply(filter.copy(sort=it))}
        Picker(filter.type,listOf("GGUF","All models","Vision","Coding")){apply(filter.copy(type=it))}
    }
    if(edit){
        var author by remember {mutableStateOf(filter.author)}
        AlertDialog(onDismissRequest={edit=false},title={Title("Filter by author",21)},text={
            OutlinedTextField(author,{author=it.take(96)},singleLine=true,placeholder={Text("e.g. unsloth")})
        },confirmButton={TextButton({edit=false;apply(filter.copy(author=author.trim()))}){Text("Apply")}},
        dismissButton={TextButton({edit=false;apply(filter.copy(author=""))}){Text("All authors")}})
    }
}
private fun metric(n:Long)=when {
    n<0 -> "—"
    n>=1000000 -> String.format(java.util.Locale.US,"%.2fM",n/1e6)
    n>=1000 -> String.format(java.util.Locale.US,"%.1fK",n/1e3)
    else -> n.toString()
}
