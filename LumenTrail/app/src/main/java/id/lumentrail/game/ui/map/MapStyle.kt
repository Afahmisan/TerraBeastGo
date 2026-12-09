package id.lumentrail.game.ui.map

import id.lumentrail.game.domain.Phase

/** Map colours per time of day, drawn from the game's 16-colour palette. */
internal data class MapPalette(
    val ground: String, val grass: String, val wood: String, val sand: String, val park: String,
    val water: String, val shore: String, val casing: String, val road: String, val path: String,
    val building: String, val range: String
)

internal fun palette(phase: Phase) = when (phase) {
    Phase.DAY -> MapPalette("#8fd36b", "#7bc85a", "#4ea65a", "#e9d8b4", "#5dbb63", "#41a6f6", "#29366f",
        "#566c86", "#fff6e0", "#e9d8b4", "#f4ead2", "#ffcd75")
    Phase.DUSK -> MapPalette("#c58a62", "#b7865a", "#7d5a4f", "#e7b98a", "#8d7a4f", "#3b5dc9", "#1a1c2c",
        "#5d275d", "#ffcd75", "#e9a76a", "#efb27f", "#ffcd75")
    Phase.NIGHT -> MapPalette("#29366f", "#2f4377", "#22305f", "#566c86", "#257179", "#1a1c2c", "#73eff7",
        "#1a1c2c", "#566c86", "#3b4a73", "#3d4a78", "#73eff7")
}

internal fun mapStyle(p: MapPalette): String = """
{
 "version": 8,
 "name": "TerraBeast Retro",
 "sources": {"terrain": {"type": "vector", "url": "https://tiles.openfreemap.org/planet"}},
 "layers": [
  {"id": "ground", "type": "background", "paint": {"background-color": "${p.ground}"}},
  {"id": "landcover", "type": "fill", "source": "terrain", "source-layer": "landcover",
   "paint": {"fill-antialias": false, "fill-color": ["match", ["get", "class"], ["wood", "forest"], "${p.wood}", "sand", "${p.sand}", "${p.grass}"]}},
  {"id": "park", "type": "fill", "source": "terrain", "source-layer": "park", "paint": {"fill-antialias": false, "fill-color": "${p.park}"}},
  {"id": "water", "type": "fill", "source": "terrain", "source-layer": "water", "paint": {"fill-antialias": false, "fill-color": "${p.water}"}},
  {"id": "shore", "type": "line", "source": "terrain", "source-layer": "water", "paint": {"line-color": "${p.shore}", "line-width": 2}},
  {"id": "waterway", "type": "line", "source": "terrain", "source-layer": "waterway", "paint": {"line-color": "${p.water}", "line-width": 4}},
  {"id": "road-casing", "type": "line", "source": "terrain", "source-layer": "transportation",
   "filter": ["!in", "class", "path", "track"], "layout": {"line-cap": "square", "line-join": "miter"},
   "paint": {"line-color": "${p.casing}", "line-width": ["interpolate", ["linear"], ["zoom"], 14, 4, 17, 15, 19, 34]}},
  {"id": "road", "type": "line", "source": "terrain", "source-layer": "transportation",
   "filter": ["!in", "class", "path", "track"], "layout": {"line-cap": "square", "line-join": "miter"},
   "paint": {"line-color": "${p.road}", "line-width": ["interpolate", ["linear"], ["zoom"], 14, 2, 17, 10, 19, 26]}},
  {"id": "path", "type": "line", "source": "terrain", "source-layer": "transportation",
   "filter": ["in", "class", "path", "track"],
   "paint": {"line-color": "${p.path}", "line-width": ["interpolate", ["linear"], ["zoom"], 15, 2, 19, 8], "line-dasharray": [2, 1]}},
  {"id": "buildings", "type": "fill-extrusion", "source": "terrain", "source-layer": "building", "minzoom": 15,
   "paint": {"fill-extrusion-color": "${p.building}", "fill-extrusion-vertical-gradient": false,
    "fill-extrusion-height": ["min", 18, ["coalesce", ["get", "render_height"], 6]], "fill-extrusion-opacity": 0.9}}
 ]
}
""".trimIndent()
