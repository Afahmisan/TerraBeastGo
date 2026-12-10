package id.lumentrail.game.ui.kit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import id.lumentrail.game.domain.Item
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Regions of a Tuxemon battle sheet (128×88). */
enum class Pose(val x: Int, val y: Int, val size: Int) {
    FRONT(0, 0, 64), BACK(64, 0, 64), ICON(0, 64, 24), ICON_ALT(24, 64, 24)
}

enum class Facing(val row: Int) { DOWN(0), LEFT(1), RIGHT(2), UP(3) }

object SpriteBank {
    private val cache = HashMap<String, Bitmap>()

    fun bitmap(context: Context, path: String): Bitmap = synchronized(cache) {
        cache.getOrPut(path) {
            context.assets.open(path).use { stream ->
                BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inScaled = false })
            } ?: error("Missing sprite $path")
        }
    }

    fun beast(context: Context, speciesId: String) = bitmap(context, "beasts/$speciesId.png")
    fun trainer(context: Context, avatar: String) = bitmap(context, "trainers/$avatar.png")
    fun item(context: Context, item: Item) = bitmap(context, "items/${item.id}.png")

    val avatars = listOf("catgirl", "tennis", "postboy")

    /** Shiny beasts are a hue-shifted palette swap, like classic alternate colours. */
    fun hueMatrix(degrees: Float): FloatArray {
        val r = Math.toRadians(degrees.toDouble())
        val c = cos(r).toFloat()
        val s = sin(r).toFloat()
        val lr = .213f; val lg = .715f; val lb = .072f
        return floatArrayOf(
            lr + c * (1 - lr) - s * lr, lg - c * lg - s * lg, lb - c * lb + s * (1 - lb), 0f, 0f,
            lr - c * lr + s * .143f, lg + c * (1 - lg) + s * .140f, lb - c * lb - s * .283f, 0f, 0f,
            lr - c * lr - s * (1 - lr), lg - c * lg + s * lg, lb + c * (1 - lb) + s * lb, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    }

    const val SHINY_HUE = 150f

    /** A map marker: the beast's front sprite, scaled with hard pixels, standing on a shadow. */
    fun beastMarker(context: Context, speciesId: String, shiny: Boolean, scale: Int = 3): Bitmap {
        val sheet = beast(context, speciesId)
        val size = Pose.FRONT.size * scale
        val out = Bitmap.createBitmap(size, size + 8, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55000000 }
        canvas.drawOval(RectF(size * .22f, size - 10f, size * .78f, size + 6f), shadow)
        val paint = Paint().apply {
            isFilterBitmap = false
            if (shiny) colorFilter = ColorMatrixColorFilter(hueMatrix(SHINY_HUE))
        }
        canvas.drawBitmap(sheet, Rect(0, 0, 64, 64), Rect(0, 0, size, size), paint)
        return out
    }

    fun trainerFrame(context: Context, avatar: String, facing: Facing, frame: Int, scale: Int = 6): Bitmap {
        val sheet = trainer(context, avatar)
        val out = Bitmap.createBitmap(16 * scale, 32 * scale + 6, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawOval(RectF(10f, 32f * scale - 8, 16f * scale - 10, 32f * scale + 6), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66000000 })
        canvas.drawBitmap(sheet, Rect(frame * 16, facing.row * 32, frame * 16 + 16, facing.row * 32 + 32),
            Rect(0, 0, 16 * scale, 32 * scale), Paint().apply { isFilterBitmap = false })
        return out
    }

    /** A rival on the map: the trainer facing you with a red "!" speech bubble above their head. */
    fun rivalMarker(context: Context, avatar: String, scale: Int = 5): Bitmap {
        val body = trainerFrame(context, avatar, Facing.DOWN, 1, scale)
        val bubble = 12 * scale
        val out = Bitmap.createBitmap(body.width + bubble / 2, body.height + bubble, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(body, 0f, bubble.toFloat(), null)
        val left = body.width - bubble / 2f
        val ink = Paint().apply { color = 0xFF1A1C2C.toInt() }
        val fill = Paint().apply { color = 0xFFF4F4F4.toInt() }
        val red = Paint().apply { color = 0xFFB13E53.toInt() }
        val u = scale.toFloat()
        canvas.drawRect(left, 0f, left + 10 * u, 10 * u, ink)
        canvas.drawRect(left + u, u, left + 9 * u, 9 * u, fill)
        canvas.drawRect(left + 4 * u, 2 * u, left + 6 * u, 6 * u, red)
        canvas.drawRect(left + 4 * u, 7 * u, left + 6 * u, 8 * u, red)
        canvas.drawRect(left + 2 * u, 10 * u, left + 4 * u, 12 * u, ink)
        return out
    }

    fun scaled(bitmap: Bitmap, scale: Int): Bitmap = Bitmap.createScaledBitmap(bitmap, bitmap.width * scale, bitmap.height * scale, false)
}

private val shinyFilter = ColorFilter.colorMatrix(ColorMatrix(SpriteBank.hueMatrix(SpriteBank.SHINY_HUE)))
private val silhouetteFilter = ColorFilter.tint(Px.Ink, BlendMode.SrcIn)

@Composable
internal fun rememberImage(path: String): ImageBitmap {
    val context = LocalContext.current
    return remember(path) { SpriteBank.bitmap(context, path).asImageBitmap() }
}

/**
 * Draws one region of a sprite sheet with crisp pixels, fitted and bottom-centred in [modifier]'s bounds.
 * [flash] whitens the sprite (hit feedback); [silhouette] hides an unseen beast.
 */
@Composable
fun SheetImage(
    path: String, srcX: Int, srcY: Int, srcW: Int, srcH: Int, modifier: Modifier,
    shiny: Boolean = false, silhouette: Boolean = false, flash: Float = 0f, alpha: Float = 1f, tint: Color? = null
) {
    val image = rememberImage(path)
    Canvas(modifier) {
        val scale = min(size.width / srcW, size.height / srcH)
        // Integer scaling keeps every source pixel the same size once there is room for it.
        val s = if (scale >= 2f) kotlin.math.floor(scale) else scale
        val w = (srcW * s).roundToInt()
        val h = (srcH * s).roundToInt()
        val dst = IntOffset(((size.width - w) / 2).roundToInt(), (size.height - h).roundToInt())
        val filter = when {
            silhouette -> silhouetteFilter
            tint != null -> ColorFilter.tint(tint, BlendMode.SrcIn)
            shiny -> shinyFilter
            else -> null
        }
        drawImage(image, IntOffset(srcX, srcY), IntSize(srcW, srcH), dst, IntSize(w, h),
            alpha = alpha, colorFilter = filter, filterQuality = FilterQuality.None)
        if (flash > 0f) drawImage(image, IntOffset(srcX, srcY), IntSize(srcW, srcH), dst, IntSize(w, h),
            alpha = flash.coerceIn(0f, 1f) * alpha, colorFilter = ColorFilter.tint(Color.White, BlendMode.SrcIn),
            filterQuality = FilterQuality.None)
    }
}

@Composable
fun BeastSprite(
    speciesId: String, modifier: Modifier, pose: Pose = Pose.FRONT, shiny: Boolean = false,
    silhouette: Boolean = false, flash: Float = 0f, alpha: Float = 1f, tint: Color? = null
) = SheetImage("beasts/$speciesId.png", pose.x, pose.y, pose.size, pose.size, modifier, shiny, silhouette, flash, alpha, tint)

@Composable
fun TrainerSprite(avatar: String, modifier: Modifier, facing: Facing = Facing.DOWN, frame: Int = 1) =
    SheetImage("trainers/$avatar.png", frame * 16, facing.row * 32, 16, 32, modifier)

@Composable
fun ItemIcon(item: Item, modifier: Modifier, alpha: Float = 1f) = ArtImage(itemArt(item), modifier, alpha)

/** One distinct pixel icon per item: no two items share a shape or colour scheme. */
fun itemArt(item: Item): Art = when (item) {
    Item.ORB -> Arts.orbItem
    Item.GREAT_ORB -> Arts.greatOrb
    Item.ULTRA_ORB -> Arts.ultraOrb
    Item.BERRY -> Arts.calmBerry
    Item.GOLDEN_BERRY -> Arts.goldenBerry
    Item.POTION -> Arts.potion
}

@Composable
fun ArtImage(art: Art, modifier: Modifier, alpha: Float = 1f) {
    val image = remember(art) { art.bitmap().asImageBitmap() }
    Box(modifier) {
        Canvas(Modifier.matchParentSize()) {
            val s = min(size.width / art.width, size.height / art.height)
            val w = (art.width * s).roundToInt()
            val h = (art.height * s).roundToInt()
            drawImage(image, IntOffset.Zero, IntSize(art.width, art.height),
                IntOffset(((size.width - w) / 2).roundToInt(), ((size.height - h) / 2).roundToInt()), IntSize(w, h),
                alpha = alpha, filterQuality = FilterQuality.None)
        }
    }
}
