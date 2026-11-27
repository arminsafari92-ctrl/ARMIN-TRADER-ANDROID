package com.armintrader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import kotlin.math.*

private val Bg = Color(0xFF080B10)
private val Panel = Color(0xFF121821)
private val Green = Color(0xFF00D68F)
private val Red = Color(0xFFFF4757)
private val White = Color(0xFFE8EDF5)
private val Muted = Color(0xFF8995A5)

data class Candle(
    val time: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ArminTrader() }
    }
}

@Composable
fun ArminTrader() {
    var symbol by remember { mutableStateOf("BTCUSDT") }
    var interval by remember { mutableStateOf("1h") }
    var candles by remember { mutableStateOf<List<Candle>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(symbol, interval) {
        loading = true
        error = ""
        try {
            candles = withContext(Dispatchers.IO) {
                val url = URL(
                    "https://api.binance.com/api/v3/klines?symbol=$symbol&interval=$interval&limit=200"
                )
                val json = org.json.JSONArray(url.readText())
                (0 until json.length()).map { i ->
                    val row = json.getJSONArray(i)
                    Candle(
                        row.getLong(0),
                        row.getString(1).toDouble(),
                        row.getString(2).toDouble(),
                        row.getString(3).toDouble(),
                        row.getString(4).toDouble(),
                        row.getString(5).toDouble()
                    )
                }
            }
        } catch (e: Exception) {
            error = "دریافت اطلاعات ناموفق بود: ${e.message ?: "خطای شبکه"}"
        }
        loading = false
    }

    val last = candles.lastOrNull()
    val previous = candles.getOrNull(candles.lastIndex - 1)
    val change = if (last != null && previous != null && previous.close != 0.0)
        (last.close - previous.close) / previous.close * 100 else 0.0

    Column(
        Modifier.fillMaxSize().background(Bg).verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("ARMIN TRADER", color = Green, fontSize = 23.sp, fontWeight = FontWeight.Black)
                Text("PROFESSIONAL MARKET ANALYSIS", color = Muted, fontSize = 9.sp)
            }
            Text("● LIVE DATA", color = Green, fontSize = 11.sp)
        }

        Spacer(Modifier.height(20.dp))

        Text("MARKET", color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("BTCUSDT", "ETHUSDT", "BNBUSDT", "SOLUSDT").forEach {
                MarketButton(it, symbol == it) { symbol = it }
            }
        }

        Spacer(Modifier.height(18.dp))

        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.padding(16.dp)) {
                Text(symbol, color = White, fontSize = 14.sp)
                Spacer(Modifier.height(5.dp))
                Text(
                    last?.close?.let { "%.2f".format(it) } ?: "----",
                    color = White, fontSize = 30.sp, fontWeight = FontWeight.Bold
                )
                Text(
                    "${if (change >= 0) "+" else ""}${"%.2f".format(change)}%",
                    color = if (change >= 0) Green else Red
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        Text("TIMEFRAME", color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("1m", "5m", "15m", "1h", "4h", "1d", "1w").forEach {
                MarketButton(it, interval == it) { interval = it }
            }
        }

        Spacer(Modifier.height(16.dp))

        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("CANDLESTICK CHART", color = White, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text(if (loading) "Loading..." else "BINANCE", color = Green, fontSize = 10.sp)
                }
                Spacer(Modifier.height(12.dp))

                if (candles.isNotEmpty()) {
                    CandleChart(
                        candles = candles,
                        scale = scale,
                        offset = offset,
                        onTransform = { zoom, drag ->
                            scale = (scale * zoom).coerceIn(0.6f, 4f)
                            offset += drag
                        }
                    )
                } else {
                    Box(Modifier.fillMaxWidth().height(280.dp), contentAlignment = Alignment.Center) {
                        Text(if (loading) "در حال دریافت کندل‌ها..." else error.ifEmpty { "نموداری موجود نیست" }, color = Muted)
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        Text("TECHNICAL INDICATORS", color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(8.dp))

        val closes = candles.map { it.close }
        val rsi = calculateRsi(closes)
        val ema20 = calculateEma(closes, 20)
        val ema50 = calculateEma(closes, 50)
        val macd = calculateEma(closes, 12).lastOrNull()?.minus(
            calculateEma(closes, 26).lastOrNull() ?: 0.0
        ) ?: 0.0

        IndicatorCard("RSI (14)", rsi?.let { "%.2f".format(it) } ?: "--",
            if (rsi == null) Muted else if (rsi > 70) Red else if (rsi < 30) Green else White)
        IndicatorCard("EMA 20", ema20.lastOrNull()?.let { "%.2f".format(it) } ?: "--", Green)
        IndicatorCard("EMA 50", ema50.lastOrNull()?.let { "%.2f".format(it) } ?: "--", Red)
        IndicatorCard("MACD (12,26)", "%.4f".format(macd), White)

        Spacer(Modifier.height(20.dp))
        Text("ARMIN TRADER • ANALYSIS ONLY", color = Muted, fontSize = 10.sp)
        Text("بدون اتصال بروکر و بدون معامله واقعی", color = Muted, fontSize = 10.sp)
    }
}

@Composable
fun MarketButton(text: String, selected: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) Green.copy(alpha = 0.18f) else Panel,
            contentColor = if (selected) Green else White
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
        shape = RoundedCornerShape(10.dp)
    ) {
        Text(text, fontSize = 11.sp)
    }
}

@Composable
fun IndicatorCard(name: String, value: String, color: Color) {
    Card(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name, color = Muted, modifier = Modifier.weight(1f))
            Text(value, color = color, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun CandleChart(
    candles: List<Candle>,
    scale: Float,
    offset: Float,
    onTransform: (Float, Float) -> Unit
) {
    Canvas(
        Modifier.fillMaxWidth().height(280.dp)
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    onTransform(zoom, pan.x)
                }
            }
    ) {
        val visibleCount = (candles.size / scale).toInt().coerceIn(10, candles.size)
        val start = (candles.size - visibleCount + (offset / 8).toInt())
            .coerceIn(0, candles.size - visibleCount)
        val data = candles.subList(start, start + visibleCount)

        val minPrice = data.minOf { it.low }
        val maxPrice = data.maxOf { it.high }
        val range = (maxPrice - minPrice).coerceAtLeast(0.000001)
        val step = size.width / visibleCount
        val bodyWidth = (step * 0.65f).coerceAtLeast(2f)

        for (i in 0..4) {
            val y = size.height * i / 4f
            drawLine(Color(0xFF27313D), Offset(0f, y), Offset(size.width, y), 1f)
        }

        data.forEachIndexed { i, candle ->
            val x = i * step + step / 2
            fun y(price: Double) =
                size.height - ((price - minPrice) / range * size.height).toFloat()

            val color = if (candle.close >= candle.open) Green else Red

            drawLine(
                color, Offset(x, y(candle.high)),
                Offset(x, y(candle.low)), 1.5f
            )

            val top = min(y(candle.open), y(candle.close))
            val bottom = max(y(candle.open), y(candle.close))
            drawRect(
                color,
                Offset(x - bodyWidth / 2, top),
                androidx.compose.ui.geometry.Size(
                    bodyWidth, (bottom - top).coerceAtLeast(2f)
                )
            )
        }
    }
}

fun calculateEma(values: List<Double>, period: Int): List<Double> {
    if (values.isEmpty()) return emptyList()
    val alpha = 2.0 / (period + 1)
    val result = mutableListOf<Double>()
    var ema = values.first()
    values.forEach {
        ema = it * alpha + ema * (1 - alpha)
        result.add(ema)
    }
    return result
}

fun calculateRsi(values: List<Double>): Double? {
    if (values.size <= 14) return null
    val changes = values.zipWithNext { a, b -> b - a }
    val gains = changes.takeLast(14).filter { it > 0 }.sum() / 14
    val losses = -changes.takeLast(14).filter { it < 0 }.sum() / 14
    if (losses == 0.0) return 100.0
    val rs = gains / losses
    return 100 - (100 / (1 + rs))
}
