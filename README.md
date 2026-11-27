# ARMIN TRADER Android

Independent Android market-charting app built with Kotlin, Jetpack Compose and Canvas. It is not TradingView and does not contain TradingView proprietary source code.

## Implemented
- Dark default palette (black / green / red) and light/dark toggle.
- Market selector and searchable built-in symbols: BTCUSDT, ETHUSDT, SOLUSDT, BNBUSDT, XAUUSD and XAGUSD.
- Timeframes: 1m, 5m, 15m, 30m, 1h, 4h, 1d, 1w and 1M.
- OHLC candlesticks, price scale, time labels, volume histogram, crosshair and selected-candle OHLC readout.
- Pinch zoom, horizontal pan and older-candle paging for Binance crypto markets.
- Overlays: EMA 20, EMA 50, SMA 20 and Bollinger Bands.
- Lower indicator panel: RSI 14 or MACD (12,26,9) histogram / signal line.
- Indicator calculations: RSI, MACD, EMA, SMA, Stochastic %K, ATR and Bollinger Bands.
- Drawing tools: horizontal level, vertical marker, trend line, rectangle, parallel channel and Fibonacci retracement. Drawings are stored locally per symbol and timeframe.
- Watchlist add/remove, manual refresh and automatic refresh every 30 seconds while the app is open.
- Twelve Data API-key setting for historical XAU/USD and XAG/USD candles.

## Data sources and limitations
- Crypto OHLC: Binance public market-data endpoint. Older candles can be requested in pages while the chart is open.
- Metals: Twelve Data time-series endpoint when an API key is configured. The key is stored in local app preferences. Without it, Gold API supplies a spot quote only; a single quote is not a historical candle series and is not fabricated into chart history.
- The app does not place trades, connect to a broker, or guarantee trading signals. Analysis values are technical calculations, not financial advice.
- Data availability, rate limits and supported intervals depend on the provider and account tier.
- Drawing objects are locally persisted, but are not yet editable, draggable, individually deletable, or cloud-synced.
- Price alerts/background notifications, MACD as a separately resizable pane, full symbol catalogue, and deep historical paging for metals are not implemented yet.
- This is an independent chart, not a complete TradingView clone. Advanced order-flow, replay, synchronized multi-chart layouts and TradingView's full drawing/indicator catalogue are outside this build.

## Build APK
Open the repository in GitHub and run **Actions → Build ARMIN TRADER APK → Run workflow** (or push to `main`). The workflow uses JDK 17 and Gradle 8.13 and uploads `ARMIN-TRADER-debug` as a workflow artifact. Download `app-debug.apk` from the successful run's Artifacts section.

The source archive itself is not an APK. A successful GitHub Actions build is required before installing it on Android.
