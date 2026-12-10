package id.lumentrail.game.ui.kit

import android.graphics.Bitmap

/** Tiny hand-made pixel art, stored as text so it stays editable. '.' is transparent. */
class Art(private val rows: List<String>, private val palette: Map<Char, Long>) {
    val width = rows.maxOf { it.length }
    val height = rows.size

    init { require(rows.all { it.length == width }) { "Ragged pixel art" } }

    fun recolor(vararg changes: Pair<Char, Long>) = Art(rows, palette + changes)

    fun bitmap(scale: Int = 1): Bitmap {
        val pixels = IntArray(width * scale * height * scale)
        for (y in 0 until height) for (x in 0 until width) {
            val c = rows[y][x]
            if (c == '.') continue
            val color = (palette[c] ?: error("No colour for '$c'")).toInt()
            for (dy in 0 until scale) for (dx in 0 until scale) pixels[(y * scale + dy) * width * scale + x * scale + dx] = color
        }
        return Bitmap.createBitmap(pixels, width * scale, height * scale, Bitmap.Config.ARGB_8888)
    }
}

object Arts {
    private const val K = 0xFF1A1C2C
    private const val W = 0xFFF4F4F4

    val shrine = Art(listOf(
        ".......kk.......",
        "......kwck......",
        ".....kwccbk.....",
        "....kwcccbbk....",
        "...kwccccbbbk...",
        "..kwcccccbbbbk..",
        "..kcccccbbbbbk..",
        "...kccccbbbbk...",
        "....kcccbbbk....",
        ".....kccbbk.....",
        "......kcbk......",
        ".......kk.......",
        "................",
        "....kkkkkkkk....",
        "...kssssssssk...",
        "...kddddddddk...",
        "....kssssssk....",
        "....ksddddsk....",
        "....kssssssk....",
        "....ksddddsk....",
        "...kssssssssk...",
        "..kddddddddddk..",
        "..kkkkkkkkkkkk..",
        "................"
    ), mapOf('k' to K, 'w' to W, 'c' to 0xFF73EFF7, 'b' to 0xFF41A6F6, 's' to 0xFF94B0C2, 'd' to 0xFF566C86))
    val shrineUsed = shrine.recolor('c' to 0xFFE0B8F0, 'b' to 0xFFA05BC8)

    val arena = Art(listOf(
        ".......k........",
        ".......kff......",
        ".......kfff.....",
        ".......kff......",
        ".......k........",
        "..kkkkkkkkkkkk..",
        "..kllkkllkkllk..",
        "..kllllllllllk..",
        "..kkkkkkkkkkkk..",
        "...kllllllllk...",
        "...kffffffffk...",
        "...kfffwwfffk...",
        "...kffffffffk...",
        "...kllllllllk...",
        "...kldlllldlk...",
        "...kllllllllk...",
        "...kllllllllk...",
        "...klllddlllk...",
        "...kllddddllk...",
        "...kllddddllk...",
        "..kkkkkkkkkkkk..",
        ".kssssssssssssk.",
        ".kkkkkkkkkkkkkk.",
        "................"
    ), mapOf('k' to K, 'w' to W, 'l' to 0xFFFFF6E0, 'd' to 0xFF333C57, 's' to 0xFF94B0C2, 'f' to 0xFF38B764))

    fun arenaTier(tier: Int) = arena.recolor('f' to when (tier) { 1 -> 0xFF38B764; 2 -> 0xFF3B5DC9; else -> 0xFFB13E53 })
    val arenaCleared = arena.recolor('f' to 0xFF94B0C2, 'l' to 0xFFC8CDD6)

    val egg = Art(listOf(
        "....kkkk....",
        "...kwwwwk...",
        "..kwwwwssk..",
        "..kwwwwssk..",
        ".kwsswwwwwk.",
        ".kwsswwwwwk.",
        ".kwwwwwwssk.",
        ".kwwwwwwssk.",
        ".kwwsswwwek.",
        ".kwwsswwwek.",
        "..kwwwweek..",
        "...keeeek...",
        "....kkkk....",
        "............"
    ), mapOf('k' to K, 'w' to W, 's' to 0xFF38B764, 'e' to 0xFF94B0C2))

    fun egg(km: Int) = egg.recolor('s' to when (km) { 2 -> 0xFF38B764; 5 -> 0xFFEF7D57; else -> 0xFFA05BC8 })

    val sparkle = Art(listOf(
        "...y...",
        "...y...",
        "..yyy..",
        "yyywyyy",
        "..yyy..",
        "...y...",
        "...y..."
    ), mapOf('y' to 0xFFFFCD75, 'w' to W))
    val dust = sparkle.recolor('y' to 0xFF73EFF7)

    val sun = Art(listOf(
        "....o....",
        ".o.....o.",
        "...ooo...",
        "..oyyyo..",
        "o.oyyyo.o",
        "..oyyyo..",
        "...ooo...",
        ".o.....o.",
        "....o...."
    ), mapOf('o' to 0xFFEF7D57, 'y' to 0xFFFFCD75))

    val dusk = Art(listOf(
        ".........",
        "....o....",
        ".o.....o.",
        "...ooo...",
        "..oyyyo..",
        "ooyyyyyoo",
        "kkkkkkkkk",
        ".k.k.k.k.",
        "........."
    ), mapOf('o' to 0xFFEF7D57, 'y' to 0xFFFFCD75, 'k' to 0xFF5D275D))

    val moon = Art(listOf(
        "..yyyy...",
        ".yyy.....",
        "yyy......",
        "yy.....w.",
        "yy.......",
        "yy...w...",
        "yyy......",
        ".yyy.....",
        "..yyyy..."
    ), mapOf('y' to 0xFFFFCD75, 'w' to W))

    val candy = Art(listOf(
        "k...kkk...k",
        "kk.kcwck.kk",
        "kckkccckkck",
        "kk.kccck.kk",
        "k...kkk...k"
    ), mapOf('k' to K, 'w' to W, 'c' to 0xFFEF7D57))

    fun candy(color: Long) = candy.recolor('c' to color)

    val paw = Art(listOf(
        ".kk.kk.",
        ".kk.kk.",
        "k.....k",
        "..kkk..",
        ".kkkkk.",
        ".kkkkk.",
        "..kkk.."
    ), mapOf('k' to K))

    val heart = Art(listOf(
        ".rr.rr.",
        "rrrrrrr",
        "rrrrrrr",
        ".rrrrr.",
        "..rrr..",
        "...r..."
    ), mapOf('r' to 0xFFB13E53))

    val bag = Art(listOf(
        "....kkkk....",
        "...k....k...",
        "..kkkkkkkk..",
        ".kooooooook.",
        ".kooookoook.",
        ".kkkkkkkkkk.",
        ".koowwwoook.",
        ".koowkwoook.",
        ".koowwwoook.",
        ".kooooooook.",
        ".kooooooook.",
        "..kkkkkkkk.."
    ), mapOf('k' to K, 'o' to 0xFFEF7D57, 'w' to 0xFFFFCD75))

    val dex = Art(listOf(
        "..kkkkkkkk..",
        ".krrrrrrrrk.",
        ".krrrkkrrrk.",
        ".krrkwwkrrk.",
        ".krkwwwwkrk.",
        ".kkkkkkkkkk.",
        ".krkwwwwkrk.",
        ".krrkwwkrrk.",
        ".krrrkkrrrk.",
        ".krrrrrrrrk.",
        ".kwwwwwwwwk.",
        "..kkkkkkkk.."
    ), mapOf('k' to K, 'r' to 0xFFB13E53, 'w' to W))

    val research = Art(listOf(
        "....kkkk....",
        ".kkkkyykkkk.",
        ".kbbkkkkbbk.",
        ".kbwwwwwwbk.",
        ".kbwkkkkwbk.",
        ".kbwwwwwwbk.",
        ".kbwkkkwwbk.",
        ".kbwwwwwwbk.",
        ".kbwkkkkwbk.",
        ".kbwwwwwwbk.",
        ".kbbbbbbbbk.",
        ".kkkkkkkkkk."
    ), mapOf('k' to K, 'y' to 0xFFFFCD75, 'b' to 0xFFC28E5C, 'w' to W))

    val cap = Art(listOf(
        "....kkkk....",
        "..kkrrrrkk..",
        ".krrrrwwrrk.",
        ".krrrwwwwrk.",
        "krrrrrrrrrrk",
        "kkkkkkkkkkkk",
        "....krrrrrrk",
        ".....kkkkkk."
    ), mapOf('k' to K, 'r' to 0xFF3B5DC9, 'w' to W))

    val potion = Art(listOf(
        "....kkkk....",
        "....kbbk....",
        "....kwwk....",
        "...kwwwwk...",
        "..kwrrrrwk..",
        ".kwrrrrrrwk.",
        ".krrwrrrrrk.",
        ".krwwrrrrrk.",
        ".krrrrrrrrk.",
        "..krrrrrrk..",
        "...kkkkkk..."
    ), mapOf('k' to K, 'b' to 0xFF8B5A3C, 'w' to W, 'r' to 0xFF38B764))

    val swords = Art(listOf(
        "k..........k",
        "kwk......kwk",
        ".kwk....kwk.",
        "..kwk..kwk..",
        "...kwkkwk...",
        "....kwwk....",
        "....kwwk....",
        "...kykkyk...",
        "..kyk..kyk..",
        ".kbk....kbk.",
        "kbk......kbk",
        "kk........kk"
    ), mapOf('k' to K, 'w' to W, 'y' to 0xFFFFCD75, 'b' to 0xFF8B5A3C))

    val gear = Art(listOf(
        ".....kk.....",
        "..k.kggk.k..",
        ".kgkggggkgk.",
        "..kgggggggk.",
        ".kggkkkkggk.",
        "kgggk..kgggk",
        "kgggk..kgggk",
        ".kggkkkkggk.",
        ".kgggggggk..",
        ".kgkggggkgk.",
        "..k.kggk.k..",
        ".....kk....."
    ), mapOf('k' to K, 'g' to 0xFF94B0C2))

    // Item icons: every item has its own silhouette and colour so it reads at a glance.
    val orbItem = Art(listOf(
        ".....kkkkkk.....",
        "...kkcwwccbbkk..",
        "..kcwwccccccbbk.",
        "..kcwccccccccbk.",
        ".kccccccccccccbk",
        ".kssssskkssssssk",
        ".kgggggkwkggggsk",
        ".kssssskkssssssk",
        ".kbbbbbbbbbbbbdk",
        "..kbbbbbbbbbbdk.",
        "..kbbbbbbbbbddk.",
        "...kkbbbbbddkk..",
        ".....kkkkkk....."
    ), mapOf('k' to K, 'w' to W, 'c' to 0xFF73EFF7, 'b' to 0xFF41A6F6, 'd' to 0xFF3B5DC9, 's' to 0xFF94B0C2, 'g' to 0xFF566C86))

    val greatOrb = Art(listOf(
        "......kkkk......",
        ".....kpwwpk.....",
        "k...kpwpppqk...k",
        "kk..kpppppqk..kk",
        "kyk.kpppppqk.kyk",
        "kyykkkkkkkkkkyyk",
        "kyyykyywwyykyyyk",
        ".kyykkkkkkkkyyk.",
        "..kkkvvvvvvqkk..",
        "....kvvvvvvqk...",
        ".....kvvvvqk....",
        "......kkkk......"
    ), mapOf('k' to K, 'w' to W, 'p' to 0xFFB07CE0, 'q' to 0xFF5D275D, 'v' to 0xFF7A3FB0, 'y' to 0xFFFFCD75))

    val ultraOrb = Art(listOf(
        ".......kk.......",
        "......kyyk......",
        ".....kywyyk.....",
        "....kkkyykkk....",
        "...kooywyyook...",
        "..kooyyyyyyook..",
        ".kooyykkkkyyook.",
        ".kyyykwyyykyyyk.",
        ".kooyykkkkyyook.",
        "..kooyyyyyyook..",
        "...kooyyyyook...",
        "....kkooookk....",
        "......kkkk......"
    ), mapOf('k' to K, 'w' to W, 'y' to 0xFFFFCD75, 'o' to 0xFF333C57))

    val calmBerry = Art(listOf(
        ".........kk.....",
        "......kkkgk.....",
        ".....kllgk.kk...",
        "....kllgkkkllk..",
        ".....kkkkgllk...",
        "....kkbbkkkk....",
        "...kbwwbbbbk....",
        "..kbwbbbbbbbk...",
        "..kbbbbbbbbbk...",
        "..kbbbbbbbbdk...",
        "..kbbbbbbbddk...",
        "...kbbbbbddk....",
        "....kkkkkkk....."
    ), mapOf('k' to K, 'w' to W, 'b' to 0xFF41A6F6, 'd' to 0xFF29366F, 'l' to 0xFFA7F070, 'g' to 0xFF38B764))

    val goldenBerry = Art(listOf(
        ".............w..",
        "......kk....wyw.",
        ".....kgk.....w..",
        "....kllgk.......",
        ".....kykk.......",
        "....kyyyk.......",
        "...kywyyyk......",
        "...kwyyyyk...w..",
        "..kyyyyyyyk.wyw.",
        "..kyyyyyyok..w..",
        "..kyyyyyyok.....",
        "...kyyyyook.....",
        "....kyoook......",
        ".....kkkk......."
    ), mapOf('k' to K, 'w' to W, 'y' to 0xFFFFCD75, 'o' to 0xFFEF7D57, 'l' to 0xFFA7F070, 'g' to 0xFF38B764))
}
