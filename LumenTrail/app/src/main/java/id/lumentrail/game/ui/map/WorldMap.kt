package id.lumentrail.game.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import id.lumentrail.game.domain.Arena
import id.lumentrail.game.domain.Geo
import id.lumentrail.game.domain.Phase
import id.lumentrail.game.domain.Rival
import id.lumentrail.game.domain.Rules
import id.lumentrail.game.domain.Shrine
import id.lumentrail.game.domain.WildSpawn
import id.lumentrail.game.ui.kit.Arts
import id.lumentrail.game.ui.kit.Facing
import id.lumentrail.game.ui.kit.SpriteBank
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Things on the map the player can tap. */
sealed interface MapTarget {
    data class Beast(val spawn: WildSpawn) : MapTarget
    data class Place(val shrine: Shrine) : MapTarget
    data class Gym(val arena: Arena) : MapTarget
    data class Foe(val rival: Rival) : MapTarget
}

class MapState {
    internal var map by mutableStateOf<MapLibreMap?>(null)
    val bearing: Double get() = map?.cameraPosition?.bearing ?: 0.0
}

/**
 * A tilted, player-locked world map. Pan is disabled like in location games; the player can
 * pinch to zoom and twist to rotate. Markers are pixel sprites added to the style on demand.
 */
@Composable
fun WorldMap(
    state: MapState,
    phase: Phase,
    player: Geo?,
    avatar: String,
    headingDeg: Double,
    moving: Boolean,
    spawns: List<WildSpawn>,
    shrines: List<Pair<Shrine, Boolean>>,
    arenas: List<Pair<Arena, Boolean>>,
    rivals: List<Rival>,
    onTap: (MapTarget) -> Unit,
    onOnline: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val tap by rememberUpdatedState(onTap)
    val targets = remember { HashMap<String, MapTarget>() }
    var ready by remember { mutableStateOf<Style?>(null) }
    val view = remember {
        MapLibre.getInstance(context.applicationContext)
        MapView(context).also { it.onCreate(Bundle()) }
    }

    NetworkWatcher(context, onOnline)
    MapLifecycle(view, owner)

    DisposableEffect(view) {
        var disposed = false
        view.getMapAsync { map ->
            if (disposed) return@getMapAsync
            state.map = map
            map.uiSettings.apply {
                isCompassEnabled = false
                isLogoEnabled = false
                isAttributionEnabled = false
                isScrollGesturesEnabled = false
                isTiltGesturesEnabled = false
                isDoubleTapGesturesEnabled = true
            }
            map.setMinZoomPreference(15.5)
            map.setMaxZoomPreference(19.0)
            map.addOnMapClickListener { latLng ->
                val p = map.projection.toScreenLocation(latLng)
                val hit = map.queryRenderedFeatures(RectF(p.x - 36, p.y - 60, p.x + 36, p.y + 24), "beasts", "places")
                    .firstNotNullOfOrNull { it.getStringProperty("id")?.let(targets::get) }
                hit?.let(tap)
                hit != null
            }
        }
        onDispose { disposed = true; state.map = null }
    }

    // (Re)install the style whenever the time of day changes.
    LaunchedEffect(phase, state.map) {
        val map = state.map ?: return@LaunchedEffect
        ready = null
        map.setStyle(Style.Builder().fromJson(mapStyle(palette(phase)))) { style ->
            installGameLayers(style, palette(phase).range)
            ready = style
        }
    }

    // The min-zoom preference clamps the initial camera, so "first fix" must be tracked explicitly.
    var centered by remember { mutableStateOf(false) }
    LaunchedEffect(ready, player) {
        val map = state.map ?: return@LaunchedEffect
        val p = player ?: return@LaunchedEffect
        val target = LatLng(p.lat, p.lon)
        val first = !centered
        centered = true
        val camera = CameraPosition.Builder().target(target).tilt(55.0)
            .zoom(if (first) 17.5 else map.cameraPosition.zoom)
            .bearing(map.cameraPosition.bearing)
            .padding(0.0, view.height * .28, 0.0, 0.0).build()
        if (first) map.moveCamera(CameraUpdateFactory.newCameraPosition(camera))
        else map.animateCamera(CameraUpdateFactory.newCameraPosition(camera), 400)
        ready?.getSourceAs<GeoJsonSource>("range")?.setGeoJson(rangeJson(p))
    }

    LaunchedEffect(ready, spawns, shrines, arenas, rivals) {
        val style = ready ?: return@LaunchedEffect
        targets.clear()
        val beastFeatures = JSONArray()
        spawns.forEach { s ->
            val icon = "b:${s.speciesId}:${s.shiny}"
            if (style.getImage(icon) == null) style.addImage(icon, SpriteBank.beastMarker(context, s.speciesId, s.shiny))
            targets[s.id] = MapTarget.Beast(s)
            beastFeatures.put(point(s.geo, JSONObject().put("id", s.id).put("icon", icon)))
        }
        val places = JSONArray()
        shrines.forEach { (shrine, used) ->
            val icon = if (used) "shrine:used" else "shrine"
            if (style.getImage(icon) == null) style.addImage(icon, (if (used) Arts.shrineUsed else Arts.shrine).bitmap(5))
            targets[shrine.id] = MapTarget.Place(shrine)
            places.put(point(shrine.geo, JSONObject().put("id", shrine.id).put("icon", icon)))
        }
        arenas.forEach { (arena, cleared) ->
            val icon = if (cleared) "arena:cleared" else "arena:${arena.tier}"
            if (style.getImage(icon) == null) style.addImage(icon, (if (cleared) Arts.arenaCleared else Arts.arenaTier(arena.tier)).bitmap(6))
            targets[arena.id] = MapTarget.Gym(arena)
            places.put(point(arena.geo, JSONObject().put("id", arena.id).put("icon", icon)))
        }
        rivals.forEach { rival ->
            val icon = "rival:${rival.trainer.avatar}"
            if (style.getImage(icon) == null) style.addImage(icon, SpriteBank.rivalMarker(context, rival.trainer.avatar))
            targets[rival.id] = MapTarget.Foe(rival)
            places.put(point(rival.geo, JSONObject().put("id", rival.id).put("icon", icon)))
        }
        style.getSourceAs<GeoJsonSource>("beasts")?.setGeoJson(collection(beastFeatures))
        style.getSourceAs<GeoJsonSource>("places")?.setGeoJson(collection(places))
    }

    // Trainer walk cycle and idle bobbing of wild beasts, at a retro frame rate.
    val currentPlayer by rememberUpdatedState(player)
    val currentHeading by rememberUpdatedState(headingDeg)
    val currentMoving by rememberUpdatedState(moving)
    LaunchedEffect(ready, avatar) {
        val style = ready ?: return@LaunchedEffect
        val frames = HashMap<String, Bitmap>()
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var tick = 0
            while (true) {
                val p = currentPlayer
                if (p != null) {
                    val relative = ((currentHeading - state.bearing) % 360 + 360) % 360
                    val facing = when {
                        !currentMoving -> Facing.DOWN
                        relative < 45 || relative >= 315 -> Facing.UP
                        relative < 135 -> Facing.RIGHT
                        relative < 225 -> Facing.DOWN
                        else -> Facing.LEFT
                    }
                    val frame = if (currentMoving) listOf(0, 1, 2, 1)[tick % 4] else 1
                    val icon = "t:$avatar:${facing.name}:$frame"
                    if (style.getImage(icon) == null) {
                        style.addImage(icon, frames.getOrPut(icon) { SpriteBank.trainerFrame(context, avatar, facing, frame) })
                    }
                    style.getSourceAs<GeoJsonSource>("trainer")?.setGeoJson(collection(JSONArray().put(point(p, JSONObject().put("icon", icon)))))
                }
                val hop = abs(sin(tick * .55)) * 7
                style.getLayerAs<SymbolLayer>("beasts")?.setProperties(PropertyFactory.iconOffset(arrayOf(0f, (-hop).toFloat())))
                tick++
                delay(150)
            }
        }
    }

    Box(modifier) { AndroidView(factory = { view }, modifier = Modifier.fillMaxSize()) }
}

private fun installGameLayers(style: Style, rangeColor: String) {
    style.addSource(GeoJsonSource("range", EMPTY))
    style.addSource(GeoJsonSource("places", EMPTY))
    style.addSource(GeoJsonSource("beasts", EMPTY))
    style.addSource(GeoJsonSource("trainer", EMPTY))
    style.addLayer(FillLayer("range-fill", "range").withProperties(PropertyFactory.fillColor(rangeColor), PropertyFactory.fillOpacity(.10f)))
    style.addLayer(LineLayer("range-line", "range").withProperties(PropertyFactory.lineColor(rangeColor),
        PropertyFactory.lineWidth(3f), PropertyFactory.lineDasharray(arrayOf(2f, 2f)), PropertyFactory.lineOpacity(.9f)))
    fun symbols(id: String) = SymbolLayer(id, id).withProperties(
        PropertyFactory.iconImage(Expression.get("icon")), PropertyFactory.iconAllowOverlap(true),
        PropertyFactory.iconIgnorePlacement(true), PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
        PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_VIEWPORT),
        PropertyFactory.symbolZOrder(Property.SYMBOL_Z_ORDER_VIEWPORT_Y)
    )
    style.addLayer(symbols("places"))
    style.addLayer(symbols("beasts"))
    style.addLayer(symbols("trainer"))
}

private const val EMPTY = """{"type":"FeatureCollection","features":[]}"""

private fun collection(features: JSONArray) = JSONObject().put("type", "FeatureCollection").put("features", features).toString()

private fun point(geo: Geo, properties: JSONObject) = JSONObject().put("type", "Feature").put("properties", properties)
    .put("geometry", JSONObject().put("type", "Point").put("coordinates", JSONArray().put(geo.lon).put(geo.lat)))

private fun rangeJson(center: Geo): String {
    val ring = JSONArray()
    for (i in 0..48) {
        val a = i * 2 * PI / 48
        val p = center.offset(Rules.CATCH_RANGE_M * cos(a), Rules.CATCH_RANGE_M * sin(a))
        ring.put(JSONArray().put(p.lon).put(p.lat))
    }
    val polygon = JSONObject().put("type", "Polygon").put("coordinates", JSONArray().put(ring))
    return collection(JSONArray().put(JSONObject().put("type", "Feature").put("properties", JSONObject()).put("geometry", polygon)))
}

@Composable
private fun MapLifecycle(view: MapView, owner: androidx.lifecycle.LifecycleOwner) {
    DisposableEffect(view, owner) {
        var started = false
        var resumed = false
        var destroyed = false
        fun start() { if (!started && !destroyed) { view.onStart(); started = true } }
        fun resume() { start(); if (!resumed && !destroyed) { view.onResume(); resumed = true } }
        fun pause() { if (resumed) { view.onPause(); resumed = false } }
        fun stop() { pause(); if (started) { view.onStop(); started = false } }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> start()
                Lifecycle.Event.ON_RESUME -> resume()
                Lifecycle.Event.ON_PAUSE -> pause()
                Lifecycle.Event.ON_STOP -> stop()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) start()
        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) resume()
        onDispose {
            owner.lifecycle.removeObserver(observer)
            stop()
            if (!destroyed) { view.onDestroy(); destroyed = true }
        }
    }
}

@Composable
private fun NetworkWatcher(context: Context, onOnline: (Boolean) -> Unit) {
    val report by rememberUpdatedState(onOnline)
    DisposableEffect(context) {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        fun online() = runCatching {
            val caps = connectivity.getNetworkCapabilities(connectivity.activeNetwork ?: return@runCatching false)
            caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        }.getOrDefault(false)
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { main.post { report(online()) } }
            override fun onLost(network: Network) { main.post { report(online()) } }
        }
        report(online())
        val registered = runCatching { connectivity.registerDefaultNetworkCallback(callback) }.isSuccess
        onDispose { if (registered) runCatching { connectivity.unregisterNetworkCallback(callback) } }
    }
}
