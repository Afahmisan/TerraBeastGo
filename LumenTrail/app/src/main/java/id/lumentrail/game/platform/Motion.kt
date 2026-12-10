package id.lumentrail.game.platform

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Device yaw/pitch in radians from the game rotation vector, used to anchor a beast in camera (AR) mode.
 * Returns null while the device has no rotation sensor.
 */
@Composable
fun rememberDeviceOrientation(enabled: Boolean): State<FloatArray?> {
    val context = LocalContext.current
    val state = remember { mutableStateOf<FloatArray?>(null) }
    DisposableEffect(enabled) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val matrix = FloatArray(9)
        val remapped = FloatArray(9)
        val angles = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(matrix, event.values)
                // Phone held upright looking through the camera.
                SensorManager.remapCoordinateSystem(matrix, SensorManager.AXIS_X, SensorManager.AXIS_Z, remapped)
                SensorManager.getOrientation(remapped, angles)
                // Low-pass the raw reading: sensor noise otherwise makes the beast twitch in camera space.
                val previous = state.value
                val yaw = if (previous == null) angles[0] else previous[0] + wrapAngle(angles[0] - previous[0]) * SMOOTHING
                val pitch = if (previous == null) angles[1] else previous[1] + (angles[1] - previous[1]) * SMOOTHING
                state.value = floatArrayOf(yaw, pitch)
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (enabled && sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { manager.unregisterListener(listener); state.value = null }
    }
    return state
}

/** Keeps the yaw difference in −π..π so the smoothing never swings the long way round. */
private fun wrapAngle(a: Float): Float = Math.IEEEremainder(a.toDouble(), 2 * Math.PI).toFloat()

/** Fraction of each new reading that is kept; the rest comes from the previous frame. */
private const val SMOOTHING = .18f
