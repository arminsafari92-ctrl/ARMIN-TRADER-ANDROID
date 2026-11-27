package com.armintrader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
    Market("سولانا", "SOLUSDT", "CRYPTO"), Market("طلا (XAU/USD)", "XAU", "GOLD"),
    Market("نقره", "XAG", "GOLD"), Market("BNB", "BNBUSDT", "CRYPTO")
)
private val intervals = listOf("1m", "5m", "15m", "1h", "4h", "1d", "1w")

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
    var selected by remember { mutableStateOf(markets[0]) }
    var interval by remember { mutableStateOf("15m") }
    var candles by remember { mutableStateOf<List<Candle>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("چارت") }
    var indicator by remember { mutableStateOf("EMA 20") }
    var showMenu by remember { mutableStateOf(false) }
    var apiKey by remember { mutableStateOf(prefs.getString("gold_key", "") ?: "") }
    var keyDialog by remember { mutableStateOf(false) }
    var watch by remember { mutableStateOf(prefs.getString("watch", "BTCUSDT,ETHUSDT,XAU").orEmpty().split(",").filter { it.isNotBlank() }) }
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
    LaunchedEffect(selected, interval) { load() }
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
                        markets.forEach { m -> DropdownMenuItem(text = { Text("${m.label}  ·  ${m.symbol}") }, onClick = { selected = m; showMenu = false }) }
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
                            CandleChart(candles, indicator, Modifier.fillMaxWidth().weight(1f).background(panel, RoundedCornerShape(12.dp)).padding(8.dp))
                        } else {
                            Box(Modifier.fillMaxWidth().weight(1f).background(panel, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                                Text(if (loading) "در حال بارگذاری داده بازار…" else error.ifBlank { "برای نمایش نمودار، داده دریافت کنید" }, color = MUTED, textAlign = TextAlign.Center)
                            }
                        }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("EMA 20", "EMA 50", "SMA 20", "بدون اندیکاتور").forEach { x ->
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
                                    Text(m.label, color = fg, modifier = Modifier.weight(1f))
                                    Text(m.symbol, color = GREEN)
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
                Text("کلید Gold API (اختیاری) برای تاریخچه/کندل طلا", fontSize = 12.sp)
                OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("API Key") }, singleLine = true)
                Text("قیمت لحظه‌ای XAU بدون کلید از Gold-API دریافت می‌شود؛ تاریخچه ممکن است به کلید نیاز داشته باشد.", color = MUTED, fontSize = 10.sp)
            } },
            confirmButton = { TextButton(onClick = { prefs.edit().putString("gold_key", apiKey).apply(); keyDialog = false; load() }) { Text("ذخیره") } },
            dismissButton = { TextButton(onClick = { keyDialog = false }) { Text("بستن") } })
    }
}

private suspend fun fetchCandles(m: Market, tf: String, key: String): List<Candle> {
    if (m.type == "CRYPTO") {
        val url = "https://data-api.binance.vision/api/v3/klines?symbol=${m.symbol}&interval=$tf&limit=300"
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
    val req = Request.Builder().url("https://api.gold-api.com/price/${m.symbol}").build()
    client.newCall(req).execute().use { r ->
        if (!r.isSuccessful) error("خطای دریافت قیمت فلزات: ${r.code}")
        val obj = org.json.JSONObject(r.body?.string() ?: "{}")
        val price = obj.optDouble("price", Double.NaN)
        if (!price.isFinite()) error("قیمت طلا در پاسخ API پیدا نشد")
        val now = System.currentTimeMillis()
        // Gold API free live-price endpoint returns a quote, not OHLC history.
        // Build a single quote candle only; never fabricate a historical chart.
        return listOf(Candle(now, price, price, price, price, 0.0))
    }
}

private fun formatPrice(v: Double): String = if (v >= 1000) String.format(Locale.US, "%,.2f", v) else String.format(Locale.US, "%.5f", v)

@Composable
fun CandleChart(data: List<Candle>, indicator: String, modifier: Modifier = Modifier) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var shift by remember { mutableFloatStateOf(0f) }
    Canvas(modifier.pointerInput(data.size) {
        detectTransformGestures { _, pan, scale, _ ->
            zoom = (zoom * scale).coerceIn(0.7f, 5f)
            shift = (shift + pan.x).coerceIn(-size.width * 0.7f, size.width * 0.7f)
        }
    }) {
        val visible = min(data.size, max(12, (data.size / zoom).toInt()))
        val start = (data.size - visible - (shift / (size.width / visible)).toInt()).coerceIn(0, max(0, data.size - visible))
        val slice = data.subList(start, start + visible)
        val lo = slice.minOf { it.low }; val hi = slice.maxOf { it.high }
        val range = max(hi - lo, 0.000001)
        val top = 18f; val bottom = size.height - 22f
        fun y(v: Double) = bottom - ((v - lo) / range).toFloat() * (bottom - top)
        for (i in 0..4) {
            val gy = top + (bottom - top) * i / 4
            drawLine(MUTED.copy(alpha = .18f), Offset(0f, gy), Offset(size.width, gy), 1f)
        }
        val step = size.width / visible
        val bodyW = max(2f, step * .58f)
        slice.forEachIndexed { i, c ->
            val x = step * i + step / 2
            val col = if (c.close >= c.open) GREEN else RED
            drawLine(col, Offset(x, y(c.high)), Offset(x, y(c.low)), 1.4f)
            val y1 = y(max(c.open, c.close)); val y2 = y(min(c.open, c.close))
            drawRect(col, Offset(x - bodyW / 2, y1), androidx.compose.ui.geometry.Size(bodyW, max(2f, y2-y1)))
        }
        val values = when (indicator) {
            "EMA 20" -> ema(slice.map { it.close }, 20)
            "EMA 50" -> ema(slice.map { it.close }, 50)
            "SMA 20" -> sma(slice.map { it.close }, 20)
            else -> emptyList()
        }
        if (values.isNotEmpty()) {
            val path = Path()
            values.forEachIndexed { i, v -> if (v != null) { val p = Offset(step * i + step / 2, y(v)); if (i == 0) path.moveTo(p.x,p.y) else path.lineTo(p.x,p.y) } }
            drawPath(path, Color(0xFFFFC857), style = Stroke(2f, cap = StrokeCap.Round))
        }
        drawContext.canvas.nativeCanvas.drawText(formatPrice(hi), 8f, 14f, android.graphics.Paint().apply { color = android.graphics.Color.LTGRAY; textSize = 10f })
        drawContext.canvas.nativeCanvas.drawText(formatPrice(lo), 8f, size.height - 4f, android.graphics.Paint().apply { color = android.graphics.Color.LTGRAY; textSize = 10f })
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
    Column(Modifier.fillMaxSize().background(panel, RoundedCornerShape(12.dp)).padding(14.dp)) {
        Text("اندیکاتورهای محاسبه‌شده", color = fg, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        MetricRow("RSI (14)", rsi?.let { String.format(Locale.US, "%.2f", it) } ?: "داده ناکافی", fg)
        MetricRow("MACD (12,26)", macd?.let { String.format(Locale.US, "%.5f", it) } ?: "داده ناکافی", fg)
        MetricRow("EMA 20", ema(closes,20).lastOrNull()?.let { it?.let(::formatPrice) ?: "—" } ?: "—", fg)
        MetricRow("EMA 50", ema(closes,50).lastOrNull()?.let { it?.let(::formatPrice) ?: "—" } ?: "—", fg)
        MetricRow("SMA 20", sma(closes,20).lastOrNull()?.let { it?.let(::formatPrice) ?: "—" } ?: "—", fg)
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
private fun calcMacd(values: List<Double>): Double? {
    if (values.size < 26) return null
    val a = ema(values,12).lastOrNull() ?: return null
    val b = ema(values,26).lastOrNull() ?: return null
    return a-b
}
