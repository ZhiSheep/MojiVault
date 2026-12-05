package app.moji.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId

@Composable
internal fun ReadingOverview(details:ReadingDetails,onCards:()->Unit,onNext:()->Unit) {
    val c=MojiTheme.colors
    Column(Modifier.fillMaxWidth().padding(top=17.dp)) {
        if(details.intro.isNotBlank()) {
            Text("简介",color=c.muted,fontSize=12.sp)
            Column(Modifier.fillMaxWidth().padding(top=8.dp).clip(RoundedCornerShape(MojiTheme.corner(16))).background(c.surface).padding(17.dp)) {
                ReadingLongText(details.intro,serif=false)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top=18.dp),verticalAlignment=Alignment.CenterVertically) {
            Text("阅读留下的痕迹",Modifier.weight(1f),color=c.foreground,fontSize=17.sp,fontWeight=FontWeight.SemiBold)
            TextButton(onClick=onCards) { Text("查看卡片",color=c.foreground,fontSize=13.sp) }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)) {
            val count=details.excerpts.count { !it.thought };val thoughts=details.excerpts.count { it.thought }
            OverviewCount("划线",count,Modifier.weight(1f));OverviewCount("想法",thoughts,Modifier.weight(1f))
        }
        if(details.incomplete)Text("部分阅读记录暂时不可用",Modifier.padding(top=8.dp),color=c.muted,fontSize=12.sp)
        Column(Modifier.fillMaxWidth().padding(top=20.dp).clip(RoundedCornerShape(MojiTheme.corner(16)))
            .background(c.surface).clickable(onClick=onNext).padding(17.dp)) {
            Text("下一步",color=c.foreground,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
            Text("从自己的划线和想法中，找到一件可以尝试的事。",Modifier.padding(top=6.dp),color=c.muted,fontSize=13.sp,lineHeight=20.sp)
            Text("查看建议",Modifier.padding(top=14.dp),color=c.foreground,fontSize=13.sp,fontWeight=FontWeight.Medium)
        }
    }
}

@Composable
private fun OverviewCount(label:String,count:Int,modifier:Modifier=Modifier) {
    val c=MojiTheme.colors
    Column(modifier.clip(RoundedCornerShape(MojiTheme.corner(12))).background(c.surface).padding(15.dp)) {
        Text(count.toString(),color=c.foreground,fontSize=24.sp,fontWeight=FontWeight.SemiBold)
        Text(label,Modifier.padding(top=4.dp),color=c.muted,fontSize=12.sp)
    }
}

@Composable
internal fun ReadingInsightsPanel(owner:ContentHubActivity,cognition:Boolean) {
    val c=MojiTheme.colors;val result=owner.insights;val details=owner.details
    Column(Modifier.fillMaxWidth().padding(top=18.dp)) {
        Text(if(cognition)"认知" else "下一步",color=c.foreground,fontSize=19.sp,fontWeight=FontWeight.SemiBold)
        Text(if(cognition)"对照不同时间的想法，看看自己有什么变化。" else "从你的阅读记录中，找到可以尝试的小事。",
            Modifier.padding(top=6.dp),color=c.muted,fontSize=13.sp,lineHeight=20.sp)
        if(result==null) {
            if(details?.excerpts.isNullOrEmpty()) {
                Text("先在微信读书留下划线或想法。",Modifier.padding(top=25.dp),color=c.muted,fontSize=13.sp)
            } else {
                if(owner.modelConfigured)Text("点击生成会将最多 60 条本书记录发送至 ${owner.modelHost.ifBlank { "已配置的模型服务" }}。",
                    Modifier.padding(top=18.dp),color=c.muted,fontSize=12.sp,lineHeight=19.sp)
                else Text("配置模型后，可按需生成并查看依据。",Modifier.padding(top=18.dp),color=c.muted,fontSize=12.sp)
                Row(Modifier.padding(top=12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Button(onClick={if(owner.modelConfigured)owner.generateInsights() else owner.openModelSettings()},enabled=!owner.loading) {
                        Text(if(owner.modelConfigured)"生成分析" else "配置模型")
                    }
                    if(owner.modelConfigured)TextButton(onClick={owner.openModelSettings()},enabled=!owner.loading) { Text("模型设置",color=c.muted) }
                }
            }
        } else {
            Text("AI 生成 · 依据 ${result.sourceCount} 条阅读记录${if(result.partial)" · 部分记录未纳入" else ""}",
                Modifier.padding(top=16.dp,bottom=12.dp),color=c.muted,fontSize=12.sp)
            if(cognition) {
                if(result.shifts.isEmpty())Text("现有记录不足以支持可靠的认知对照。",Modifier.padding(vertical=18.dp),color=c.muted,fontSize=13.sp,lineHeight=20.sp)
                result.shifts.forEach { ReadingShiftCard(it) }
            } else {
                if(result.actions.isEmpty())Text("暂时没有找到有依据的行动建议。",Modifier.padding(vertical=18.dp),color=c.muted,fontSize=13.sp)
                result.actions.forEach { ReadingActionCard(it,owner) }
            }
            Row(Modifier.padding(top=5.dp),verticalAlignment=Alignment.CenterVertically) {
                TextButton(onClick={owner.generateInsights()},enabled=!owner.loading) { Text("重新生成",color=c.foreground) }
                TextButton(onClick={owner.openModelSettings()},enabled=!owner.loading) { Text("模型设置",color=c.muted) }
            }
        }
    }
}

@Composable
private fun ReadingShiftCard(shift:ReadingShift) {
    val c=MojiTheme.colors
    Column(Modifier.fillMaxWidth().padding(bottom=12.dp).clip(RoundedCornerShape(MojiTheme.corner(16))).background(c.surface).padding(16.dp)) {
        Text(shift.title,color=c.foreground,fontSize=15.sp,fontWeight=FontWeight.SemiBold,lineHeight=22.sp)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top=14.dp)) {
            if(maxWidth<300.dp)Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                ShiftSide("过去",shift.before,false,Modifier.fillMaxWidth());ShiftSide("现在",shift.after,true,Modifier.fillMaxWidth())
            } else Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.Top) {
                ShiftSide("过去",shift.before,false,Modifier.weight(1f));ShiftSide("现在",shift.after,true,Modifier.weight(1f))
            }
        }
        EvidenceList(shift.evidence)
    }
}

@Composable
private fun ShiftSide(label:String,text:String,current:Boolean,modifier:Modifier=Modifier) {
    val c=MojiTheme.colors
    Column(modifier.clip(RoundedCornerShape(MojiTheme.corner(12))).background(if(current)c.success.copy(alpha=.13f) else c.raised).padding(12.dp)) {
        Text(label,color=c.muted,fontSize=11.sp)
        Text(text,Modifier.padding(top=7.dp),color=c.foreground,fontSize=13.sp,lineHeight=21.sp)
    }
}

@Composable
private fun ReadingActionCard(action:ReadingAction,owner:ContentHubActivity) {
    val c=MojiTheme.colors
    Column(Modifier.fillMaxWidth().padding(bottom=12.dp).clip(RoundedCornerShape(MojiTheme.corner(16))).background(c.surface).padding(16.dp)) {
        Text(action.title,color=c.foreground,fontSize=15.sp,fontWeight=FontWeight.SemiBold,lineHeight=22.sp)
        Text(action.detail,Modifier.padding(top=9.dp),color=c.foreground,fontSize=14.sp,lineHeight=22.sp)
        EvidenceList(action.evidence)
        TextButton(onClick={owner.saveReadingAction(action)},enabled=!owner.loading,modifier=Modifier.align(Alignment.End)) {
            Text("保存到知识库",color=c.foreground,fontSize=13.sp)
        }
    }
}

@Composable
private fun EvidenceList(items:List<ReadingEvidence>) {
    val c=MojiTheme.colors
    Column(Modifier.fillMaxWidth().padding(top=13.dp).border(.5.dp,c.line,RoundedCornerShape(MojiTheme.corner(12))).padding(12.dp)) {
        Text("依据",color=c.muted,fontSize=11.sp)
        items.forEach { item ->
            val date=if(item.timestamp>0)runCatching { Instant.ofEpochSecond(item.timestamp).atZone(ZoneId.systemDefault()).toLocalDate().toString() }.getOrDefault("") else ""
            Text(listOfNotNull(if(item.thought)"想法" else "划线",item.chapter.takeIf { it.isNotBlank() },date.takeIf { it.isNotBlank() }).joinToString(" · "),
                Modifier.padding(top=9.dp),color=c.muted,fontSize=11.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(item.text,Modifier.padding(top=3.dp),color=c.foreground.copy(alpha=.85f),fontSize=12.sp,lineHeight=19.sp,maxLines=5,overflow=TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun ReadingModelDialog(owner:ContentHubActivity) {
    val c=MojiTheme.colors
    var base by remember(owner.modelBase) { mutableStateOf(owner.modelBase) }
    var model by remember(owner.modelName) { mutableStateOf(owner.modelName) }
    var key by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest={if(!owner.loading)owner.showModelSettings=false},containerColor=c.surface,titleContentColor=c.foreground,
        title={Text("模型设置")},text={
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("支持 OpenAI 兼容接口。只有点击生成时，才会发送本书阅读记录。",color=c.muted,fontSize=12.sp,lineHeight=19.sp)
                OutlinedTextField(base,{base=it.take(1000)},Modifier.fillMaxWidth().padding(top=12.dp),label={Text("服务地址")},
                    placeholder={Text("https://…/v1")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Uri))
                OutlinedTextField(model,{model=it.take(160)},Modifier.fillMaxWidth().padding(top=8.dp),label={Text("模型名称")},singleLine=true)
                OutlinedTextField(key,{key=it.take(2048)},Modifier.fillMaxWidth().padding(top=8.dp),label={Text(if(owner.modelKeyAvailable)"密钥（同一服务可留空）" else "API Key")},
                    singleLine=true,visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password))
                if(owner.error.isNotBlank())Text(owner.error,Modifier.padding(top=8.dp),color=c.danger,fontSize=12.sp)
                if(owner.modelConfigured)TextButton(onClick={owner.removeModel()},enabled=!owner.loading) { Text("移除模型",color=c.danger) }
            }
        },confirmButton={TextButton(onClick={owner.saveModel(base,model,key)},enabled=!owner.loading&&base.isNotBlank()&&model.isNotBlank()&&(owner.modelKeyAvailable||key.isNotBlank())) { Text("保存") }},
        dismissButton={TextButton(onClick={owner.showModelSettings=false},enabled=!owner.loading) { Text("取消") }})
}
