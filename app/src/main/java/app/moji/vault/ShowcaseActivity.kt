package app.moji.vault

import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowInsetsController
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.Executors

/** The reference calendar, backed by local records and explicit confirmations. */
internal class ShowcaseActivity : MojiActivity() {
    private lateinit var state: ShowcaseState
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SecurityWindow.apply(this,window)
        state = ShowcaseState(this)
        state.page = savedInstanceState?.getInt("page", 0)?.coerceIn(0, 3) ?: 0
        savedInstanceState?.getString("month")?.let { runCatching { YearMonth.parse(it) }.getOrNull() }?.let { state.month = it }
        state.selectedDay = (savedInstanceState?.getInt("day", LocalDate.now().dayOfMonth) ?: LocalDate.now().dayOfMonth).coerceIn(1,state.month.lengthOfMonth())
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.isNavigationBarContrastEnforced = false
        val root = FrameLayout(this)
        val content = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { ShowcaseContent(state) }
        }
        val chrome = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { ShowcaseChrome(this@ShowcaseActivity, content, state) }
        }
        root.addView(content, FrameLayout.LayoutParams(-1,-1));root.addView(chrome, FrameLayout.LayoutParams(-1,-1));setContentView(root)
        root.post { root.windowInsetsController?.setSystemBarsAppearance(WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS) }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { when { state.dialog!=null -> state.dialog=null;state.page!=0 -> state.page=0;else -> finish() } }
        })
        if(savedInstanceState==null) state.reminder=VpsLink.event(intent.getStringExtra("reminder_event"))
        state.reminder?.let { (_,date) -> state.month=YearMonth.from(date);state.selectedDay=date.dayOfMonth;state.page=1 }
        state.reload()
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("page",state.page);outState.putString("month",state.month.toString());outState.putInt("day",state.selectedDay);super.onSaveInstanceState(outState)
    }
    override fun onResume() { super.onResume();SecurityWindow.apply(this,window);state.refreshDate() }
    override fun onStop(){super.onStop();DayWidget.refresh(this)}
    override fun onDestroy() { state.dispose(); super.onDestroy() }
}

internal class ShowcaseState(activity: ShowcaseActivity) {
    private val store=SubscriptionStore.get(activity.applicationContext)
    private val executor=Executors.newSingleThreadExecutor()
    private val main=Handler(Looper.getMainLooper())
    private var disposed=false
    private var reloadPending=false
    var page by mutableIntStateOf(0)
    var selectedDay by mutableIntStateOf(LocalDate.now().dayOfMonth)
    var month by mutableStateOf(YearMonth.now())
    var today by mutableStateOf(LocalDate.now()); private set
    var plans by mutableStateOf<List<SubscriptionMath.Plan>>(emptyList()); private set
    var wallets by mutableStateOf<List<SubscriptionMath.Wallet>>(emptyList()); private set
    var payments by mutableStateOf<List<SubscriptionMath.Payment>>(emptyList()); private set
    private var activeDialog by mutableStateOf<ShowcaseDialog?>(null)
    var dialog:ShowcaseDialog?
        get()=activeDialog
        set(value){activeDialog=value;error=null}
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null)
    var loaded by mutableStateOf(false); private set
    var reminder:Pair<Long,LocalDate>?=null

    fun changeMonth(offset: Long) { val next=month.plusMonths(offset);if(next.year in 1900..2100){month=next;selectedDay=selectedDay.coerceAtMost(next.lengthOfMonth());reload()} }
    fun refreshDate() { val current=LocalDate.now();if(today!=current){today=current;reload()} }
    fun reload() = work(false) { }
    fun savePlan(plan:SubscriptionMath.Plan) = work { store.savePlan(plan) }
    fun saveWallet(wallet:SubscriptionMath.Wallet) = work { store.saveWallet(wallet) }
    fun deletePlan(id:Long) = work { store.deletePlan(id) }
    fun deleteWallet(id:Long) = work { store.deleteWallet(id) }
    fun setPaid(entry:SubscriptionMath.Entry,paid:Boolean) = work { store.setPaid(entry.plan.id,entry.date,paid) }
    private fun work(close:Boolean=true, task:()->Unit) {
        if(busy){if(!close)reloadPending=true;return}
        busy=true;error=null
        val requestedMonth=month;val requestedDate=today
        executor.execute {
            val result=runCatching { task();store.load(requestedMonth,requestedDate) }
            main.post {
                if(!disposed){busy=false;loaded=true;result.onSuccess { plans=it.plans;wallets=it.wallets;payments=it.payments;if(close)dialog=null
                    reminder?.let { (id,date) ->
                        reminder=null
                        val entry=SubscriptionMath.inMonth(plans,payments,YearMonth.from(date)).firstOrNull { item->item.plan.id==id && item.date==date }
                        if(entry!=null) dialog=ShowcaseDialog.Detail(entry) else error="该期订阅已变更或移除"
                    } }
                    .onFailure { error=it.message?.takeIf(String::isNotBlank) ?: "操作未完成，请重试" }
                    if(reloadPending){reloadPending=false;reload()} }
            }
        }
    }
    fun dispose(){disposed=true;executor.shutdown()}
}

internal sealed interface ShowcaseDialog {
    data class Detail(val entry: SubscriptionMath.Entry):ShowcaseDialog
    data class PlanEditor(val plan: SubscriptionMath.Plan?=null):ShowcaseDialog
    data class WalletEditor(val wallet: SubscriptionMath.Wallet?=null):ShowcaseDialog
    data class DeletePlan(val plan: SubscriptionMath.Plan):ShowcaseDialog
    data class DeleteWallet(val wallet: SubscriptionMath.Wallet):ShowcaseDialog
    data object Info:ShowcaseDialog
    data object Search:ShowcaseDialog
}
