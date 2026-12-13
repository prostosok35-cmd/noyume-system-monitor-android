package com.noyume.systemmonitor.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.noyume.systemmonitor.R
import com.noyume.systemmonitor.monitor.Formats

/**
 * Every sensor of the phone as a list. A tap opens the live X/Y/Z values
 * and a short chart of the first axis.
 *
 * Only the selected sensor is registered, so the screen costs almost nothing
 * while it shows the list.
 */
@Composable
fun SensorsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val manager = remember {
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    }
    val sensors = remember {
        manager?.getSensorList(Sensor.TYPE_ALL).orEmpty()
            .sortedBy { it.name.lowercase() }
    }
    var selected by remember { mutableStateOf<Sensor?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(CardBackground)
                    .clickable {
                        if (selected != null) selected = null else onBack()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = stringResource(R.string.battery_back),
                    tint = TextMain,
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(180f)
                )
            }
            ScreenHeader(
                title = selected?.let { sensorTypeWord(it) }
                    ?: stringResource(R.string.screen_sensors),
                subtitle = selected?.vendor
                    ?: stringResource(R.string.sensors_subtitle)
            )
        }

        val sensor = selected
        if (sensor != null && manager != null) {
            SensorDetail(sensor = sensor, manager = manager)
        } else if (sensors.isEmpty()) {
            CardSurface {
                Text(
                    text = stringResource(R.string.sensors_empty),
                    color = TextMuted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        } else {
            CardSurface {
                Text(
                    text = stringResource(R.string.sensors_count, sensors.size),
                    color = TextMuted,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp
                )
                sensors.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selected = item }
                            .padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                color = TextMain,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = sensorTypeWord(item),
                                color = TextMuted,
                                fontSize = 11.sp
                            )
                        }
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron_right),
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun SensorDetail(sensor: Sensor, manager: SensorManager) {
    var values by remember(sensor) { mutableStateOf<List<Float>>(emptyList()) }
    val history = remember(sensor) { mutableStateListOf<Float>() }

    // The sensor works only while the screen is visible: no battery cost in the background.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(manager, sensor, lifecycleOwner) {
        var listener: SensorEventListener? = null

        fun register() {
            if (listener != null) return
            listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val copy = event.values.copyOf()
                    values = copy.toList()
                    copy.firstOrNull()?.let { first ->
                        history.add(first)
                        if (history.size > 150) history.removeAt(0)
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }.also {
                manager.registerListener(it, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            }
        }

        fun unregister() {
            listener?.let { manager.unregisterListener(it) }
            listener = null
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE -> unregister()
                else -> Unit
            }
        }

        // This screen opens inside the running activity, so ON_RESUME may not come again.
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            register()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }

    val unit = sensorUnit(sensor.type)
    val unknown = stringResource(R.string.value_unknown)

    CardSurface {
        Text(
            text = stringResource(R.string.sensor_live),
            color = TextMuted,
            fontSize = 11.sp,
            letterSpacing = 1.2.sp
        )
        if (values.isEmpty()) {
            Text(
                text = stringResource(R.string.chart_wait),
                color = TextMuted,
                fontSize = 12.sp
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                values.take(3).forEachIndexed { index, value ->
                    MetricChip(
                        label = stringResource(R.string.sensor_axis, "XYZ"[index].toString()),
                        value = Formats.decimal(value.toDouble(), 2) + unit,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        if (history.size < 2) {
            Text(
                text = stringResource(R.string.chart_wait),
                color = TextMuted,
                fontSize = 11.sp
            )
        } else {
            LineChart(values = history.toList(), color = AccentBattery)
        }
    }

    CardSurface {
        ChipRow(
            stringResource(R.string.label_technology) to (
                sensor.vendor?.takeIf { it.isNotBlank() } ?: unknown
                ),
            stringResource(R.string.sensor_resolution) to (
                Formats.decimal(sensor.resolution.toDouble(), 3) + unit
                )
        )
        ChipRow(
            stringResource(R.string.sensor_power) to (
                Formats.decimal(sensor.power.toDouble(), 2) + " мА"
                ),
            stringResource(R.string.sensor_range) to (
                Formats.decimal(sensor.maximumRange.toDouble(), 1) + unit
                )
        )
    }
}

/** "android.sensor.accelerometer" becomes "Accelerometer". */
private fun sensorTypeWord(sensor: Sensor): String =
    sensor.stringType
        .substringAfterLast('.')
        .replace('_', ' ')
        .replaceFirstChar { it.uppercase() }

private fun sensorUnit(type: Int): String = when (type) {
    Sensor.TYPE_ACCELEROMETER,
    Sensor.TYPE_GRAVITY,
    Sensor.TYPE_LINEAR_ACCELERATION -> " м/с²"

    Sensor.TYPE_GYROSCOPE,
    Sensor.TYPE_GYROSCOPE_UNCALIBRATED -> " рад/с"

    Sensor.TYPE_MAGNETIC_FIELD,
    Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED -> " мкТл"

    Sensor.TYPE_LIGHT -> " лк"
    Sensor.TYPE_PRESSURE -> " гПа"
    Sensor.TYPE_PROXIMITY -> " см"
    Sensor.TYPE_RELATIVE_HUMIDITY -> " %"
    Sensor.TYPE_AMBIENT_TEMPERATURE -> " °C"
    else -> ""
}
