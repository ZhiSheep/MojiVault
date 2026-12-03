package app.moji.vault

import android.app.Activity
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class ReaderBarState(val title: String="",val host: String="",val showDomain: Boolean=false,
    val canBookmark: Boolean=true,val bookmarked: Boolean=false,val progress: Int=100,val showProgress: Boolean=false,
    val condensed: Boolean=false,val animate: Boolean=false)

/** Only chrome is Compose; the WebView remains isolated in its existing process and directory. */
internal class ReaderBar(activity: Activity,private val surface: Int,private val ink: Int,private val muted: Int,
                         private val accent: Int,private val chrome: Int,private val close: Runnable,
                         private val bookmark: Runnable,private val expand: Runnable,private val showMenu: Runnable) {
    private var state by mutableStateOf(ReaderBarState())
    val view=ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
        setContent { Bar(state,Color(surface),Color(ink),Color(muted),Color(accent),Color(chrome),
            close,bookmark,expand,showMenu) }
    }
    fun identity(title: String,host: String,showDomain: Boolean){state=state.copy(title=title,host=host,showDomain=showDomain)}
    fun bookmarkState(allowed: Boolean,saved: Boolean){state=state.copy(canBookmark=allowed,bookmarked=saved)}
    fun progress(value: Int,visible: Boolean){state=state.copy(progress=value.coerceIn(0,100),showProgress=visible)}
    fun condensed(value: Boolean,animate: Boolean){state=state.copy(condensed=value,animate=animate)}
}

@Composable private fun Bar(s: ReaderBarState,surface: Color,ink: Color,muted: Color,accent: Color,chrome: Color,
                            close: Runnable,bookmark: Runnable,expand: Runnable,showMenu: Runnable) {
    val height by animateDpAsState(if(s.condensed)32.dp else 62.dp,animationSpec=tween(if(s.animate)145 else 0),label="reader toolbar")
    val glass=Brush.verticalGradient(listOf(surface.copy(alpha=.96f),surface.copy(alpha=.84f)))
    Column(Modifier.fillMaxWidth().background(chrome)) {
        Box(Modifier.fillMaxWidth().height(height),contentAlignment=Alignment.Center) {
            if(s.condensed){Text(s.host,Modifier.clip(RoundedCornerShape(15.dp)).background(glass).clickable{expand.run()}
                    .padding(horizontal=14.dp,vertical=5.dp).semantics{contentDescription=s.host+"，展开网页工具栏"},
                    color=ink,fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)}
            else Row(Modifier.fillMaxSize().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                ButtonIcon(R.drawable.koboyo_x,"关闭网页",ink,Modifier.size(46.dp).background(glass,CircleShape),close)
                Row(Modifier.weight(1f).height(46.dp).background(glass,RoundedCornerShape(21.dp)).padding(horizontal=9.dp),verticalAlignment=Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.web_globe),null,Modifier.size(17.dp),colorFilter=ColorFilter.tint(muted))
                    Column(Modifier.weight(1f).padding(horizontal=5.dp),horizontalAlignment=Alignment.CenterHorizontally){
                        Text(s.title,color=ink,fontSize=15.sp,fontWeight=FontWeight.Medium,maxLines=1,overflow=TextOverflow.Ellipsis,textAlign=TextAlign.Center)
                        if(s.showDomain)Text(s.host,color=muted,fontSize=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis,textAlign=TextAlign.Center)
                    }
                }
                Row(Modifier.height(46.dp).background(glass,RoundedCornerShape(23.dp)),verticalAlignment=Alignment.CenterVertically){
                    if(s.canBookmark)ButtonIcon(if(s.bookmarked)R.drawable.koboyo_bookmark_check else R.drawable.koboyo_bookmark,
                        if(s.bookmarked)"编辑网页记录" else "加入知识库",ink,Modifier.size(width=44.dp,height=46.dp),bookmark)
                    ButtonIcon(R.drawable.reader_more,"网页操作",ink,Modifier.size(width=44.dp,height=46.dp),showMenu)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(ink.copy(alpha=.10f))) {
            if(s.showProgress)LinearProgressIndicator(progress={s.progress/100f},modifier=Modifier.fillMaxWidth().height(2.dp),color=accent,trackColor=Color.Transparent)
        }
    }
}

@Composable private fun ButtonIcon(res: Int,description: String,color: Color,modifier: Modifier,action: Runnable) {
    Box(modifier.clip(CircleShape).clickable{action.run()}.semantics{contentDescription=description},contentAlignment=Alignment.Center) {
        Image(painterResource(res),null,Modifier.size(22.dp),colorFilter=ColorFilter.tint(color))
    }
}

internal object ReaderRecovery {
    @JvmStatic fun view(activity: Activity,background: Int,foreground: Int,muted: Int,accent: Int,heading: String,description: String,first: String,firstAction: Runnable,
                        second: String,secondAction: Runnable): ComposeView = ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
        setContent { Recovery(Color(background),Color(foreground),Color(muted),Color(accent),heading,description,first,firstAction,second,secondAction) }
    }
}
@Composable private fun Recovery(background: Color,foreground: Color,muted: Color,accent: Color,heading: String,description: String,first: String,firstAction: Runnable,second: String,secondAction: Runnable) {
    Column(Modifier.fillMaxSize().background(background).padding(horizontal=28.dp),verticalArrangement=Arrangement.Center) {
        Text(heading,color=foreground,fontSize=23.sp,fontWeight=FontWeight.Bold)
        Text(description,Modifier.padding(top=10.dp),color=muted,fontSize=14.sp,lineHeight=21.sp)
        androidx.compose.material3.Button(onClick={firstAction.run()},modifier=Modifier.fillMaxWidth().padding(top=24.dp).heightIn(min=48.dp),
            colors=androidx.compose.material3.ButtonDefaults.buttonColors(containerColor=accent,contentColor=background)) {Text(first)}
        androidx.compose.material3.TextButton(onClick={secondAction.run()},modifier=Modifier.fillMaxWidth().padding(top=7.dp).heightIn(min=48.dp)){Text(second,color=accent)}
    }
}
