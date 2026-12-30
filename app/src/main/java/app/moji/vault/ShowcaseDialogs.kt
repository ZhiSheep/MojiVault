package app.moji.vault

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate

private val ink=Color(0xff1e1e21)
private val secondary=Color(0xff77767a)
private val blue=Color(0xff087feb)
private val brands=listOf("wave" to "默认","claude" to "Claude","x" to "X","spotify" to "Spotify","youtube" to "YouTube","github" to "GitHub","icloud" to "iCloud","cloudflare" to "Cloudflare","appstore" to "App Store","gemini" to "Gemini","fire" to "火焰","u" to "U")
private val currencies=listOf("CNY","USD","EUR","GBP","HKD","TRY","JPY")
private val cycles=listOf(SubscriptionMath.Cycle.ONCE to "仅一次",SubscriptionMath.Cycle.WEEKLY to "每周",SubscriptionMath.Cycle.MONTHLY to "每月",SubscriptionMath.Cycle.QUARTERLY to "每季",SubscriptionMath.Cycle.YEARLY to "每年")

@Composable internal fun ShowcaseDialogContent(state:ShowcaseState,dialog:ShowcaseDialog){
    Dialog(onDismissRequest={if(!state.busy)state.dialog=null},properties=DialogProperties(usePlatformDefaultWidth=false)){
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha=.36f)).clickable(enabled=!state.busy){state.dialog=null}){
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().imePadding().heightIn(max=720.dp)
                .clip(RoundedCornerShape(topStart=26.dp,topEnd=26.dp)).background(Color(0xfff8f5f3))
                .clickable(indication=null,interactionSource=remember{androidx.compose.foundation.interaction.MutableInteractionSource()}){}
                .padding(start=20.dp,end=20.dp,top=12.dp,bottom=16.dp)){
                Box(Modifier.align(Alignment.CenterHorizontally).width(32.dp).height(4.dp).clip(RoundedCornerShape(50)).background(Color(0xffc4bebc)))
                Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState()).fillMaxWidth()){
                    when(dialog){
                        is ShowcaseDialog.Detail -> Detail(state,dialog.entry)
                        is ShowcaseDialog.PlanEditor -> PlanEditor(state,dialog.plan)
                        is ShowcaseDialog.WalletEditor -> WalletEditor(state,dialog.wallet)
                        is ShowcaseDialog.DeletePlan -> DeletePlan(state,dialog.plan)
                        is ShowcaseDialog.DeleteWallet -> DeleteWallet(state,dialog.wallet)
                        ShowcaseDialog.Info -> {Title("订阅日历");Hint("订阅和钱包保存在本机。金额与余额由你填写；确认状态也由你手动标记。不同币种不会自动合计，可自行填写人民币参考金额。")}
                        ShowcaseDialog.Search -> Search(state)
                    }
                    state.error?.let{Text(it,Modifier.padding(top=10.dp),color=Color(0xffbd3737),fontSize=13.sp)}
                }
                if(dialog !is ShowcaseDialog.PlanEditor && dialog !is ShowcaseDialog.WalletEditor)
                    SheetButton("关闭",false,state.busy){state.dialog=null}
            }
        }
    }
}

@Composable private fun Title(title:String){Text(title,Modifier.padding(top=18.dp),color=ink,fontSize=20.sp,fontWeight=FontWeight.Bold)}
@Composable private fun Hint(text:String){Text(text,Modifier.padding(top=8.dp),color=secondary,fontSize=13.sp,lineHeight=20.sp)}
@Composable private fun SheetButton(text:String,primary:Boolean,busy:Boolean=false,action:()->Unit){
    Box(Modifier.fillMaxWidth().padding(top=12.dp).heightIn(min=48.dp).clip(RoundedCornerShape(14.dp))
        .background(if(primary)Color(0xff222328) else Color(0xffe9e5e2)).clickable(enabled=!busy,role=Role.Button,onClick=action),contentAlignment=Alignment.Center){Text(if(busy)"正在保存…" else text,color=if(primary)Color.White else ink,fontSize=15.sp,fontWeight=FontWeight.Medium)}
}
@Composable private fun Field(value:String,onChange:(String)->Unit,label:String,keyboard:KeyboardType=KeyboardType.Text,single:Boolean=true){
    OutlinedTextField(value=value,onValueChange=onChange,modifier=Modifier.fillMaxWidth().padding(top=12.dp),label={Text(label)},singleLine=single,maxLines=if(single)1 else 3,keyboardOptions=KeyboardOptions(keyboardType=keyboard),shape=RoundedCornerShape(13.dp))
}
@Composable private fun <T> Choices(label:String,values:List<Pair<T,String>>,selected:T,onChange:(T)->Unit){
    Text(label,Modifier.padding(top=16.dp,bottom=7.dp),color=secondary,fontSize=12.sp)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(7.dp)){
        values.forEach{(value,text)->Box(Modifier.clip(RoundedCornerShape(50)).background(if(value==selected)Color(0xff25262b) else Color(0xffe9e5e2)).clickable{onChange(value)}.padding(horizontal=13.dp,vertical=9.dp),contentAlignment=Alignment.Center){Text(text,color=if(value==selected)Color.White else ink,fontSize=12.sp)}}
    }
}
@Composable private fun BrandPicker(selected:String,onChange:(String)->Unit){
    Text("图标",Modifier.padding(top=16.dp,bottom=8.dp),color=secondary,fontSize=12.sp)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(10.dp)){
        brands.forEach{(id,label)->Column(Modifier.clip(RoundedCornerShape(12.dp)).border(if(id==selected)2.dp else 0.dp,if(id==selected)blue else Color.Transparent,RoundedCornerShape(12.dp)).clickable{onChange(id)}.padding(4.dp).semantics{contentDescription="图标 $label"},horizontalAlignment=Alignment.CenterHorizontally){ShowcaseBrand(id,36.dp);Text(label,Modifier.padding(top=3.dp),color=secondary,fontSize=9.sp)}}
    }
}
@Composable private fun DateField(date:LocalDate,onChange:(LocalDate)->Unit){
    val context=LocalContext.current
    Box(Modifier.fillMaxWidth().padding(top=14.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xffeae7e5)).clickable {
        DatePickerDialog(context,{_,year,month,day->runCatching{LocalDate.of(year,month+1,day)}.getOrNull()?.let(onChange)},date.year,date.monthValue-1,date.dayOfMonth).show()
    }.padding(14.dp)){Column{Text("首次扣费日期",color=secondary,fontSize=11.sp);Text("${date.year}年${date.monthValue}月${date.dayOfMonth}日",Modifier.padding(top=3.dp),color=ink,fontSize=15.sp)}}
}

@Composable private fun PlanEditor(state:ShowcaseState,plan:SubscriptionMath.Plan?){
    var name by remember(plan?.id){mutableStateOf(plan?.name?:"")};var brand by remember(plan?.id){mutableStateOf(plan?.brand?:"wave")}
    var currency by remember(plan?.id){mutableStateOf(plan?.currency?:"CNY")};var amount by remember(plan?.id){mutableStateOf(plan?.let{SubscriptionMath.editable(it.amountMinor,it.currency)}?:"")}
    var cny by remember(plan?.id){mutableStateOf(plan?.cnyMinor?.takeIf{plan.currency!="CNY"}?.let{SubscriptionMath.editable(it,"CNY")}?:"")}
    var date by remember(plan?.id){mutableStateOf(plan?.first?:LocalDate.now())};var cycle by remember(plan?.id){mutableStateOf(plan?.cycle?:SubscriptionMath.Cycle.MONTHLY)}
    var walletId by remember(plan?.id){mutableStateOf(plan?.walletId)};var note by remember(plan?.id){mutableStateOf(plan?.note?:"")};var active by remember(plan?.id){mutableStateOf(plan?.active()?:true)}
    Title(if(plan==null)"添加订阅" else "编辑订阅")
    Field(name,{name=it.take(100)},"名称");BrandPicker(brand){brand=it};Choices("币种",currencies.map{it to it},currency){currency=it}
    Field(amount,{amount=it.take(24)},"每次金额",KeyboardType.Decimal)
    if(currency!="CNY")Field(cny,{cny=it.take(24)},"人民币参考金额（选填）",KeyboardType.Decimal)
    DateField(date){date=it};Choices("重复方式",cycles,cycle){cycle=it}
    Choices("使用钱包",listOf<Pair<Long?,String>>(null to "不指定")+state.wallets.map{it.id as Long? to it.name},walletId){walletId=it}
    if(plan!=null)Row(Modifier.fillMaxWidth().padding(top=12.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("启用订阅",color=ink,fontSize=14.sp);Text("停用后不再生成新的账单",color=secondary,fontSize=11.sp)};Switch(checked=active,onCheckedChange={active=it})}
    Field(note,{note=it.take(1000)},"备注（选填）",single=false)
    SheetButton(if(plan==null)"添加订阅" else "保存修改",true,state.busy){
        try{
            val minor=SubscriptionMath.parseAmount(amount,currency,false);if(minor<=0)throw IllegalArgumentException("金额需要大于零")
            val reference=if(currency=="CNY")minor else if(cny.isBlank())null else SubscriptionMath.parseAmount(cny,"CNY",false)
            if(name.trim().isEmpty())throw IllegalArgumentException("请填写名称")
            state.savePlan(SubscriptionMath.Plan(plan?.id?:0L,name.trim(),brand,minor,currency,reference,date,cycle,walletId,if(active)null else plan?.end?:LocalDate.now(),note))
        }catch(e:Exception){state.error=e.message?:"请检查填写内容"}
    }
    if(plan!=null)SheetButton("删除订阅",false,state.busy){state.dialog=ShowcaseDialog.DeletePlan(plan)}
    SheetButton("取消",false,state.busy){state.dialog=null}
}

@Composable private fun WalletEditor(state:ShowcaseState,wallet:SubscriptionMath.Wallet?){
    var name by remember(wallet?.id){mutableStateOf(wallet?.name?:"")};var currency by remember(wallet?.id){mutableStateOf(wallet?.currency?:"CNY")}
    var negative by remember(wallet?.id){mutableStateOf((wallet?.balanceMinor?:0L)<0L)}
    var amount by remember(wallet?.id){mutableStateOf(wallet?.let{SubscriptionMath.editable(kotlin.math.abs(it.balanceMinor),it.currency)}?:"")}
    var cny by remember(wallet?.id){mutableStateOf(wallet?.cnyMinor?.takeIf{wallet.currency!="CNY"}?.let{SubscriptionMath.editable(kotlin.math.abs(it),"CNY")}?:"")}
    var brand by remember(wallet?.id){mutableStateOf(wallet?.brand?:"appstore")};var dark by remember(wallet?.id){mutableStateOf(wallet?.dark?:true)}
    Title(if(wallet==null)"添加钱包" else "编辑钱包");Hint("余额由你填写，确认订阅不会自动改变余额。")
    Field(name,{name=it.take(100)},"名称");BrandPicker(brand){brand=it};Choices("币种",currencies.map{it to it},currency){currency=it}
    Field(amount,{if(it.startsWith("-"))negative=true;amount=it.trimStart('-').take(24)},"当前余额",KeyboardType.Decimal)
    if(currency!="CNY")Field(cny,{if(it.startsWith("-"))negative=true;cny=it.trimStart('-').take(24)},"人民币参考金额（选填）",KeyboardType.Decimal)
    Row(Modifier.fillMaxWidth().padding(top=10.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("负余额",color=ink,fontSize=14.sp);Text("适用于欠款或透支",color=secondary,fontSize=11.sp)};Switch(checked=negative,onCheckedChange={negative=it})}
    Choices("卡片颜色",listOf(true to "深蓝",false to "浅色"),dark){dark=it}
    SheetButton(if(wallet==null)"添加钱包" else "保存修改",true,state.busy){
        try{if(name.trim().isEmpty())throw IllegalArgumentException("请填写名称");val sign=if(negative)-1 else 1;val balance=SubscriptionMath.parseAmount(amount,currency,false)*sign
            val reference=if(currency=="CNY")balance else if(cny.isBlank())null else SubscriptionMath.parseAmount(cny,"CNY",false)*sign
            state.saveWallet(SubscriptionMath.Wallet(wallet?.id?:0L,name.trim(),currency,balance,reference,brand,dark))
        }catch(e:Exception){state.error=e.message?:"请检查填写内容"}
    }
    if(wallet!=null)SheetButton("删除钱包",false,state.busy){state.dialog=ShowcaseDialog.DeleteWallet(wallet)}
    SheetButton("取消",false,state.busy){state.dialog=null}
}

@Composable private fun Detail(state:ShowcaseState,item:SubscriptionMath.Entry){
    Row(Modifier.fillMaxWidth().padding(top=20.dp),verticalAlignment=Alignment.CenterVertically){ShowcaseBrand(item.plan.brand,52.dp);Column(Modifier.weight(1f).padding(start=12.dp)){Text(item.plan.name,color=ink,fontSize=18.sp,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis);Text("${item.date.year}年${item.date.monthValue}月${item.date.dayOfMonth}日 ${weekday(item.date)}",Modifier.padding(top=4.dp),color=secondary,fontSize=12.sp)}}
    Text(SubscriptionMath.amount(item.amountMinor,item.currency),Modifier.padding(top=20.dp),color=ink,fontSize=29.sp,fontWeight=FontWeight.Bold,style=TextStyle(fontFeatureSettings="tnum"))
    if(item.currency!="CNY")Text(item.cnyMinor?.let{"人民币参考 ${SubscriptionMath.amount(it,"CNY")}"}?:"未填写人民币参考金额",Modifier.padding(top=3.dp),color=secondary,fontSize=13.sp)
    Hint(if(item.paid)"已由你确认；此记录不会自动修改钱包余额。" else "待确认；此处不会自动扣款或读取银行信息。")
    if(item.plan.note.isNotBlank())Hint(item.plan.note)
    SheetButton(if(item.paid)"撤销确认" else "标记已确认",true,state.busy){state.setPaid(item,!item.paid)}
    val ctx=androidx.compose.ui.platform.LocalContext.current
    val alerts=remember(ctx){ctx.getSharedPreferences("subscription-alerts",0)}
    val id=item.plan.id
    var lead by remember(id){mutableStateOf(alerts.getInt("lead-$id",0))}
    var minute by remember(id){mutableStateOf(alerts.getInt("minute-$id",540))}
    Choices("每期提醒 · 本机设置",listOf(-1 to "关闭",0 to "当天",1 to "提前 1 天",3 to "提前 3 天",7 to "提前 7 天"),lead){
        lead=it
        alerts.edit().putInt("lead-$id",it).apply()
        VpsLink.kick(ctx)
    }
    if(lead>=0){
        SheetButton("提醒时间  "+java.util.Locale.ROOT.let{String.format(it,"%02d:%02d",minute/60,minute%60)},false,state.busy){
            android.app.TimePickerDialog(ctx,{_,h,m->
                minute=h*60+m
                alerts.edit().putInt("minute-$id",minute).apply()
                VpsLink.kick(ctx)
            },minute/60,minute%60,true).show()
        }
        Hint("需开启个人服务器提醒并同步成功。提前时间已过时，改在到期日同一时刻提醒。")
        SheetButton("管理服务器提醒",false,state.busy){
            ctx.startActivity(android.content.Intent(ctx,BackupActivity::class.java).putExtra("startAction","server"))
        }
    }
    SheetButton("编辑订阅",false,state.busy){state.dialog=ShowcaseDialog.PlanEditor(item.plan)}
}
@Composable private fun DeletePlan(state:ShowcaseState,plan:SubscriptionMath.Plan){Title("删除 ${plan.name}？");Hint("删除后，该订阅及其确认记录会一并移除。钱包余额不会改变。")
    SheetButton("删除订阅",true,state.busy){state.deletePlan(plan.id)};SheetButton("返回",false,state.busy){state.dialog=ShowcaseDialog.PlanEditor(plan)}}
@Composable private fun DeleteWallet(state:ShowcaseState,wallet:SubscriptionMath.Wallet){Title("删除 ${wallet.name}？");Hint("相关订阅会保留，但不再关联这个钱包。")
    SheetButton("删除钱包",true,state.busy){state.deleteWallet(wallet.id)};SheetButton("返回",false,state.busy){state.dialog=ShowcaseDialog.WalletEditor(wallet)}}
@Composable private fun Search(state:ShowcaseState){
    var query by remember{mutableStateOf("")};Title("搜索订阅")
    BasicTextField(value=query,onValueChange={query=it.take(80)},singleLine=true,textStyle=TextStyle(color=ink,fontSize=16.sp),cursorBrush=SolidColor(blue),modifier=Modifier.fillMaxWidth().padding(top=12.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xffeae8e7)).padding(14.dp).semantics{contentDescription="搜索订阅"},decorationBox={inner->Box{if(query.isEmpty())Text("搜索名称",color=secondary,fontSize=15.sp);inner()}})
    val matches=state.plans.filter{it.name.contains(query,ignoreCase=true)}
    if(matches.isEmpty())Hint("没有找到订阅")
    matches.forEach{p->Row(Modifier.fillMaxWidth().heightIn(min=52.dp).clickable{state.dialog=ShowcaseDialog.PlanEditor(p)},verticalAlignment=Alignment.CenterVertically){ShowcaseBrand(p.brand,30.dp);Column(Modifier.weight(1f).padding(start=10.dp)){Text(p.name,color=ink,fontSize=14.sp,maxLines=1,overflow=TextOverflow.Ellipsis);if(!p.active())Text("已停用",color=secondary,fontSize=11.sp)};Text(SubscriptionMath.amount(p.amountMinor,p.currency),color=secondary,fontSize=12.sp)}}
}
