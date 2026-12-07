package app.moji.vault

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import java.util.function.IntConsumer
import java.util.function.Consumer

@Composable
internal fun AppearancePage(style: Int, theme: Int, onStyle: IntConsumer, onTheme: IntConsumer,
                           previewVault: Boolean, onPreview: Consumer<Boolean>) {
    val c = MojiTheme.colors
    val descriptions = arrayOf("柔和层次与玻璃浮层", "平面留白、细线与简洁图标", "柔和分组、清晰层次与系统色彩", "炭黑层次、清晰数据与绿色点缀", "纯黑层次、明亮文字与分段刻度", "象牙纸面、柔和色带与安静文字", "暖白卡片、珊瑚点缀与清晰数据")
    Column(Modifier.fillMaxWidth()) {
        Text("界面风格", Modifier.semantics { heading() }, color = MojiTheme.titleColor, fontSize = 17.sp, fontWeight = MojiTheme.sectionWeight)
        Ui.STYLES.forEachIndexed { index, name ->
            Spacer(Modifier.height(8.dp))
            AppearanceChoice(name, descriptions[index], index == style, { onStyle.accept(index) }) {
                StylePreview(index, theme == 1)
            }
        }
        Spacer(Modifier.height(22.dp))
        Text("颜色模式", Modifier.semantics { heading() }, color = MojiTheme.titleColor, fontSize = 17.sp, fontWeight = MojiTheme.sectionWeight)
        Ui.THEMES.forEachIndexed { index, name ->
            Spacer(Modifier.height(8.dp))
            AppearanceChoice(name, Ui.DESCRIPTIONS[index], index == theme, { onTheme.accept(index) }) {
                PalettePreview(style, index)
            }
        }
        Spacer(Modifier.height(20.dp))
        AppearancePreview(previewVault, onPreview)
    }
}

@Composable
private fun AppearanceChoice(title: String, subtitle: String, isSelected: Boolean,
                             action: () -> Unit, preview: @Composable () -> Unit) {
    val c = MojiTheme.colors
    val shape = RoundedCornerShape(MojiTheme.corner(23))
    Row(Modifier.fillMaxWidth().clip(shape).background(c.surface)
        .border(1.dp, if (isSelected) c.accent else c.line, shape)
        .clickable { if (!isSelected) action() }
        .semantics(mergeDescendants = true) { selected = isSelected; contentDescription = title + if (isSelected) "，已选择" else "" }
        .padding(start = 8.dp, top = 7.dp, end = 15.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        preview()
        Column(Modifier.weight(1f).padding(start = 11.dp, end = 3.dp)) {
            Text(title, color = c.foreground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = c.muted, fontSize = 12.sp)
        }
        androidx.compose.foundation.layout.Box(Modifier.size(21.dp).clip(RoundedCornerShape(50))
            .background(if (isSelected) c.action else c.surface)
            .border(1.dp, if (isSelected) c.action else c.muted, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
            if (isSelected) Image(painterResource(if (MojiTheme.referenceIcons) R.drawable.phosphor_check else R.drawable.koboyo_check),
                contentDescription = null, colorFilter = ColorFilter.tint(c.onAction), modifier = Modifier.size(13.dp))
        }
    }
}

@Composable
private fun AppearancePreview(initialVault: Boolean, onPreview: Consumer<Boolean>) {
    val c = MojiTheme.colors
    var vault by remember { mutableStateOf(initialVault) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("效果预览", Modifier.weight(1f).semantics { heading() }, color = MojiTheme.titleColor, fontSize = 17.sp, fontWeight = MojiTheme.sectionWeight)
            Row(Modifier.clip(RoundedCornerShape(MojiTheme.corner(15))).background(c.surface).padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (isVault in listOf(false, true)) {
                    val selected = vault == isVault
                    Text(if (isVault) "密码库" else "通知", modifier = Modifier
                        .clip(RoundedCornerShape(MojiTheme.corner(11)))
                        .background(if (selected) c.tint else Color.Transparent)
                        .clickable { vault = isVault; onPreview.accept(isVault) }.semantics { this.selected = selected }
                        .heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically)
                        .padding(horizontal = 10.dp, vertical = 9.dp), color = if (selected) c.accent else c.muted,
                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(MojiTheme.corner(23))).background(c.surface).padding(17.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(if (vault) (if (MojiTheme.referenceIcons) R.drawable.phosphor_key else R.drawable.koboyo_key_round)
                    else (if (MojiTheme.referenceIcons) R.drawable.phosphor_bell else R.drawable.koboyo_bell)),
                    contentDescription = null, colorFilter = ColorFilter.tint(c.accent), modifier = Modifier.size(26.dp))
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(if (vault) "账号详情" else "日历提醒", color = c.foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    Text(if (vault) "密码版本" else "今天 14:30", color = c.muted, fontSize = 12.sp)
                }
                val status = if (vault && MojiTheme.style == 2) c.success else c.accent
                Text(if (vault) "已加密" else "已记录", modifier = Modifier.clip(RoundedCornerShape(MojiTheme.corner(11))).background(if (vault && MojiTheme.style == 2) status.copy(alpha = .12f) else c.tint)
                    .padding(horizontal = 8.dp, vertical = 5.dp), color = status, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(15.dp))
            Spacer(Modifier.fillMaxWidth().height(1.dp).background(c.line))
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                Text(if (vault) "当前密码" else "记录方式", Modifier.weight(1f), color = c.muted, fontSize = 12.sp)
                Text(if (vault) "••••••••" else "内容与数量", color = c.foreground, fontSize = 12.sp)
            }
        }
    }
}

private fun DrawScope.previewRect(left: Float, top: Float, right: Float, bottom: Float, radius: Float, color: Color) {
    drawRoundRect(color, topLeft = Offset(left,top), size = Size(right-left,bottom-top), cornerRadius = CornerRadius(radius,radius))
}

/** Draw the miniature with Compose Canvas, avoiding an embedded View in the picker. */
@Composable
private fun StylePreview(style: Int, light: Boolean) {
    Canvas(Modifier.width(73.dp).height(50.dp)) {
        scale(size.width/72f,size.height/50f,pivot=Offset.Zero) {
            val background=if(light)Color(0xffe9e9e9) else Color(0xff343434)
            val surface=if(light)Color.White else Color(0xff202020)
            val ink=if(light)Color(0xff3e3e3e) else Color(0xffdedede)
            previewRect(0f,0f,72f,50f,if(style==1)6f else 12f,background)
            when(style) {
                0 -> {
                    drawRoundRect(androidx.compose.ui.graphics.Brush.linearGradient(
                        listOf(if(light)Color(0xfffcfcfc) else Color(0xff555555),if(light)Color(0xffdddddd) else Color(0xff242424)),
                        start=Offset(4f,4f),end=Offset(68f,46f)),topLeft=Offset(4f,4f),size=Size(64f,42f),cornerRadius=CornerRadius(10f))
                    previewRect(12f,13f,36f,16f,2f,Color(0xffbfbfbf));previewRect(12f,22f,48f,26f,2f,ink)
                    previewRect(12f,33f,60f,39f,3f,if(light)Color(0xffc6c6c6) else Color(0xff858585))
                }
                1 -> {
                    previewRect(4f,4f,68f,46f,4f,surface);previewRect(11f,11f,16f,16f,0f,ink);previewRect(21f,12f,57f,14f,0f,ink)
                    for(y in listOf(23f,31f,39f))previewRect(11f,y,57f,y+1f,0f,ink.copy(alpha=.39f))
                }
                3 -> {
                    val bg=Color(Ui.palette(3,if(light)1 else 0,0))
                    val card=Color(Ui.palette(3,if(light)1 else 0,1))
                    val text=Color(Ui.palette(3,if(light)1 else 0,3))
                    val green=Color(Ui.palette(3,if(light)1 else 0,5))
                    previewRect(0f,0f,72f,50f,7f,bg)
                    previewRect(5f,5f,67f,45f,5f,card)
                    previewRect(10f,10f,12f,17f,1f,text);previewRect(16f,12f,37f,14f,1f,text)
                    for(i in 0..2){previewRect(10f+i*18f,23f,22f+i*18f,26f,1f,text)
                        for(j in 0..3)previewRect(10f+i*18f+j*3f,32f,12f+i*18f+j*3f,35f,1f,green.copy(alpha=.25f+.18f*j))}
                }
                DesignTokens.ONYX -> {
                    val theme = if (light) 1 else 0
                    val bg = Color(DesignTokens.palette(theme, 0))
                    val sheet = Color(DesignTokens.palette(theme, 1))
                    val text = Color(DesignTokens.palette(theme, 3))
                    val lift = Color(DesignTokens.lift(theme))
                    previewRect(0f, 0f, 72f, 50f, 10f, bg)
                    previewRect(7f, 7f, 34f, 11f, 2f, text)
                    previewRect(7f, 16f, 65f, 32f, 7f, sheet)
                    previewRect(11f, 20f, 32f, 23f, 1f, text)
                    for (i in 0..3) previewRect(11f + i * 10f, 27f, 18f + i * 10f, 29f, 1f, if (i < 2) text else lift)
                    previewRect(19f, 37f, 53f, 45f, 5f, sheet)
                    drawCircle(text, 2.5f, Offset(30f, 41f))
                }
                DesignTokens.IVORY -> {
                    val theme = if (light) 1 else 0
                    val bg = Color(DesignTokens.palette(style, theme, 0))
                    val text = Color(DesignTokens.palette(style, theme, 3))
                    previewRect(0f, 0f, 72f, 50f, 9f, bg)
                    drawRoundRect(androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(Color.Transparent, Color(DesignTokens.IVORY_SAND).copy(alpha = if (light) .65f else .3f)),
                        startY = 20f, endY = 50f), size = Size(72f, 50f), cornerRadius = CornerRadius(9f))
                    previewRect(8f, 10f, 51f, 13f, 1f, text)
                    previewRect(8f, 20f, 58f, 23f, 1f, text)
                    previewRect(8f, 30f, 45f, 32f, 1f, text.copy(alpha = .6f))
                    previewRect(24f, 39f, 48f, 45f, 4f, text)
                }
                DesignTokens.CORAL -> {
                    val theme = if (light) 1 else 0
                    val bg = Color(DesignTokens.palette(style, theme, 0))
                    val sheet = Color(DesignTokens.palette(style, theme, 1))
                    val text = Color(DesignTokens.palette(style, theme, 3))
                    previewRect(0f, 0f, 72f, 50f, 9f, bg)
                    previewRect(7f, 7f, 36f, 11f, 2f, text)
                    previewRect(6f, 16f, 66f, 34f, 7f, sheet)
                    previewRect(11f, 20f, 46f, 23f, 1f, text)
                    previewRect(11f, 27f, 52f, 29f, 1f, Color(DesignTokens.CORAL_MINT))
                    drawCircle(Color(DesignTokens.CORAL_ACTION), 2.5f, Offset(52f, 28f))
                    previewRect(11f, 39f, 61f, 46f, 4f, Color(DesignTokens.CORAL_ACTION))
                }
                else -> {
                    previewRect(0f,0f,72f,50f,12f,if(light)Color(0xfff2f2f7) else Color.Black)
                    previewRect(5f,5f,67f,45f,9f,if(light)Color.White else Color(0xff1c1c1e))
                    for(i in 0..2){
                        drawCircle(if(i==0)(if(light)Color(0xff0066cc) else Color(0xff70b8ff)) else if(light)Color(0xff77777f) else Color(0xffa0a0a8),2.5f,Offset(13.5f,12.5f+i*11f))
                        previewRect(21f,11f+i*11f,45f,13f+i*11f,1f,ink)
                        if(i<2)previewRect(21f,19f+i*11f,61f,19.5f+i*11f,0f,if(light)Color(0xffe5e5ea) else Color(0xff39393c))
                    }
                }
            }
        }
    }
}

@Composable
private fun PalettePreview(style: Int, theme: Int) {
    val bg=Color(Ui.palette(style,theme,0)); val surface=Color(Ui.palette(style,theme,1)); val raised=Color(Ui.palette(style,theme,2))
    val ink=Color(Ui.palette(style,theme,3)); val muted=Color(Ui.palette(style,theme,4)); val accent=Color(Ui.palette(style,theme,5))
    Canvas(Modifier.width(73.dp).height(50.dp)) {
        scale(size.width/80f,size.height/55f,pivot=Offset.Zero) {
            previewRect(0f,0f,80f,55f,13f,bg);previewRect(4f,5f,14f,50f,4f,raised);previewRect(6f,9f,12f,15f,2f,accent)
            for(i in 0..2)previewRect(6f,22f+i*6f,12f,24f+i*6f,1f,muted)
            previewRect(20f,8f,42f,11f,1.5f,ink);previewRect(19f,17f,50f,46f,6f,surface)
            listOf(6,13,10,19,16).forEachIndexed { i,h -> previewRect(22f+i*5f,41f-h,25f+i*5f,41f,1.3f,accent) }
            for(i in 0..2)previewRect(55f,22f+i*7f,if(i==2)67f else 73f,25f+i*7f,1.5f,if(i==0)muted else raised)
        }
    }
}
