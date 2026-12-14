package com.noyume.systemmonitor.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import android.content.Context
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.view.KeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noyume.systemmonitor.R
import com.noyume.systemmonitor.AodActivity
import com.noyume.systemmonitor.data.Settings
import com.noyume.systemmonitor.data.SettingsStore
import com.noyume.systemmonitor.monitor.BatteryMonitor
import com.noyume.systemmonitor.monitor.BatteryStatus
import com.noyume.systemmonitor.monitor.Formats
import com.noyume.systemmonitor.monitor.MonitorSnapshot
import com.noyume.systemmonitor.monitor.MonitorState
import com.noyume.systemmonitor.monitor.NetworkType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private val Dim = Color(0xFF6E6E6E)

/**
 * Full-screen AOD content. This is a normal Activity screen, not an overlay,
 * so the close button and the system back gesture always work.
 *
 * Pages: clock with metrics, charging ring, network speed.
 */
@Composable
fun AodScreen(onClose: () -> Unit, onPip: () -> Unit) {
    val snapshot by MonitorState.snapshot.collectAsState()
    val settings by SettingsStore.settings.collectAsState()
    val pager = rememberPagerState(pageCount = { PAGE_COUNT })
    // The charger can open this screen without the service, so the battery is
    // read here too. Without it the cable went in and nothing on the screen
    // changed: no slide to the charging page, no motion in the art.
    val context = LocalContext.current
    val ownBattery by produceState<BatteryStatus?>(initialValue = null) {
        while (true) {
            value = if (MonitorState.snapshot.value.battery == null) {
                withContext(Dispatchers.IO) {
                    runCatching { BatteryMonitor.read(context) }.getOrNull()
                }
            } else {
                null
            }
            delay(2_000L)
        }
    }
    val battery = snapshot.battery ?: ownBattery
    val charging = battery?.isCharging == true
    var pageBeforeCharge by remember { mutableIntStateOf(0) }

    // The service reads this: the speed test runs only while the network
    // page is really on the screen. The page number also updates at once when
    // the user swipes, because the pager state itself is the snapshot.
    LaunchedEffect(pager) {
        AodActivity.currentPage = pager.currentPage
        var last = pager.currentPage
        while (true) {
            delay(200)
            val page = pager.currentPage
            if (page != last) {
                last = page
                AodActivity.currentPage = page
            }
        }
    }
    // Pixel shifting: the picture moves by a few pixels now and then, so the
    // bright elements do not leave a mark on an AMOLED panel. When the AOD
    // never closes, it burns the same pixels for hours, so the move is more
    // frequent and wider.
    val protect = settings.aodNeverClose
    val shift by produceState(initialValue = ShiftPositions.first()) {
        var step = 0
        while (true) {
            delay(if (protect) SHIFT_TIGHT_INTERVAL_MS else SHIFT_INTERVAL_MS)
            step = (step + 1) % ShiftPositions.size
            value = ShiftPositions[step]
        }
    }
    // A strong shift would crawl out of the frame, so the wide mode scales it.
    val shiftScale = if (protect) 2.5f else 1f

    // The cable goes in while the AOD is open: slide to the charging page.
    // When the cable goes out, slide back to the page the user was on.
    LaunchedEffect(charging) {
        if (!settings.aodChargeSlide) return@LaunchedEffect
        if (charging) {
            if (pager.currentPage != CHARGING_PAGE) {
                pageBeforeCharge = pager.currentPage
                pager.animateScrollToPage(CHARGING_PAGE)
            }
        } else if (pager.currentPage == CHARGING_PAGE) {
            pager.animateScrollToPage(pageBeforeCharge.coerceIn(0, PAGE_COUNT - 1))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            // Two quick taps close the screen, as the user set in "Оформление".
            .pointerInput(settings.aodDoubleTapClose) {
                if (settings.aodDoubleTapClose) {
                    detectTapGestures(onDoubleTap = { onClose() })
                }
            }
    ) {
        // A dark drawing instead of a photo: a photo at full brightness would
        // eat the battery and could leave a mark on the panel.
        AodBackdrop(kind = settings.aodBackdrop, photo = settings.aodPhoto)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset(x = (shift.xDp * shiftScale).dp, y = (shift.yDp * shiftScale).dp)
        ) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                when (page) {
                    0 -> ClockPage(snapshot, settings)
                    1 -> ChargingPage(battery, settings.chargingTheme)
                    else -> NetworkPage(snapshot)
                }
            }

            IconButton(
                onClick = onPip,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_pip),
                    contentDescription = stringResource(R.string.aod_pip),
                    tint = Dim,
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.aod_close),
                    tint = Dim,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    repeat(PAGE_COUNT) { index ->
                        Box(
                            modifier = Modifier
                                .size(if (index == pager.currentPage) 18.dp else 5.dp, 5.dp)
                                .background(
                                    if (index == pager.currentPage) AccentBattery
                                    else Color(0xFF2E2E2E),
                                    CircleShape
                                )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(
                        if (settings.aodDoubleTapClose) R.string.aod_hint else R.string.aod_hint_plain
                    ),
                    color = Color(0xFF3E3E3E),
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun ClockPage(snapshot: MonitorSnapshot, settings: Settings) {
    val time by produceState(initialValue = currentTime("HH:mm")) {
        while (true) {
            value = currentTime("HH:mm")
            delay(1_000L)
        }
    }
    val date by produceState(initialValue = currentDate()) {
        while (true) {
            value = currentDate()
            delay(60_000L)
        }
    }
    // The chart is built only while this page is open: no data, no cost.
    val loads by produceState(initialValue = emptyList<Float>()) {
        while (true) {
            val load = MonitorState.snapshot.value.cpu?.loadPercent?.toFloat() ?: 0f
            value = (value + load).takeLast(LOAD_POINTS)
            delay(1_000L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Each element of the clock page is a layer the user can hide.
        if (settings.aodShowClock) {
            if (settings.aodAnalogClock) {
                AnalogClock(time = time)
            } else {
                Text(
                    text = time,
                    color = Color.White,
                    fontSize = 92.sp,
                    fontWeight = FontWeight.Thin,
                    maxLines = 1
                )
            }
        }
        if (settings.aodShowDate) {
            Text(
                text = date,
                color = Dim,
                fontSize = 13.sp,
                letterSpacing = 1.5.sp
            )
        }

        Spacer(modifier = Modifier.height(36.dp))

        when (settings.aodBatteryMode) {
            1 -> BatteryRing(snapshot.battery)
            2 -> Unit
            else -> AodRow(
                iconRes = R.drawable.ic_battery,
                accent = AccentBattery,
                value = levelWord(
                    snapshot.battery?.levelFraction
                        ?: snapshot.battery?.levelPercent?.toDouble()
                ),
                details = batteryDetails(snapshot.battery)
            )
        }

        Spacer(modifier = Modifier.height(18.dp))
        AodRow(
            iconRes = R.drawable.ic_cpu,
            accent = AccentCpu,
            value = snapshot.cpu?.temperatureCelsius
                ?.let { stringResource(R.string.cpu_temperature, Formats.decimal(it.toDouble(), 1)) }
                ?: stringResource(R.string.value_unknown),
            details = cpuDetails(snapshot)
        )
        Spacer(modifier = Modifier.height(18.dp))
        AodRow(
            iconRes = R.drawable.ic_network,
            accent = AccentNetwork,
            value = speedText(snapshot),
            details = networkDetails(snapshot)
        )

        // The player buttons the user chose to keep on the AOD.
        if (settings.aodShowMusic) {
            Spacer(modifier = Modifier.height(16.dp))
            MusicControls()
        }

        if (settings.aodShowCpuChart) {
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.aod_cpu_load),
                color = Dim,
                fontSize = 10.sp,
                letterSpacing = 1.5.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            LineChart(
                values = loads,
                color = AccentCpu,
                fixedMax = 100f,
                fixedMin = 0f,
                modifier = Modifier.width(220.dp)
            )
        }
    }
}

/**
 * Player buttons right on the AOD: previous, play or pause, next.
 * They send the same key events a headset button sends, so every player
 * that owns the media session reacts, no extra permission needed.
 */
@Composable
private fun MusicControls() {
    val context = LocalContext.current
    val playing by produceState(initialValue = false) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        while (true) {
            value = runCatching { audio?.isMusicActive == true }.getOrDefault(false)
            delay(1_000L)
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center
    ) {
        MediaButton(R.drawable.ic_media_prev, R.string.aod_media_prev) {
            sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        }
        Spacer(modifier = Modifier.width(26.dp))
        MediaButton(
            if (playing) R.drawable.ic_media_pause else R.drawable.ic_media_play_pause,
            if (playing) R.string.aod_media_pause else R.string.aod_media_play
        ) {
            sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        }
        Spacer(modifier = Modifier.width(26.dp))
        MediaButton(R.drawable.ic_media_next, R.string.aod_media_next) {
            sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
        }
    }
}

@Composable
private fun MediaButton(iconRes: Int, labelRes: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(46.dp)) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = stringResource(labelRes),
            tint = Color(0xFF9A9A9A),
            modifier = Modifier.size(24.dp)
        )
    }
}

/** Sends one media key to the player that owns the media session now. */
private fun sendMediaKey(context: Context, code: Int) {
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
    runCatching {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }
}

/** Clock with hands. The hands come from the same time string as the digits. */
@Composable
private fun AnalogClock(time: String) {
    val parts = time.split(":")
    val hour = parts.getOrNull(0)?.toIntOrNull() ?: 0
    val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
    val hourAngle = (hour % 12) * 30f + minute * 0.5f
    val minuteAngle = minute * 6f

    Canvas(modifier = Modifier.size(150.dp)) {
        val radius = size.minDimension / 2f
        val stroke = 1.dp.toPx()

        drawCircle(
            color = Color(0xFF2A2A2A),
            radius = radius - stroke,
            style = Stroke(width = stroke)
        )
        repeat(12) { index ->
            val angle = Math.toRadians((index * 30f - 90f).toDouble())
            val outer = radius - 6.dp.toPx()
            val inner = outer - 5.dp.toPx()
            drawLine(
                color = Dim,
                start = Offset(
                    x = center.x + (inner * cos(angle)).toFloat(),
                    y = center.y + (inner * sin(angle)).toFloat()
                ),
                end = Offset(
                    x = center.x + (outer * cos(angle)).toFloat(),
                    y = center.y + (outer * sin(angle)).toFloat()
                ),
                strokeWidth = stroke
            )
        }

        drawHand(angleDegrees = hourAngle, length = radius * 0.5f, width = 4.dp.toPx())
        drawHand(angleDegrees = minuteAngle, length = radius * 0.78f, width = 2.dp.toPx())
        drawCircle(color = AccentBattery.copy(alpha = 0.9f), radius = 3.dp.toPx())
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHand(
    angleDegrees: Float,
    length: Float,
    width: Float
) {
    val angle = Math.toRadians((angleDegrees - 90f).toDouble())
    drawLine(
        color = Color.White.copy(alpha = 0.85f),
        start = center,
        end = Offset(
            x = center.x + (length * cos(angle)).toFloat(),
            y = center.y + (length * sin(angle)).toFloat()
        ),
        strokeWidth = width,
        cap = StrokeCap.Round
    )
}

/** Charge as a thin ring, for users who do not want a big row. */
@Composable
private fun BatteryRing(battery: BatteryStatus?) {
    val percent = battery?.levelPercent ?: 0
    val animated by animateFloatAsState(
        targetValue = (percent / 100f).coerceIn(0f, 1f),
        animationSpec = tween(900),
        label = "aod-ring"
    )

    Box(contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(96.dp)) {
            val stroke = 5.dp.toPx()
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(stroke / 2f, stroke / 2f)
            drawArc(
                color = Color(0xFF1C1C1C),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = AccentBattery,
                startAngle = -90f,
                sweepAngle = 360f * animated,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Text(
            text = levelWord(
                battery?.levelFraction ?: battery?.levelPercent?.toDouble()
            ),
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Light
        )
    }
}

/**
 * Dark line art behind the AOD content. It is drawn, not loaded, so the app
 * carries no photos and the picture stays at a few percent of brightness.
 */
@Composable
private fun AodBackdrop(kind: Int, photo: String) {
    // The user's own picture wins over the drawings. It comes out as a dark
    // silhouette: a bright photo would eat the battery and could mark the panel.
    if (photo.isNotEmpty()) {
        val picture by produceState<ImageBitmap?>(initialValue = null, photo) {
            value = withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeFile(photo)?.asImageBitmap() }.getOrNull()
            }
        }
        picture?.let { bitmap ->
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alpha = 0.14f,
                colorFilter = ColorFilter.colorMatrix(
                    ColorMatrix().apply { setToSaturation(0f) }
                )
            )
        }
        return
    }

    if (kind == 0) return

    Canvas(modifier = Modifier.fillMaxSize()) { drawBackdrop(kind) }
}

/** Small still picture of one backdrop, for the previews in "Оформление". */
@Composable
fun AodBackdropPreview(kind: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (kind != 0) {
            Canvas(modifier = Modifier.fillMaxSize()) { drawBackdrop(kind) }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBackdrop(kind: Int) {
    when (kind) {
        1 -> {
            // Moon: a pale disc with a dark disc over it, so only a crescent stays.
            val radius = size.minDimension * 0.3f
            val spot = Offset(size.width * 0.5f, size.height * 0.38f)
            drawCircle(color = Color(0xFF9A9A9A).copy(alpha = 0.10f), radius = radius, center = spot)
            drawCircle(
                color = Color(0xFF9A9A9A).copy(alpha = 0.35f),
                radius = radius,
                center = spot,
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = Color.Black,
                radius = radius * 0.92f,
                center = Offset(spot.x + radius * 0.35f, spot.y - radius * 0.18f)
            )
        }

        2 -> {
            // Constellation: fixed points joined by thin lines.
            val points = listOf(
                Offset(size.width * 0.18f, size.height * 0.22f),
                Offset(size.width * 0.42f, size.height * 0.15f),
                Offset(size.width * 0.58f, size.height * 0.28f),
                Offset(size.width * 0.40f, size.height * 0.38f),
                Offset(size.width * 0.72f, size.height * 0.20f),
                Offset(size.width * 0.80f, size.height * 0.36f)
            )
            val lines = listOf(0 to 1, 1 to 2, 2 to 3, 3 to 0, 1 to 4, 4 to 5)
            lines.forEach { (from, to) ->
                drawLine(
                    color = Color(0xFF9A9A9A).copy(alpha = 0.18f),
                    start = points[from],
                    end = points[to],
                    strokeWidth = 1.dp.toPx()
                )
            }
            points.forEach { point ->
                drawCircle(color = Color.White.copy(alpha = 0.5f), radius = 1.6.dp.toPx(), center = point)
            }
        }

        else -> {
            // Waves: slow neon lines near the bottom edge.
            val amplitude = size.height * 0.02f
            val base = size.height * 0.78f
            repeat(3) { index ->
                val path = Path()
                val shift = index * size.height * 0.05f
                var x = 0f
                while (x <= size.width) {
                    val y = base + shift + sin(x / size.width * 4f * Math.PI).toFloat() * amplitude
                    if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                    x += size.width / 64f
                }
                drawPath(
                    path = path,
                    color = AccentNetwork.copy(alpha = 0.18f - index * 0.04f),
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun ChargingPage(battery: BatteryStatus?, theme: Int) {
    val charging = battery?.isCharging == true
    val currentMa = battery?.currentAmperes?.let { (it * 1000f).toInt() }
    val fraction = ((battery?.levelPercent ?: 0) / 100f).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(R.string.aod_charging),
            color = Dim,
            fontSize = 12.sp,
            letterSpacing = 3.sp
        )

        Spacer(modifier = Modifier.height(20.dp))

        // The same animated theme as the charging screen, with the live gauge
        // inside it. The art moves only while the power really flows. The AOD
        // sits at 1% brightness by default, so the faint layers are drawn
        // several times: one pass looked like an empty black screen.
        Box(
            modifier = Modifier.size(230.dp),
            contentAlignment = Alignment.Center
        ) {
            ChargingArt(
                theme = theme,
                fraction = fraction,
                charging = charging,
                modifier = Modifier.fillMaxSize(),
                passes = 5
            )
            BatteryGauge(
                currentMilliAmps = currentMa?.let { if (charging) it else -it },
                charging = charging,
                modifier = Modifier
                    .offset(y = (-12).dp)
                    .fillMaxSize(0.72f),
                showScale = false,
                dim = true
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = levelWord(
                battery?.levelFraction ?: battery?.levelPercent?.toDouble()
            ),
            color = Color.White,
            fontSize = 42.sp,
            fontWeight = FontWeight.Light
        )
        Text(
            text = when {
                battery == null -> stringResource(R.string.value_unknown)
                charging -> stringResource(R.string.battery_charging)
                else -> stringResource(R.string.battery_discharging)
            },
            color = Dim,
            fontSize = 12.sp
        )

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AodChip(
                label = stringResource(R.string.label_current),
                value = battery?.currentAmperes
                    ?.let { stringResource(R.string.battery_current, (it * 1000f).toInt()) }
                    ?: stringResource(R.string.value_unknown),
                modifier = Modifier.weight(1f)
            )
            AodChip(
                label = stringResource(R.string.label_power),
                value = battery?.powerWatts
                    ?.let { stringResource(R.string.battery_power, Formats.decimal(it.toDouble(), 2)) }
                    ?: stringResource(R.string.value_unknown),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun NetworkPage(snapshot: MonitorSnapshot) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(R.string.aod_network),
            color = Dim,
            fontSize = 12.sp,
            letterSpacing = 3.sp
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = stringResource(R.string.speed_units),
            color = Dim,
            fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = speedText(snapshot),
            color = AccentNetwork,
            fontSize = 44.sp,
            fontWeight = FontWeight.Light,
            maxLines = 1
        )

        Spacer(modifier = Modifier.height(28.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AodChip(
                label = stringResource(R.string.label_upload),
                value = snapshot.speed?.uploadMbps
                    ?.let { Formats.mbps(it) }
                    ?: stringResource(R.string.value_unknown),
                modifier = Modifier.weight(1f)
            )
            AodChip(
                label = stringResource(R.string.label_ping),
                value = snapshot.speed?.pingMs
                    ?.let { stringResource(R.string.ping_value, it) }
                    ?: stringResource(R.string.value_unknown),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = networkDetails(snapshot),
            color = Dim,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun AodRow(iconRes: Int, accent: Color, value: String, details: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp)
        )
        Column {
            Text(
                text = value,
                color = accent,
                fontSize = 26.sp,
                fontWeight = FontWeight.Light,
                maxLines = 1
            )
            Text(
                text = details,
                color = Dim,
                fontSize = 12.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AodChip(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = label, color = Dim, fontSize = 10.sp, letterSpacing = 1.sp)
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = value, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Light)
    }
}

@Composable
private fun batteryDetails(battery: BatteryStatus?): String {
    val unknown = stringResource(R.string.value_unknown)
    return listOfNotNull(
        battery?.currentAmperes?.let {
            stringResource(R.string.battery_current, (it * 1000f).toInt())
        },
        battery?.temperatureCelsius?.let {
            stringResource(R.string.battery_temperature, Formats.decimal(it.toDouble(), 1))
        }
    ).joinToString(" · ").ifEmpty { unknown }
}

@Composable
private fun cpuDetails(snapshot: MonitorSnapshot): String {
    val unknown = stringResource(R.string.value_unknown)
    val cpu = snapshot.cpu
    return listOfNotNull(
        cpu?.loadPercent?.let {
            stringResource(R.string.cpu_load, it.toInt().coerceIn(0, 100))
        },
        cpu?.averageFrequencyMhz?.let { frequencyWord(it) }
    ).joinToString(" · ").ifEmpty { unknown }
}

@Composable
private fun networkDetails(snapshot: MonitorSnapshot): String {
    val network = when (snapshot.networkType) {
        NetworkType.WIFI -> stringResource(R.string.network_wifi)
        NetworkType.MOBILE -> stringResource(R.string.network_mobile)
        NetworkType.NONE -> stringResource(R.string.network_none)
    }
    val upload = snapshot.speed?.uploadMbps
        ?.let { "↑ " + Formats.mbps(it) }
        ?: stringResource(R.string.value_unknown)
    val ping = snapshot.speed?.pingMs
        ?.let { stringResource(R.string.ping_value, it) }
        ?: stringResource(R.string.value_unknown)
    return "$upload · $ping · $network"
}

@Composable
private fun speedText(snapshot: MonitorSnapshot): String {
    if (snapshot.speedTestRunning) return stringResource(R.string.speed_short_testing)
    val download = snapshot.speed?.downloadMbps?.let { "↓ " + Formats.mbps(it) }
    return download ?: stringResource(R.string.value_unknown)
}

private fun currentTime(pattern: String): String =
    SimpleDateFormat(pattern, Locale.getDefault()).format(Date())

private fun currentDate(): String =
    SimpleDateFormat("d MMMM, EEEE", Locale.getDefault()).format(Date())

private const val PAGE_COUNT = 3
private const val CHARGING_PAGE = 1

/** Points of the mini load chart: one per second, so about one minute. */
private const val LOAD_POINTS = 60

/** One position of the pixel shift, in dp. */
private data class ShiftPos(val xDp: Int, val yDp: Int)

/**
 * Positions of the pixel shift. They stay inside 6 dp, so the eye does not see
 * the move, and each step changes both axes, so no line keeps its place.
 */
private val ShiftPositions = listOf(
    ShiftPos(0, 0),
    ShiftPos(4, 5),
    ShiftPos(-3, 6),
    ShiftPos(5, -4),
    ShiftPos(-5, -3)
)

/** Slow enough to stay unnoticed, often enough to protect the panel. */
private const val SHIFT_INTERVAL_MS = 60_000L

/** The tighter rhythm for the AOD that stays on for hours. */
private const val SHIFT_TIGHT_INTERVAL_MS = 20_000L
