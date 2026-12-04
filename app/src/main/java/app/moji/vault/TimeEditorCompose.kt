package app.moji.vault

import android.graphics.Bitmap
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import java.util.function.IntConsumer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Form-only state. Persistence and activity results stay in TimeActivity. */
internal class TimeEditorCompose(
    private val activity: TimeActivity,
    initialName: String, initialNote: String, date: String, minute: Int, kind: Int, cycle: Int, mode: Int,
    image: String, seed: String,
    private val onKind: IntConsumer, private val onCycle: IntConsumer, private val onMode: IntConsumer,
    private val onDate: Runnable, private val onRandom: Runnable, private val onPick: Runnable, private val onClear: Runnable,
    private val onSave: Runnable,
) {
    var name by mutableStateOf(initialName); private set
    var note by mutableStateOf(initialNote); private set
    var exact by mutableStateOf(minute >= 0); private set
    var hour by mutableStateOf(String.format(Locale.ROOT, "%02d", if (minute >= 0) minute / 60 else 9)); private set
    var minuteText by mutableStateOf(String.format(Locale.ROOT, "%02d", if (minute >= 0) minute % 60 else 0)); private set
    private var dateText by mutableStateOf(date)
    private var kindValue by mutableIntStateOf(kind)
    private var cycleValue by mutableIntStateOf(cycle)
    private var modeValue by mutableIntStateOf(mode)
    private var imageValue by mutableStateOf(image)
    private var seedValue by mutableStateOf(seed)
    private var loading by mutableStateOf(false)
    private var nameError by mutableStateOf(false)
    val view: View = ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { MojiTheme(Ui.style(activity), Ui.theme(activity)) { Form() } }
    }
    fun restoreTime(isExact: Boolean, h: String, m: String) { exact = isExact; hour = h; minuteText = m }
    fun updateDate(text: String) { dateText = text }
    fun updateImage(image: String, seed: String, isLoading: Boolean) { imageValue = image; seedValue = seed; loading = isLoading }
    fun showNameError() { nameError = true }
    fun getTime(): Int {
        if (!exact) return -1
        val h = hour.toIntOrNull() ?: return -2; val m = minuteText.toIntOrNull() ?: return -2
        return if (h in 0..23 && m in 0..59) h * 60 + m else -2
    }
    @Composable private fun Form() {
        val c = MojiTheme.colors
        Column(Modifier.fillMaxWidth()) {
            EditorTabs(listOf("倒计时", "纪念日"), kindValue) { kindValue = it; onKind.accept(it) }
            EditorHeading("名称")
            EditorField(name, "例如：会员到期、旅行出发", nameError) { name = it.take(80); nameError = false }
            if (nameError) Text("请填写名称", Modifier.padding(top = 5.dp), color = c.accent, fontSize = 12.sp)
            EditorHeading("图片")
            EditorImage(activity, seedValue, imageValue, loading, onRandom, onPick, onClear)
            EditorHeading("展示方式")
            Box(Modifier.padding(top = 8.dp)) {
                TimeDisplayPicker(modeValue) { modeValue = it; onMode.accept(it) }
            }
            EditorHeading(if (kindValue == DateRecords.ANNIVERSARY) "开始日期" else "目标日期")
            Box(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(MojiTheme.corner(14))).background(c.raised)
                .clickable { onDate.run() }.heightIn(min = 52.dp).padding(horizontal = 15.dp, vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
                Text(dateText, color = c.foreground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("指定具体时间", Modifier.weight(1f), color = c.foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Switch(checked = exact, onCheckedChange = { exact = it }, modifier = Modifier.semantics { contentDescription = "指定具体时间" },
                    colors = SwitchDefaults.colors(checkedThumbColor = c.onAction, checkedTrackColor = c.action))
            }
            Text(if (kindValue == DateRecords.ANNIVERSARY) "关闭时从当天开始按日计算。" else "关闭时按全天计算，到次日进入历史。", Modifier.padding(top = 5.dp), color = c.muted, fontSize = 12.sp)
            if (exact) Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("24 小时制", Modifier.weight(1f), color = c.muted, fontSize = 13.sp)
                EditorNumber(hour, "小时，0 到 23") { hour = it.filter(Char::isDigit).take(2) }
                Text(" : ", color = c.foreground, fontSize = 18.sp)
                EditorNumber(minuteText, "分钟，0 到 59") { minuteText = it.filter(Char::isDigit).take(2) }
            }
            if (kindValue != DateRecords.ANNIVERSARY) {
                EditorHeading("重复方式")
                EditorTabs(listOf(DateMath.cycleLabel(0), DateMath.cycleLabel(1), DateMath.cycleLabel(2)), cycleValue) { cycleValue = it; onCycle.accept(it) }
            }
            EditorHeading("备注 · 可选")
            EditorField(note, "写下想记住的内容", false, multiline = true) { note = it.take(1000) }
            Button(onClick = { onSave.run() }, modifier = Modifier.fillMaxWidth().padding(top = 22.dp).heightIn(min = 48.dp),
                shape = RoundedCornerShape(MojiTheme.corner(15)), colors = ButtonDefaults.buttonColors(containerColor = c.action, contentColor = c.onAction)) {
                Text("保存时间记录", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable private fun EditorHeading(text: String) {
    Text(text, Modifier.padding(top = 21.dp).semantics { heading() }, color = MojiTheme.colors.foreground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
}
@Composable private fun EditorTabs(labels: List<String>, selected: Int, change: (Int) -> Unit) {
    val c = MojiTheme.colors
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).background(c.raised, RoundedCornerShape(MojiTheme.corner(16))).padding(4.dp)) {
        labels.forEachIndexed { i, label ->
            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(MojiTheme.corner(12)))
                .background(if (i == selected) c.surface else androidx.compose.ui.graphics.Color.Transparent)
                .clickable { change(i) }.padding(8.dp), contentAlignment = Alignment.Center) {
                Text(label, color = if (i == selected) c.foreground else c.muted, fontSize = 14.sp, fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}
@Composable private fun EditorField(value: String, hint: String, error: Boolean, multiline: Boolean = false, change: (String) -> Unit) {
    val c = MojiTheme.colors
    BasicTextField(value = value, onValueChange = change, singleLine = !multiline,
        textStyle = TextStyle(color = c.foreground, fontSize = 16.sp), cursorBrush = SolidColor(c.accent),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).background(c.raised, RoundedCornerShape(MojiTheme.corner(12)))
            .heightIn(min = if (multiline) 82.dp else 49.dp).padding(horizontal = 14.dp, vertical = 12.dp),
        decorationBox = { inner -> Box { if (value.isEmpty()) Text(hint, color = c.muted, fontSize = 16.sp); inner() } })
}
@Composable private fun EditorNumber(value: String, description: String, change: (String) -> Unit) {
    val c = MojiTheme.colors
    BasicTextField(value, change, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        textStyle = TextStyle(color = c.foreground, fontSize = 16.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
        cursorBrush = SolidColor(c.accent), modifier = Modifier.width(72.dp).heightIn(min = 48.dp)
            .background(c.raised, RoundedCornerShape(MojiTheme.corner(12))).padding(horizontal = 10.dp, vertical = 12.dp)
            .semantics { contentDescription = description })
}
@Composable private fun EditorImage(activity: TimeActivity, seed: String, image: String, loading: Boolean, random: Runnable, pick: Runnable, clear: Runnable) {
    val c = MojiTheme.colors
    val noImage = TimeImageChoice.isNone(image)
    val target = Ui.dp(activity, 128)
    val bitmap by produceState<Bitmap?>(initialValue = null, seed, image) {
        value = null
        if (!noImage) value = withContext(Dispatchers.IO) { TimeVisuals.picture(activity.applicationContext, seed, image, target) }
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).background(c.surface, RoundedCornerShape(MojiTheme.corner(23))).padding(13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(54.dp).clip(RoundedCornerShape(15.dp)).background(c.raised), contentAlignment = Alignment.Center) {
                if (noImage) Image(painterResource(if (Ui.apple(activity)) R.drawable.phosphor_images else R.drawable.koboyo_images),
                    null, Modifier.size(21.dp), colorFilter = ColorFilter.tint(c.muted))
                else bitmap?.takeUnless { it.isRecycled }?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                val personal = image.startsWith("content://")
                Text(if (noImage) "无图片" else if (personal) "自选图片" else "随机图片", color = c.foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                if (loading) Text("正在寻找图片…", Modifier.padding(top = 4.dp), color = c.muted, fontSize = 12.sp)
            }
            if (!noImage) TextButton(onClick = { clear.run() }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("不使用图片", color = c.foreground, fontSize = 14.sp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EditorImageButton(if (noImage) "随机图片" else "换一张", Modifier.weight(1f), random)
            EditorImageButton("选择图片", Modifier.weight(1f), pick)
        }
    }
}
@Composable private fun EditorImageButton(text: String, modifier: Modifier, action: Runnable) {
    val c = MojiTheme.colors
    Button(onClick = { action.run() }, modifier = modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(MojiTheme.corner(15)),
        colors = ButtonDefaults.buttonColors(containerColor = c.raised, contentColor = c.foreground)) { Text(text, fontSize = 15.sp) }
}
