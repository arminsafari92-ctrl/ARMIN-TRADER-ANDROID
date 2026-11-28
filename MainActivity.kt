package com.armintrader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

private val BG = Color(0xFF080D12)
private val PANEL = Color(0xFF111A22)
private val PANEL2 = Color(0xFF17232D)
private val GREEN = Color(0xFF00D68F)
private val RED = Color(0xFFFF5263)
private val MUTED = Color(0xFF82919D)
private val WHITE = Color(0xFFEAF1F5)
private val client = OkHttpClient()

data class Candle(val time: Long, val open: Double, val high: Double, val low: Double, val close: Double, val volume: Double)
data class Market(val label: String, val symbol: String, val type: String)

private val markets = listOf(
    Market("بیت‌کوین", "BTCUSDT", "CRYPTO"), Market("اتریوم", "ETHUSDT", "CRYPTO"),
    Market("سولانا", "SOLUSDT", "CRYPTO"), Market("طلا (XAU/USD)", "XAUUSD", "GOLD"),
    Market("نقره (XAG/USD)", "XAGUSD", "GOLD"), Market("BNB", "BNBUSDT", "CRYPTO")
)
private val intervals = listOf("1m", "5m", "15m", "30m", "1h", "4h", "1d", "1w", "1M")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("armin_trader", MODE_PRIVATE)
        setContent {
            var dark by remember { mutableStateOf(prefs.getBoolean("dark", true)) }
            ArminApp(dark = dark, onTheme = { dark = it; prefs.edit().putBoolean("dark", it).apply() }, prefs = prefs)
        }
    }
}

@Composable
fun ArminApp(dark: Boolean, onTheme: (Boolean) -> Unit, prefs: android.content.SharedPreferences) {
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(markets.first { it.symbol == "XAUUSD" }) }
    var interval by remember { mutableStateOf("15m") }
    var candles by remember { mutableStateOf<List<Candle>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var olderLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("چارت") }
    var indicator by remember { mutableStateOf("EMA 20") }
    var drawTool by remember { mutableStateOf("انتخاب") }
    var showMenu by remember { mutableStateOf(false) }
    var symbolQuery by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf(prefs.getString("twelvedata_key", "") ?: "") }
    var keyDialog by remember { mutableStateOf(false) }
    var watch by remember { mutableStateOf(prefs.getString("watch", "BTCUSDT,ETHUSDT,XAUUSD").orEmpty().split(",").filter { it.isNotBlank() }) }
    val bg = if (dark) BG else Color(0xFFF3F6F8)
    val panel = if (dark) PANEL else Color.White
    val fg = if (dark) WHITE else Color(0xFF17232D)

    fun load() {
        scope.launch {
            loading = true; error = ""
            try {
                candles = withContext(Dispatchers.IO) { fetchCandles(selected, interval, apiKey) }
                if (candles.isEmpty()) error = "داده‌ای دریافت نشد"
            } catch (e: Exception) { error = e.message ?: "خطا در دریافت اطلاعات" }
            loading = false
        }
    }
    fun loadOlder() {
        if (selected.type != "CRYPTO" || candles.isEmpty() || olderLoading) return
        scope.launch {
            olderLoading = true
            try {
                val older = withContext(Dispatchers.IO) { fetchCandles(selected, interval, apiKey, candles.first().time - 1L) }
                candles = (older + candles).distinctBy { it.time }.sortedBy { it.time }
                if (older.isEmpty()) error = "داده قدیمی‌تری از سرویس دریافت نشد"
            } catch (e: Exception) { error = e.message ?: "خطا در دریافت تاریخچه" }
            olderLoading = false
        }
    }
    LaunchedEffect(selected, interval, apiKey) {
        load()
        while (true) { delay(30_000); load() }
    }
    LaunchedEffect(selected) { tab = "چارت" }

    MaterialTheme(colorScheme = darkColorScheme(background = bg, surface = panel, primary = GREEN, onBackground = fg, onSurface = fg)) {
        Surface(modifier = Modifier.fillMaxSize(), color = bg) {
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("ARMIN TRADER", color = GREEN, fontWeight = FontWeight.Black, fontSize = 21.sp)
                        Text("تحلیل حرفه‌ای بازار", color = MUTED, fontSize = 11.sp)
                    }
                    Text(if (dark) "☀" else "☾", color = fg, fontSize = 22.sp, modifier = Modifier.clickable { onTheme(!dark) }.padding(8.dp))
                    Text("⚙", color = fg, fontSize = 22.sp, modifier = Modifier.clickable { keyDialog = true }.padding(8.dp))
                }
                Row(Modifier.fillMaxWidth().background(panel, RoundedCornerShape(12.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(selected.label, color = fg, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(selected.symbol, color = MUTED, fontSize = 11.sp)
                    }
                    TextButton(onClick = { showMenu = true }) { Text("تغییر نماد ▾", color = GREEN) }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        Column(Modifier.widthIn(min = 250.dp, max = 300.dp).padding(8.dp)) {
                            OutlinedTextField(value = symbolQuery, onValueChange = { symbolQuery = it }, label = { Text("جستجوی نماد") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            markets.filter { it.symbol.contains(symbolQuery, true) || it.label.contains(symbolQuery, true) }.forEach { m ->
                                DropdownMenuItem(text = { Column { Text(m.label); Text(m.symbol, color = GREEN, fontSize = 10.sp) } }, onClick = { selected = m; showMenu = false; symbolQuery = "" })
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (candles.isNotEmpty()) {
                    val last = candles.last().close
                    val prev = candles.getOrNull(candles.lastIndex - 1)?.close ?: last
                    val change = if (prev != 0.0) (last - prev) / prev * 100 else 0.0
                    Row(Modifier.fillMaxWidth().background(panel, RoundedCornerShape(12.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(formatPrice(last), color = fg, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Text("آخرین قیمت دریافتی", color = MUTED, fontSize = 10.sp)
                        }
                        Text(String.format(Locale.US, "%+.2f%%", change), color = if (change >= 0) GREEN else RED, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    intervals.forEach { tf ->
                        FilterChip(selected = interval == tf, onClick = { interval = tf }, label = { Text(tf) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("چارت", "اندیکاتورها", "واچ‌لیست", "تحلیل").forEach { name ->
                        val active = tab == name
                        Text(name, color = if (active) GREEN else MUTED, fontSize = 12.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f).background(if (active) PANEL2 else panel, RoundedCornerShape(8.dp)).clickable { tab = name }.padding(vertical = 10.dp), textAlign = TextAlign.Center)
                    }
                }
                Spacer(Modifier.height(8.dp))
                when (tab) {
                    "چارت" -> {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("نمودار کندلی", color = fg, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text(if (loading) "در حال دریافت…" else "● متصل / آخرین دریافت", color = if (loading) MUTED else GREEN, fontSize = 10.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        if (candles.isNotEmpty()) {
                            Column(Modifier.fillMaxWidth().weight(1f).background(panel, RoundedCornerShape(12.dp)).padding(8.dp)) {
                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    listOf("انتخاب", "خط افقی", "خط عمودی", "خط روند", "مستطیل", "کانال", "فیبوناچی", "پاک کردن").forEach { tool ->
                                        FilterChip(selected = drawTool == tool, onClick = { drawTool = tool }, label = { Text(tool, fontSize = 10.sp) })
                                    }
                                }
                                CandleChart(candles, indicator, Modifier.fillMaxWidth().weight(1f), drawTool, prefs, "${selected.symbol}_$interval")
                                if (selected.type == "CRYPTO") {
                                    TextButton(onClick = { loadOlder() }, enabled = !olderLoading) {
                                        Text(if (olderLoading) "در حال دریافت تاریخچه…" else "← دریافت کندل‌های قدیمی‌تر", color = GREEN, fontSize = 11.sp)
                                    }
                                }
                            }
                        } else {
                            Box(Modifier.fillMaxWidth().weight(1f).background(panel, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                                Text(if (loading) "در حال بارگذاری داده بازار…" else error.ifBlank { "برای نمایش نمودار، داده دریافت کنید" }, color = MUTED, textAlign = TextAlign.Center)
                            }
                        }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("EMA 20", "EMA 50", "SMA 20", "Bollinger", "MACD", "RSI", "بدون اندیکاتور").forEach { x ->
                                FilterChip(selected = indicator == x, onClick = { indicator = x }, label = { Text(x, fontSize = 11.sp) })
                            }
                        }
                        Text("با دو انگشت زوم کنید و با کشیدن نمودار، محدوده را جابه‌جا کنید.", color = MUTED, fontSize = 10.sp, modifier = Modifier.padding(vertical = 5.dp))
                    }
                    "اندیکاتورها" -> IndicatorScreen(candles, fg, panel)
                    "واچ‌لیست" -> {
                        Text("نمادهای منتخب", color = fg, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
                        LazyColumn(Modifier.weight(1f)) {
                            items(markets.filter { watch.contains(it.symbol) }) { m ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).background(panel, RoundedCornerShape(10.dp)).clickable { selected = m; tab = "چارت" }.padding(14.dp)) {
                                    Text(m.label, color = fg, modifier = Modifier.weight(1f).clickable { selected = m; tab = "چارت" })
                                    Text(m.symbol, color = GREEN, fontSize = 11.sp)
                                    Text("×", color = RED, fontSize = 20.sp, modifier = Modifier.padding(start = 12.dp).clickable { watch = watch.filterNot { it == m.symbol }; prefs.edit().putString("watch", watch.joinToString(",")).apply() })
                                }
                            }
                        }
                        TextButton(onClick = {
                            val next = markets.firstOrNull { !watch.contains(it.symbol) }
                            if (next != null) { watch = watch + next.symbol; prefs.edit().putString("watch", watch.joinToString(",")).apply() }
                        }) { Text("+ افزودن نماد", color = GREEN) }
                    }
                    else -> AnalysisScreen(candles, fg, panel)
                }
                if (error.isNotBlank()) Text(error, color = RED, fontSize = 11.sp, modifier = Modifier.padding(5.dp))
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("داده‌ها ممکن است با تأخیر باشند", color = MUTED, fontSize = 9.sp)
                    TextButton(onClick = { load() }) { Text("↻ بروزرسانی", color = GREEN, fontSize = 11.sp) }
                }
            }
        }
    }
    if (keyDialog) {
        AlertDialog(onDismissRequest = { keyDialog = false }, title = { Text("تنظیمات داده بازار") },
            text = { Column {
                Text("کلید رایگان Twelve Data برای دریافت کندل تاریخی XAU/USD و XAG/USD", fontSize = 12.sp)
                OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("Twelve Data API Key") }, singleLine = true)
                Text("بدون کلید فقط قیمت لحظه‌ای نمایش داده می‌شود و نمودار تاریخی طلا ساخته نمی‌شود. کلید را از وب‌سایت Twelve Data دریافت و اینجا ذخیره کن.", color = MUTED, fontSize = 10.sp)
            } },
            confirmButton = { TextButton(onClick = { prefs.edit().putString("twelvedata_key", apiKey).apply(); keyDialog = false; load() }) { Text("ذخیره") } },
            dismissButton = { TextButton(onClick = { keyDialog = false }) { Text("بستن") } })
    }
}

private suspend fun fetchCandles(m: Market, tf: String, key: String, endTime: Long? = null): List<Candle> {
    if (m.type == "CRYPTO") {
        val endParam = endTime?.let { "&endTime=$it" } ?: ""
        val url = "https://data-api.binance.vision/api/v3/klines?symbol=${m.symbol}&interval=$tf&limit=300$endParam"
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) error("خطای سرور بازار: ${r.code}")
            val arr = JSONArray(r.body?.string() ?: "[]")
            return (0 until arr.length()).map { i ->
                val a = arr.getJSONArray(i)
                Candle(a.getLong(0), a.getString(1).toDouble(), a.getString(2).toDouble(), a.getString(3).toDouble(), a.getString(4).toDouble(), a.getString(5).toDouble())
            }
        }
    }
    val tdInterval = when (tf) {
        "1m" -> "1min"; "5m" -> "5min"; "15m" -> "15min"; "30m" -> "30min"
        "1h" -> "1h"; "4h" -> "4h"; "1d" -> "1day"; "1w" -> "1week"; "1M" -> "1month"
        else -> "5min"
    }
    val metal = if (m.symbol == "XAUUSD") "XAU/USD" else "XAG/USD"
    if (key.isNotBlank()) {
        val encodedSymbol = java.net.URLEncoder.encode(metal, "UTF-8")
        val url = "https://api.twelvedata.com/time_series?symbol=$encodedSymbol&interval=$tdInterval&outputsize=300&apikey=${java.net.URLEncoder.encode(key, "UTF-8") }"
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) error("خطای Twelve Data: ${r.code}")
            val obj = org.json.JSONObject(r.body?.string() ?: "{}")
            if (obj.has("status") && obj.optString("status") == "error") error(obj.optString("message", "خطای سرویس داده طلا"))
            val values = obj.optJSONArray("values") ?: error(obj.optString("message", "داده کندلی طلا دریافت نشد"))
            return (0 until values.length()).map { i ->
                val v = values.getJSONObject(i)
                val time = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(v.getString("datetime"))?.time ?: 0L
                Candle(time, v.getString("open").toDouble(), v.getString("high").toDouble(), v.getString("low").toDouble(), v.getString("close").toDouble(), v.optString("volume", "0").toDoubleOrNull() ?: 0.0)
            }.reversed()
        }
    }
    val goldSymbol = if (m.symbol == "XAUUSD") "XAU" else "XAG"
    val req = Request.Builder().url("https://api.gold-api.com/price/$goldSymbol").build()
    client.newCall(req).execute().use { r ->
        if (!r.isSuccessful) error("خطای دریافت قیمت فلزات: ${r.code}")
        val obj = org.json.JSONObject(r.body?.string() ?: "{}")
        val price = obj.optDouble("price", Double.NaN)
        if (!price.isFinite()) error("قیمت فلز در پاسخ API پیدا نشد")
        val now = System.currentTimeMillis()
        // Live quote only. Historical OHLC is intentionally not fabricated.
        return listOf(Candle(now, price, price, price, price, 0.0))
    }
}

private fun formatPrice(v: Double): String = if (v >= 1000) String.format(Locale.US, "%,.2f", v) else String.format(Locale.US, "%.5f", v)

@Composable
fun CandleChart(data: List<Candle>, indicator: String, modifier: Modifier = Modifier, drawTool: String = "انتخاب", prefs: android.content.SharedPreferences, storageKey: String) {
    var zoom by remember { mutableFloatStateOf(1.25f) }
    var shift by remember { mutableFloatStateOf(0f) }
    var crosshair by remember { mutableStateOf<Offset?>(null) }
    fun readMarks(): Triple<List<Pair<Offset, Offset>>, List<Float>, List<Float>> {
        return try {
            val root = org.json.JSONObject(prefs.getString("drawings_$storageKey", "{}") ?: "{}")
            val lines = root.optJSONArray("lines") ?: JSONArray()
            val levels = root.optJSONArray("levels") ?: JSONArray()
            val verticals = root.optJSONArray("verticals") ?: JSONArray()
            val pairs = (0 until lines.length()).mapNotNull { i ->
                val a = lines.optJSONArray(i) ?: return@mapNotNull null
                if (a.length() < 4) null else Offset(a.getDouble(0).toFloat(), a.getDouble(1).toFloat()) to Offset(a.getDouble(2).toFloat(), a.getDouble(3).toFloat())
            }
            Triple(pairs, (0 until levels.length()).map { levels.getDouble(it).toFloat() }, (0 until verticals.length()).map { verticals.getDouble(it).toFloat() })
        } catch (_: Exception) { Triple(emptyList(), emptyList(), emptyList()) }
    }
    var drawings by remember(storageKey) { mutableStateOf(readMarks().first) }
    var pendingAnchor by remember(storageKey) { mutableStateOf<Offset?>(null) }
    var horizontalLevels by remember(storageKey) { mutableStateOf(readMarks().second) }
    var verticalLevels by remember(storageKey) { mutableStateOf(readMarks().third) }
    fun saveMarks() {
        val root = org.json.JSONObject()
        val lines = JSONArray(); drawings.forEach { (a,b) -> lines.put(JSONArray().put(a.x).put(a.y).put(b.x).put(b.y)) }
        val levels = JSONArray(); horizontalLevels.forEach { levels.put(it) }
        val verticals = JSONArray(); verticalLevels.forEach { verticals.put(it) }
        root.put("lines", lines); root.put("levels", levels); root.put("verticals", verticals)
        prefs.edit().putString("drawings_$storageKey", root.toString()).apply()
    }
    Canvas(modifier.pointerInput(data.size) {
        detectTransformGestures { centroid, pan, scale, _ ->
            zoom = (zoom * scale).coerceIn(0.65f, 8f)
            shift = (shift + pan.x).coerceIn(-size.width * 1.5f, size.width * 1.5f)
            crosshair = centroid
        }
    }.pointerInput(data.size, drawTool) {
        detectTapGestures { point ->
            crosshair = point
            val normalized = Offset((point.x / size.width).coerceIn(0f,1f), (point.y / size.height).coerceIn(0f,1f))
            when (drawTool) {
                "خط افقی" -> { horizontalLevels = horizontalLevels + normalized.y; saveMarks() }
                "خط عمودی" -> { verticalLevels = verticalLevels + normalized.x; saveMarks() }
                "پاک کردن" -> { drawings = emptyList(); horizontalLevels = emptyList(); verticalLevels = emptyList(); pendingAnchor = null; saveMarks() }
                "خط روند" -> { val first=pendingAnchor; if(first==null) pendingAnchor=normalized else { drawings=drawings+(first to normalized); pendingAnchor=null; saveMarks() } }
                "مستطیل" -> { val first=pendingAnchor; if(first==null) pendingAnchor=normalized else {
                    val a=Offset(first.x,first.y); val b=Offset(normalized.x,first.y); val c=normalized; val d=Offset(first.x,normalized.y)
                    drawings=drawings+listOf(a to b,b to c,c to d,d to a); pendingAnchor=null; saveMarks()
                } }
                "کانال" -> { val first=pendingAnchor; if(first==null) pendingAnchor=normalized else {
                    val dy=(normalized.y-first.y); val offset=Offset(0f,0.06f)
                    drawings=drawings+listOf(first to normalized,(first+offset) to (normalized+offset)); pendingAnchor=null; saveMarks()
                } }
                "فیبوناچی" -> { val first=pendingAnchor; if(first==null) pendingAnchor=normalized else {
                    val topY=min(first.y,normalized.y); val bottomY=max(first.y,normalized.y)
                    horizontalLevels=horizontalLevels+listOf(topY,topY+(bottomY-topY)*.236f,topY+(bottomY-topY)*.382f,topY+(bottomY-topY)*.5f,topY+(bottomY-topY)*.618f,bottomY); pendingAnchor=null; saveMarks()
                } }
            }
        }
    }) {
        if(data.isEmpty() || size.width<=0f || size.height<=0f) return@Canvas
        val rightAxis=66f; val left=8f; val right=size.width-rightAxis; val top=22f
        val mainBottom=size.height*.69f; val volumeTop=size.height*.73f; val volumeBottom=size.height*.88f; val rsiTop=size.height*.91f
        val chartW=right-left; val visible=min(data.size,max(18,(data.size/zoom).toInt())); val step=chartW/visible
        val offset=(shift/max(step,1f)).toInt(); val start=(data.size-visible-offset).coerceIn(0,max(0,data.size-visible))
        val slice=data.subList(start,start+visible); val lo=slice.minOf{it.low}; val hi=slice.maxOf{it.high}
        val pad=max((hi-lo)*.07,hi*.00015); val minP=lo-pad; val maxP=hi+pad; val range=max(maxP-minP,1e-9)
        fun y(v:Double)=mainBottom-((v-minP)/range).toFloat()*(mainBottom-top)
        val axisPaint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.LTGRAY;textSize=10f}
        val grid=MUTED.copy(alpha=.23f)
        for(i in 0..5){val gy=top+(mainBottom-top)*i/5f;drawLine(grid,Offset(left,gy),Offset(right,gy),1f);drawContext.canvas.nativeCanvas.drawText(formatPrice(maxP-range*i/5.0),right+5f,gy+4f,axisPaint)}
        for(i in 0..6){val gx=left+chartW*i/6f;drawLine(grid,Offset(gx,top),Offset(gx,volumeBottom),.7f);val idx=(i*(slice.size-1)/6).coerceIn(0,slice.lastIndex);val date=java.text.SimpleDateFormat("MM-dd HH:mm",Locale.US).format(java.util.Date(slice[idx].time));drawContext.canvas.nativeCanvas.drawText(date,gx-22f,size.height-3f,axisPaint.apply{textSize=8f})}
        val maxVol=max(slice.maxOf{it.volume},1.0);val bodyW=max(2f,step*.66f)
        slice.forEachIndexed{i,c->val x=left+step*i+step/2;val col=if(c.close>=c.open)GREEN else RED;drawLine(col,Offset(x,y(c.high)),Offset(x,y(c.low)),max(1f,step*.12f));val y1=y(max(c.open,c.close));val y2=y(min(c.open,c.close));drawRect(col,Offset(x-bodyW/2,y1),androidx.compose.ui.geometry.Size(bodyW,max(1.5f,y2-y1)));val vh=((c.volume/maxVol).toFloat()*(volumeBottom-volumeTop)).coerceAtLeast(1f);drawRect(col.copy(alpha=.55f),Offset(x-bodyW/2,volumeBottom-vh),androidx.compose.ui.geometry.Size(bodyW,vh))}
        val closes=slice.map{it.close};val values:List<Double?> = when(indicator){"EMA 20"->ema(closes,20);"EMA 50"->ema(closes,50);"SMA 20"->sma(closes,20);else->emptyList()}
        if(values.isNotEmpty()){val path=Path();var started=false;values.forEachIndexed{i,v->if(v!=null){val p=Offset(left+step*i+step/2,y(v));if(!started){path.moveTo(p.x,p.y);started=true}else path.lineTo(p.x,p.y)}};drawPath(path,Color(0xFFFFC857),style=Stroke(2.2f,cap=StrokeCap.Round))}
        if (indicator == "Bollinger") {
            val mid = sma(closes, 20)
            val upper = closes.indices.map { i -> if (i < 19) null else { val avg = closes.subList(i-19, i+1).average(); val sd = kotlin.math.sqrt(closes.subList(i-19, i+1).map { (it-avg)*(it-avg) }.average()); avg + 2*sd } }
            val lower = closes.indices.map { i -> if (i < 19) null else { val avg = closes.subList(i-19, i+1).average(); val sd = kotlin.math.sqrt(closes.subList(i-19, i+1).map { (it-avg)*(it-avg) }.average()); avg - 2*sd } }
            listOf(mid, upper, lower).forEachIndexed { n, series -> val path=Path(); var begun=false; series.forEachIndexed { i,v -> if(v!=null){val p=Offset(left+step*i+step/2,y(v));if(!begun){path.moveTo(p.x,p.y);begun=true}else path.lineTo(p.x,p.y)} }; if(begun) drawPath(path, if(n==0) Color(0xFFFFC857) else Color(0xFF4DA3FF), style=Stroke(1.5f)) }
        }
        drawLine(MUTED.copy(alpha=.5f),Offset(left,volumeTop-3),Offset(right,volumeTop-3),1f)
        drawContext.canvas.nativeCanvas.drawText("VOL",left+3,volumeTop+11,axisPaint)
        if (indicator == "MACD") {
            drawLine(MUTED.copy(alpha=.5f),Offset(left,rsiTop-4),Offset(right,rsiTop-4),1f)
            drawContext.canvas.nativeCanvas.drawText("MACD 12 / 26 / 9",left+3,rsiTop+10,axisPaint)
            val macdSeries=calcMacdSeries(closes)
            val valid=macdSeries.mapNotNull{it.first}
            val maxAbs=max(valid.maxOfOrNull{kotlin.math.abs(it)} ?: 1.0,1e-9)
            val mid=rsiTop+27f
            drawLine(MUTED.copy(alpha=.35f),Offset(left,mid),Offset(right,mid),.7f)
            macdSeries.forEachIndexed{i,v-> val hist=(v.first ?: 0.0)-(v.second ?: 0.0); val x=left+step*i+step/2; val h=(hist/maxAbs).toFloat()*12f; drawRect(if(hist>=0)GREEN else RED,Offset(x- max(1f,step*.25f),mid-h),androidx.compose.ui.geometry.Size(max(2f,step*.5f),kotlin.math.abs(h).coerceAtLeast(.7f))) }
            listOf(0,1).forEach{seriesIndex-> val path=Path();var begun=false;macdSeries.forEachIndexed{i,v-> val value=if(seriesIndex==0)v.first else v.second; if(value!=null){val pt=Offset(left+step*i+step/2,mid-(value/maxAbs).toFloat()*12f);if(!begun){path.moveTo(pt.x,pt.y);begun=true}else path.lineTo(pt.x,pt.y)}};if(begun)drawPath(path,if(seriesIndex==0)Color(0xFF4DA3FF) else Color(0xFFFFC857),style=Stroke(1.3f)) }
        } else {
            val rsi=calcRsi(closes,14)
            drawLine(MUTED.copy(alpha=.5f),Offset(left,rsiTop-4),Offset(right,rsiTop-4),1f)
            drawContext.canvas.nativeCanvas.drawText("RSI 14",left+3,rsiTop+10,axisPaint)
            fun rsiY(v:Double)=rsiTop+22f-(v.toFloat()/100f)*17f
            drawLine(MUTED.copy(alpha=.35f),Offset(left,rsiY(70.0)),Offset(right,rsiY(70.0)),.8f,pathEffect=androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4f,4f)))
            drawLine(MUTED.copy(alpha=.35f),Offset(left,rsiY(30.0)),Offset(right,rsiY(30.0)),.8f,pathEffect=androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4f,4f)))
            val rsiValues=calcRsiSeries(closes,14);val rsiPath=Path();var rsiStarted=false
            rsiValues.forEachIndexed{i,v->if(v!=null){val p=Offset(left+step*i+step/2,rsiY(v));if(!rsiStarted){rsiPath.moveTo(p.x,p.y);rsiStarted=true}else rsiPath.lineTo(p.x,p.y)}}
            if(rsiStarted)drawPath(rsiPath,Color(0xFFB78CFF),style=Stroke(1.6f,cap=StrokeCap.Round))
            if(rsi!=null)drawContext.canvas.nativeCanvas.drawText(String.format(Locale.US,"%.1f",rsi),right+5,rsiY(rsi)+4,axisPaint)
        }
        horizontalLevels.forEach{mark-> val yy = mark * size.height; drawLine(Color(0xFFFFC857),Offset(left,yy),Offset(right,yy),1.4f,pathEffect=androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f,5f))) }
        verticalLevels.forEach{mark-> val xx = left + mark * chartW; drawLine(Color(0xFFFFC857),Offset(xx,top),Offset(xx,volumeBottom),1.4f,pathEffect=androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f,5f))) }
        drawings.forEach{(a,b)->drawLine(Color(0xFFFFC857),Offset(a.x*size.width,a.y*size.height),Offset(b.x*size.width,b.y*size.height),2f)}
        pendingAnchor?.let{drawCircle(Color(0xFFFFC857),5f,Offset(it.x*size.width,it.y*size.height))}
        val py=y(data.last().close);if(py in top..mainBottom){drawLine(GREEN,Offset(left,py),Offset(right,py),1.2f,pathEffect=androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5f,4f)));drawRect(GREEN,Offset(right+1,py-9),androidx.compose.ui.geometry.Size(rightAxis-2,18f));drawContext.canvas.nativeCanvas.drawText(formatPrice(data.last().close),right+5,py+3,android.graphics.Paint().apply{color=android.graphics.Color.BLACK;textSize=10f;typeface=android.graphics.Typeface.DEFAULT_BOLD})}
        crosshair?.let{p->if(p.x in left..right&&p.y in top..mainBottom){drawLine(MUTED.copy(alpha=.8f),Offset(p.x,top),Offset(p.x,volumeBottom),1f,pathEffect=androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4f,4f)));drawLine(MUTED.copy(alpha=.8f),Offset(left,p.y),Offset(right,p.y),1f,pathEffect=androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4f,4f)));val idx=((p.x-left)/step).toInt().coerceIn(0,slice.lastIndex);val c=slice[idx];drawContext.canvas.nativeCanvas.drawText("O ${formatPrice(c.open)} H ${formatPrice(c.high)} L ${formatPrice(c.low)} C ${formatPrice(c.close)}",left+4,top-7,axisPaint)}}
    }
}

private fun ema(values: List<Double>, period: Int): List<Double?> {
    if (values.isEmpty()) return emptyList()
    val k = 2.0 / (period + 1)
    var prev = values.first()
    return values.map { v -> prev = v * k + prev * (1-k); prev }
}
private fun sma(values: List<Double>, period: Int): List<Double?> = values.indices.map { i -> if (i+1 < period) null else values.subList(i+1-period, i+1).average() }

@Composable
fun IndicatorScreen(data: List<Candle>, fg: Color, panel: Color) {
    val closes = data.map { it.close }
    val rsi = calcRsi(closes, 14)
    val macd = calcMacd(closes)
    val stochastic = calcStochastic(data, 14)
    val atr = calcAtr(data, 14)
    val bands = calcBollinger(closes, 20)
    Column(Modifier.fillMaxSize().background(panel, RoundedCornerShape(12.dp)).padding(14.dp)) {
        Text("اندیکاتورهای محاسبه‌شده", color = fg, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        MetricRow("RSI (14)", rsi?.let { String.format(Locale.US, "%.2f", it) } ?: "داده ناکافی", fg)
        MetricRow("MACD (12,26)", macd?.let { String.format(Locale.US, "%.5f", it) } ?: "داده ناکافی", fg)
        MetricRow("EMA 20", ema(closes,20).lastOrNull()?.let { it?.let(::formatPrice) ?: "—" } ?: "—", fg)
        MetricRow("EMA 50", ema(closes,50).lastOrNull()?.let { it?.let(::formatPrice) ?: "—" } ?: "—", fg)
        MetricRow("SMA 20", sma(closes,20).lastOrNull()?.let { it?.let(::formatPrice) ?: "—" } ?: "—", fg)
        MetricRow("Stochastic %K (14)", stochastic?.let { String.format(Locale.US, "%.2f", it) } ?: "—", fg)
        MetricRow("ATR (14)", atr?.let(::formatPrice) ?: "—", fg)
        MetricRow("Bollinger Upper", bands?.first?.let(::formatPrice) ?: "—", fg)
        MetricRow("Bollinger Lower", bands?.second?.let(::formatPrice) ?: "—", fg)
        Text("محاسبات روی کندل‌های دریافت‌شده انجام می‌شود.", color = MUTED, fontSize = 10.sp, modifier = Modifier.padding(top = 12.dp))
    }
}
@Composable
fun AnalysisScreen(data: List<Candle>, fg: Color, panel: Color) {
    val closes = data.map { it.close }
    val last = closes.lastOrNull()
    val e20 = ema(closes,20).lastOrNull()
    val e50 = ema(closes,50).lastOrNull()
    val rsi = calcRsi(closes,14)
    val bias = if (last != null && e20 != null && e50 != null) when {
        last > e20 && e20 > e50 -> "تمایل صعودی"
        last < e20 && e20 < e50 -> "تمایل نزولی"
        else -> "خنثی / ترکیبی"
    } else "داده ناکافی"
    Column(Modifier.fillMaxSize().background(panel, RoundedCornerShape(12.dp)).padding(14.dp)) {
        Text("خلاصه تحلیل تکنیکال", color = fg, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        MetricRow("جهت روند بر اساس EMA", bias, fg)
        MetricRow("RSI 14", rsi?.let { String.format(Locale.US, "%.1f",it) } ?: "—", fg)
        MetricRow("آخرین کندل", data.lastOrNull()?.let { if(it.close >= it.open) "صعودی" else "نزولی" } ?: "—", fg)
        Text("این بخش صرفاً محاسبه اندیکاتورهاست و سیگنال قطعی خرید/فروش نیست.", color = MUTED, fontSize = 10.sp, modifier = Modifier.padding(top = 14.dp))
    }
}
@Composable
fun MetricRow(label: String, value: String, fg: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = MUTED, modifier = Modifier.weight(1f), fontSize = 13.sp)
        Text(value, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
    Divider(color = MUTED.copy(alpha = .15f))
}
private fun calcRsiSeries(values: List<Double>, period: Int): List<Double?> {
    return values.indices.map { i ->
        if (i < period) null else {
            var gain=0.0; var loss=0.0
            for (j in i-period+1..i) { val d=values[j]-values[j-1]; if(d>=0) gain+=d else loss-=d }
            val avgGain=gain/period; val avgLoss=loss/period
            if(avgLoss==0.0) 100.0 else 100.0-100.0/(1.0+avgGain/avgLoss)
        }
    }
}
private fun calcRsi(values: List<Double>, period: Int): Double? {
    if (values.size <= period) return null
    var gain = 0.0; var loss = 0.0
    for (i in values.size-period until values.size) {
        val d = values[i] - values[i-1]
        if (d >= 0) gain += d else loss -= d
    }
    val ag = gain / period; val al = loss / period
    return if (al == 0.0) 100.0 else 100.0 - 100.0 / (1.0 + ag/al)
}
private fun calcStochastic(data: List<Candle>, period: Int): Double? {
    if (data.size < period) return null
    val w = data.takeLast(period); val lo = w.minOf { it.low }; val hi = w.maxOf { it.high }
    return if (hi <= lo) 50.0 else (w.last().close - lo) / (hi - lo) * 100.0
}
private fun calcAtr(data: List<Candle>, period: Int): Double? {
    if (data.size <= period) return null
    val trs = data.zipWithNext { a, b -> max(b.high-b.low, max(kotlin.math.abs(b.high-a.close), kotlin.math.abs(b.low-a.close))) }
    return trs.takeLast(period).average()
}
private fun calcBollinger(values: List<Double>, period: Int): Pair<Double,Double>? {
    if (values.size < period) return null
    val w = values.takeLast(period); val avg = w.average(); val sd = kotlin.math.sqrt(w.map { (it-avg)*(it-avg) }.average())
    return (avg+2*sd) to (avg-2*sd)
}
private fun calcMacdSeries(values: List<Double>): List<Pair<Double?, Double?>> {
    if (values.isEmpty()) return emptyList()
    val fast=ema(values,12); val slow=ema(values,26)
    val line=values.indices.map { i -> if(i<25) null else (fast[i]!!-slow[i]!!) }
    val compact=line.map { it ?: 0.0 }
    val signal=ema(compact,9)
    return line.indices.map { i -> line[i] to if(line[i]==null) null else signal[i] }
}

private fun calcMacd(values: List<Double>): Double? {
    if (values.size < 26) return null
    val a = ema(values,12).lastOrNull() ?: return null
    val b = ema(values,26).lastOrNull() ?: return null
    return a-b
}
