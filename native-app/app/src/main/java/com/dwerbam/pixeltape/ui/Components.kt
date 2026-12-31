package com.dwerbam.pixeltape.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dwerbam.pixeltape.data.displayTitle
import kotlinx.coroutines.delay
import kotlin.math.*

/** Ancho de contenido centrado (móvil primero; en pantallas anchas no se estira). */
val ContentMaxWidth = 560.dp

@Composable
fun CenteredColumn(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(modifier.widthIn(max = ContentMaxWidth).fillMaxWidth(), content = content)
    }
}

@Composable
fun PixelFrame(modifier: Modifier = Modifier, border: Color = PixelCyan, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .background(PixelPanel)
            .border(2.dp, border)
            .padding(12.dp),
        content = content
    )
}

/** EQ fijo. realLevel!=null solo con señal real; si no, animación solo al reproducir. */
@Composable
fun EqBars(playing: Boolean, realLevel: Float? = null, modifier: Modifier = Modifier) {
    val bars = remember { List(12) { 0.35f + kotlin.random.Random.nextFloat() * 0.65f } }
    val totalHeight = 26.dp
    Row(
        modifier.height(totalHeight),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.Bottom
    ) {
        bars.forEachIndexed { i, base ->
            val anim = if (playing) {
                val phase = rememberInfiniteTransition(label = "eq$i")
                val value by phase.animateFloat(
                    initialValue = base * 0.4f,
                    targetValue = base,
                    animationSpec = infiniteRepeatable(
                        animation = tween(480 + i * 37, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "eqv$i"
                )
                value
            } else {
                0.25f
            }
            val frac = if (realLevel != null && playing) {
                val wave = (0.55f + 0.45f * ((i * 37) % 10) / 10f)
                val level = realLevel.coerceIn(0.05f, 1f)
                (anim.coerceIn(0f, 1f) * 0.45f + level * wave * 0.75f).coerceIn(0.08f, 1f)
            } else {
                anim.coerceIn(0f, 1f)
            }
            Box(
                Modifier.width(13.dp).height(totalHeight).background(Color.Transparent)
            ) {
                Box(
                    Modifier.align(Alignment.BottomCenter)
                        .width(13.dp)
                        .height((totalHeight.value * frac).dp)
                        .background(if (i % 2 == 0) PixelCyan else PixelMagenta)
                )
            }
        }
    }
}

@Composable
fun LedDot(on: Boolean, size: androidx.compose.ui.unit.Dp = 12.dp) {
    if (!on) {
        Box(Modifier.size(size).background(Color(0xFF3A2780)))
        return
    }
    val transition = rememberInfiniteTransition(label = "led")
    val alpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "ledpulse"
    )
    Box(
        Modifier.size(size)
            .background(PixelGreen.copy(alpha = alpha))
    )
}

/** Identidad por álbum desde hash: paleta, manchas, serie y tipo. */
data class CassetteIdentity(
    val seed4: Int,
    val shell: Color,
    val shellDark: Color,
    val accent: Color,
    val labelBg: Color,
    val labelText: Color,
    val brandText: Color,
    val onShellText: Color,
    val spots: List<Spot>,
    val serial: String,
    val typeLabel: String,
    val bold: Boolean
) {
    data class Spot(val x: Float, val y: Float, val r: Float, val alpha: Float, val light: Boolean)
}

private fun seededRandom(seed: Int): () -> Float {
    var s = (seed * 1103515245 + 12345).let { if (it < 0) -it else it }
    if (s == 0) s = 1
    return {
        s = (s * 1103515245 + 12345) and 0x7fffffff
        (s % 10000) / 10000f
    }
}

private fun luminance(c: Color): Float =
    0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue

private fun onColor(bg: Color): Color =
    if (luminance(bg) > 0.55f) Color(0xFF12041F) else Color(0xFFF4F1FF)

fun cassetteIdentityFor(albumKey: String): CassetteIdentity {
    var h = 2166136261u
    for (ch in albumKey) {
        h = h xor ch.code.toUInt()
        h *= 16777619u
    }
    val seed4 = (h and 0xFFFFu).toInt()
    val rnd = seededRandom(seed4 + 7)
    val palettes = listOf(
        Triple(Color(0xFF170A33), Color(0xFF00E5FF), Color(0xFFFFE600)),
        Triple(Color(0xFF2B0A1E), Color(0xFFFF2E88), Color(0xFFFFE600)),
        Triple(Color(0xFF06231F), Color(0xFF3DFF7A), Color(0xFFE8E6FF)),
        Triple(Color(0xFF3A1C00), Color(0xFFFF9F1C), Color(0xFF12041F)),
        Triple(Color(0xFF101E42), Color(0xFF7DD3FC), Color(0xFFF4F1FF)),
        Triple(Color(0xFFE8E6FF), Color(0xFFFF2E88), Color(0xFF170A33)),
        Triple(Color(0xFFFFE600), Color(0xFF170A33), Color(0xFF170A33)),
        Triple(Color(0xFF1E1B4B), Color(0xFFA5B4FC), Color(0xFFFFE600))
    )
    val (shell, accent, labelBg) = palettes[seed4 % palettes.size]
    val shellDark = Color(
        red = (shell.red * 0.55f).coerceIn(0f, 1f),
        green = (shell.green * 0.55f).coerceIn(0f, 1f),
        blue = (shell.blue * 0.55f).coerceIn(0f, 1f)
    )
    val spots = (0 until 3 + (seed4 % 4)).map {
        CassetteIdentity.Spot(
            x = 16f + rnd() * 268f,
            y = 42f + rnd() * 150f,
            r = 4f + rnd() * 13f,
            alpha = 0.10f + rnd() * 0.16f,
            light = rnd() > 0.5f
        )
    }
    val types = listOf("TYPE I", "TYPE II", "CHROME", "NORMAL", "CrO2")
    return CassetteIdentity(
        seed4 = seed4,
        shell = shell,
        shellDark = shellDark,
        accent = accent,
        labelBg = labelBg,
        labelText = onColor(labelBg),
        brandText = onColor(shell),
        onShellText = onColor(shell),
        spots = spots,
        serial = "%04d".format(seed4),
        typeLabel = types[(seed4 / 7) % types.size],
        bold = seed4 % 3 != 0
    )
}

fun albumKeyOf(subtitle: String, title: String): String {
    val path = subtitle.removePrefix("💾 ").trim()
    if (path.isBlank()) return title
    val parts = path.split("/").filter { it.isNotEmpty() }
    return when {
        parts.size >= 3 -> parts[parts.lastIndex - 2]
        parts.size == 2 -> parts[0]
        else -> title
    }
}

/** Cassette por álbum. Ambas bobinas mismo sentido; menos cinta = más rápido. */
@Composable
fun CassetteView(
    title: String,
    playing: Boolean,
    progress: Float,
    albumKey: String = title,
    modifier: Modifier = Modifier,
    cover: androidx.compose.ui.graphics.ImageBitmap? = null
) {
    val identity = remember(albumKey) { cassetteIdentityFor(albumKey) }
    var angleL by remember(albumKey) { mutableFloatStateOf(0f) }
    var angleR by remember(albumKey) { mutableFloatStateOf(0f) }
    val progressState = remember { mutableFloatStateOf(progress) }
    progressState.value = progress
    LaunchedEffect(playing, albumKey) {
        if (!playing) return@LaunchedEffect
        while (true) {
            val p = progressState.value.coerceIn(0f, 1f)
            val rL = 13f + 31f * (1f - p)
            val rR = 13f + 31f * p
            angleL += (150f / max(rL, 12f)) * 1.15f
            angleR += (150f / max(rR, 12f)) * 1.15f
            delay(16)
        }
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.widthIn(max = 520.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxWidth().aspectRatio(300f / 210f)) {
                val w = size.width; val h = size.height
                // Cassette estándar: 100,4 x 63,8 mm -> cuerpo 288x184 (1,565:1), lienzo 300x210 con aire para la sombra.
                val vw = 300f; val vh = 210f
                val sx = w / vw; val sy = h / vh
                fun X(v: Float): Float = v * sx
                fun Y(v: Float): Float = v * sy
                fun S(v: Float): Float = v * sx
                // Silueta exterior = rectángulo completo con las 4 esquinas redondeadas (como la carcasa real);
                // el perfil escalonado de abajo es un detalle interior, no el contorno.
                val shellPath = Path().apply {
                    val r = S(10f)
                    moveTo(X(6f) + r, Y(12f))
                    lineTo(X(294f) - r, Y(12f)); quadraticBezierTo(X(294f), Y(12f), X(294f), Y(12f) + r)
                    lineTo(X(294f), Y(196f) - r); quadraticBezierTo(X(294f), Y(196f), X(294f) - r, Y(196f))
                    lineTo(X(6f) + r, Y(196f)); quadraticBezierTo(X(6f), Y(196f), X(6f), Y(196f) - r)
                    lineTo(X(6f), Y(12f) + r); quadraticBezierTo(X(6f), Y(12f), X(6f) + r, Y(12f)); close()
                }
                val shadowPath = Path().apply {
                    val r = S(10f)
                    moveTo(X(12f) + r, Y(18f))
                    lineTo(X(300f) - r, Y(18f)); quadraticBezierTo(X(300f), Y(18f), X(300f), Y(18f) + r)
                    lineTo(X(300f), Y(202f) - r); quadraticBezierTo(X(300f), Y(202f), X(300f) - r, Y(202f))
                    lineTo(X(12f) + r, Y(202f)); quadraticBezierTo(X(12f), Y(202f), X(12f), Y(202f) - r)
                    lineTo(X(12f), Y(18f) + r); quadraticBezierTo(X(12f), Y(18f), X(12f) + r, Y(18f)); close()
                }
                // Sombra dura desplazada (pixel), contenida en el lienzo.
                drawPath(shadowPath, Color.Black.copy(alpha = 0.55f))
                val gradSteps = 12
                clipPath(shellPath) {
                    for (i in 0 until gradSteps) {
                        val t = i.toFloat() / gradSteps
                        val col = Color(
                            red = identity.shell.red + (identity.shellDark.red - identity.shell.red) * t,
                            green = identity.shell.green + (identity.shellDark.green - identity.shell.green) * t,
                            blue = identity.shell.blue + (identity.shellDark.blue - identity.shell.blue) * t
                        )
                        drawRect(col, Offset(X(6f), Y(12f) + (Y(184f) / gradSteps) * i), androidx.compose.ui.geometry.Size(X(288f), Y(184f) / gradSteps + 1f))
                    }
                    // Serigrafía: la portada recortada a la silueta, con velo oscuro para legibilidad.
                    if (cover != null) {
                        val shellLeft = X(6f); val shellTop = Y(12f)
                        val shellW = X(288f); val shellH = Y(184f)
                        val coverScale = maxOf(shellW / cover.width.toFloat(), shellH / cover.height.toFloat())
                        val coverSrcW = (shellW / coverScale).toInt().coerceIn(1, cover.width)
                        val coverSrcH = (shellH / coverScale).toInt().coerceIn(1, cover.height)
                        val coverSrcX = ((cover.width - coverSrcW) / 2).coerceAtLeast(0)
                        val coverSrcY = ((cover.height - coverSrcH) / 2).coerceAtLeast(0)
                        drawImage(
                            image = cover,
                            srcOffset = androidx.compose.ui.unit.IntOffset(coverSrcX, coverSrcY),
                            srcSize = IntSize(coverSrcW, coverSrcH),
                            dstOffset = androidx.compose.ui.unit.IntOffset(shellLeft.toInt(), shellTop.toInt()),
                            dstSize = IntSize(shellW.toInt().coerceAtLeast(1), shellH.toInt().coerceAtLeast(1)),
                            alpha = 0.92f
                        )
                        drawRect(Color(0xFF0B0218).copy(alpha = 0.42f), Offset(X(6f), Y(12f)), androidx.compose.ui.geometry.Size(X(288f), Y(184f)))
                    }
                }
                for (sp in identity.spots) {
                    drawCircle(
                        (if (sp.light) Color.White else Color.Black).copy(alpha = sp.alpha),
                        sp.r * sx, Offset(X(sp.x), Y(sp.y))
                    )
                }
                // Contorno exterior único: rectángulo completo con las 4 esquinas redondeadas.
                drawPath(shellPath, identity.accent, style = Stroke(width = S(3f)))
                drawRect(identity.accent.copy(alpha = 0.35f), Offset(X(14f), Y(20f)), androidx.compose.ui.geometry.Size(X(272f), Y(152f)), style = Stroke(1.5f))
                // Detalle interior inferior (trampilla escalonada de la carcasa real), línea fina.
                val bottomDetail = Path().apply {
                    moveTo(X(44f), Y(172f))
                    lineTo(X(52f), Y(184f)); lineTo(X(96f), Y(184f)); lineTo(X(104f), Y(190f))
                    lineTo(X(196f), Y(190f)); lineTo(X(204f), Y(184f)); lineTo(X(248f), Y(184f)); lineTo(X(256f), Y(172f))
                }
                drawPath(bottomDetail, identity.accent.copy(alpha = 0.6f), style = Stroke(width = S(1.5f)))
                val prog = progress.coerceIn(0f, 1f)
                // Packs contenidos: radio máx. 29 (centro y=108, ventana 56..148 -> 52..164 libres).
                val rL = (10f + 19f * (1f - prog)) * sx
                val rR = (10f + 19f * prog) * sx
                val cL = Offset(X(92f), Y(108f))
                val cR = Offset(X(208f), Y(108f))
                fun pack(c: Offset, r: Float) {
                    drawCircle(Color(0xFF241A12), r, c)
                    var rr = r
                    while (rr > 20f * sx) {
                        rr -= 5f * sx
                        drawCircle(Color(0xFF17110B), rr, c, style = Stroke(1.2f * sx))
                    }
                }
                pack(cL, rL); pack(cR, rR)
                fun hub(c: Offset, angle: Float) {
                    rotate(angle, c) {
                        drawCircle(Color(0xFFE8E6FF), 19f * sx, c, style = Stroke(5f * sx))
                        drawCircle(Color(0xFF0D071F), 12f * sx, c)
                        drawCircle(Color(0xFFE8E6FF), 12f * sx, c, style = Stroke(2f))
                        for (i in 0 until 6) {
                            val a = Math.toRadians((i * 60).toDouble())
                            val tip = Offset(c.x + (10f * sx * cos(a)).toFloat(), c.y + (10f * sy * sin(a)).toFloat())
                            drawLine(Color(0xFFE8E6FF), c, tip, strokeWidth = 4f * sx)
                        }
                        drawCircle(Color(0xFF0D071F), 3f * sx, c)
                    }
                }
                hub(cL, angleL); hub(cR, angleR)
                // Ventana: solo el marco, sin fondo gris (se ve la serigrafía detrás).
                drawRect(identity.accent, Offset(X(28f), Y(56f)), androidx.compose.ui.geometry.Size(X(244f), Y(104f)), style = Stroke(2f))
                val tape = Color(0xFF5A3D24)
                drawLine(tape, Offset(X(92f), Y(108f) + rL), Offset(X(58f), Y(184f)), S(3f))
                drawLine(tape, Offset(X(58f), Y(184f)), Offset(X(242f), Y(184f)), S(3f))
                drawLine(tape, Offset(X(242f), Y(184f)), Offset(X(208f), Y(108f) + rR), S(3f))
                drawRect(Color(0xFF08040F), Offset(X(128f), Y(179f)), androidx.compose.ui.geometry.Size(X(44f), Y(9f)))
                drawCircle(Color(0xFFE8E6FF), 7f * sx, Offset(X(58f), Y(184f)))
                drawCircle(Color(0xFFE8E6FF), 7f * sx, Offset(X(242f), Y(184f)))
                listOf(Offset(X(20f), Y(32f)), Offset(X(280f), Y(32f)), Offset(X(20f), Y(178f)), Offset(X(280f), Y(178f))).forEach { c ->
                    drawCircle(Color(0xFF0B0218), 4f * sx, c)
                    drawLine(identity.accent, Offset(c.x - 3f * sx, c.y), Offset(c.x + 3f * sx, c.y), 1f)
                    drawLine(identity.accent, Offset(c.x, c.y - 3f * sy), Offset(c.x, c.y + 3f * sy), 1f)
                }
                // Rótulos pequeños integrados en la carcasa (sin repetir título de abajo).
                drawContext.canvas.nativeCanvas.apply {
                    val brandPaint = android.graphics.Paint().apply {
                        color = android.graphics.Color.rgb((identity.brandText.red * 255).toInt(), (identity.brandText.green * 255).toInt(), (identity.brandText.blue * 255).toInt())
                        textSize = 11f * sx
                        typeface = if (identity.bold) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.MONOSPACE
                        isAntiAlias = true
                    }
                    drawText("PIXEL TAPE", X(16f), Y(42f), brandPaint)
                    val smallPaint = android.graphics.Paint().apply {
                        color = android.graphics.Color.rgb((identity.onShellText.red * 255).toInt(), (identity.onShellText.green * 255).toInt(), (identity.onShellText.blue * 255).toInt())
                        textSize = 9f * sx
                        typeface = android.graphics.Typeface.MONOSPACE
                        isAntiAlias = true
                    }
                    drawText(identity.typeLabel, X(230f), Y(42f), smallPaint)
                    drawText("No " + identity.serial, X(230f), Y(176f), smallPaint)
                }
            }
        }
    }
}

/** Cinta continua: si el texto no cabe, se dibuja duplicado con hueco y se desplaza sin salto; si cabe, queda fijo. */
@Composable
fun TickerText(
    text: String,
    color: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.Normal,
    textAlign: TextAlign = TextAlign.Start
) {
    var containerWidthPx by remember(text) { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val style = TextStyle(
        color = color,
        fontFamily = FontFamily.Monospace,
        fontWeight = fontWeight,
        fontSize = fontSize
    )
    val measured = remember(text, fontSize, fontWeight) {
        measurer.measure(text, style = style, maxLines = 1, softWrap = false)
    }
    val textWidthPx = measured.size.width.toFloat()
    val overflow = containerWidthPx > 0f && textWidthPx > containerWidthPx + 1f
    // Ciclo = texto + hueco; velocidad constante ≈ 45 dp/s, sin pausa ni rebote.
    val gapPx = with(density) { 48.dp.toPx() }
    val cyclePx = textWidthPx + gapPx
    val durationMs = if (overflow && cyclePx > 0f) {
        with(density) { (cyclePx.toDp().value * 1000f / 45f).toInt() }.coerceIn(1200, 30000)
    } else 1
    val anim = rememberInfiniteTransition(label = "ticker")
    val offsetFraction by anim.animateFloat(
        initialValue = 0f,
        targetValue = if (overflow) 1f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = durationMs,
                easing = androidx.compose.animation.core.LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "tickerScroll"
    )
    Box(
        modifier
            .fillMaxWidth()
            .clipToBounds()
            .onSizeChanged { if (it.width > 0) containerWidthPx = it.width.toFloat() }
    ) {
        Canvas(Modifier.fillMaxWidth().height(with(density) { fontSize.toDp() * 1.35f })) {
            if (!overflow) {
                val x = when (textAlign) {
                    TextAlign.Center -> (size.width - textWidthPx) / 2f
                    TextAlign.End -> size.width - textWidthPx
                    else -> 0f
                }
                drawText(measurer, text, style = style, topLeft = Offset(x, 0f), maxLines = 1, softWrap = false)
            } else {
                // Dos copias separadas por el hueco: al completar un ciclo, la
                // segunda ocupa el sitio de la primera y el bucle no salta.
                // Solo se dibujan las que intersectan el contenedor visible
                // (drawText con origen muy negativo lanza maxWidth < 0 en Compose 1.7).
                val shiftPx = -offsetFraction * cyclePx
                val starts = listOf(shiftPx, shiftPx + cyclePx, shiftPx + cyclePx * 2f)
                for (sx0 in starts) {
                    if (sx0 + textWidthPx > 0f && sx0 < size.width) {
                        drawText(measurer, text, style = style, topLeft = Offset(sx0, 0f), maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        // Medición del contenedor cuando este aún no tiene ancho (primer frame).
        if (containerWidthPx == 0f) {
            Text(
                text,
                color = color,
                fontFamily = FontFamily.Monospace,
                fontWeight = fontWeight,
                fontSize = fontSize,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.onSizeChanged { containerWidthPx = it.width.toFloat() }
            )
        }
    }
}

fun decodeBitmap(bytes: ByteArray, maxSize: Int = 1024): ImageBitmap? {
    if (bytes.isEmpty()) return null
    return try {
        val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sample = 1
        while (opts.outWidth / sample > maxSize || opts.outHeight / sample > maxSize) sample *= 2
        val bmp = android.graphics.BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size,
            android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return null
        bmp.asImageBitmap()
    } catch (_: Exception) { null }
}

@Composable
fun CoverImage(bitmap: ImageBitmap?, contentDescription: String?, modifier: Modifier = Modifier) {
    if (bitmap == null) return
    Image(
        bitmap = bitmap,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}

/** Color de acento legible: dominante saturado de la imagen o null. Se calcula fuera del hilo principal. */
fun dominantAccentColor(bitmap: ImageBitmap): Color? {
    return runCatching {
        val androidBitmap = bitmap.asAndroidBitmap()
        val w = androidBitmap.width.coerceAtLeast(1)
        val h = androidBitmap.height.coerceAtLeast(1)
        val step = maxOf(1, maxOf(w, h) / 48)
        val buckets = mutableMapOf<Int, Int>()
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val px = androidBitmap.getPixel(x, y)
                val r = android.graphics.Color.red(px)
                val g = android.graphics.Color.green(px)
                val b = android.graphics.Color.blue(px)
                val mx = maxOf(r, maxOf(g, b))
                val mn = minOf(r, minOf(g, b))
                val sat = if (mx == 0) 0f else (mx - mn).toFloat() / mx.toFloat()
                // Ignora casi-negro/casi-blanco y poco saturados: manda el color “de álbum”.
                if (mx in 36..242 && sat > 0.22f) {
                    val key = ((r shr 5) shl 10) or ((g shr 5) shl 5) or (b shr 5)
                    buckets[key] = (buckets[key] ?: 0) + 1
                }
                x += step
            }
            y += step
        }
        val bestKey = buckets.maxByOrNull { it.value }?.key ?: return null
        val sums = intArrayOf(0, 0, 0)
        val counts = intArrayOf(0, 0, 0)
        y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val px = androidBitmap.getPixel(x, y)
                val r = android.graphics.Color.red(px)
                val g = android.graphics.Color.green(px)
                val b = android.graphics.Color.blue(px)
                val key = ((r shr 5) shl 10) or ((g shr 5) shl 5) or (b shr 5)
                if (key == bestKey) {
                    sums[0] += r; sums[1] += g; sums[2] += b
                    counts[0]++
                }
                x += step
            }
            y += step
        }
        if (counts[0] == 0) return null
        val avgR = sums[0] / counts[0]
        val avgG = sums[1] / counts[0]
        val avgB = sums[2] / counts[0]
        // Sube luminancia mínima para que el borde se lea sobre PixelPanel oscuro.
        val mx = maxOf(avgR, maxOf(avgG, avgB)).coerceAtLeast(1)
        val targetMax = 196
        val scale = if (mx < targetMax) targetMax.toFloat() / mx.toFloat() else 1f
        Color(
            red = (avgR * scale).toInt().coerceIn(0, 255),
            green = (avgG * scale).toInt().coerceIn(0, 255),
            blue = (avgB * scale).toInt().coerceIn(0, 255)
        )
    }.getOrNull()
}

/** Genera un QR legible (blanco/negro) para compartir una fuente. */
fun decodeQrBitmap(text: String, size: Int = 640): ImageBitmap? {
    return runCatching {
        val hints = mutableMapOf<com.google.zxing.EncodeHintType, Any>()
        hints[com.google.zxing.EncodeHintType.MARGIN] = 1
        hints[com.google.zxing.EncodeHintType.ERROR_CORRECTION] = com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M
        val matrix = com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, size, size, hints)
        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        for (x in 0 until size) {
            for (y in 0 until size) {
                bmp.setPixel(x, y, if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
            }
        }
        bmp.asImageBitmap()
    }.getOrNull()
}

/** Visor QR integrado: pide cámara, muestra preview y lee con ZXing. */
@OptIn(androidx.camera.core.ExperimentalGetImage::class)
@Composable
fun QrScannerView(
    hint: String,
    onCode: (String) -> Unit,
    onCancel: () -> Unit,
    onDenied: () -> Unit
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (!granted) onDenied()
    }
    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(android.Manifest.permission.CAMERA)
    }
    Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(340.dp).background(Color.Black).border(2.dp, PixelCyan)) {
            if (hasPermission) {
                QrCameraPreview(onCode)
            } else {
                Text(hint, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 12.sp, modifier = Modifier.align(Alignment.Center).padding(16.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(hint, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        PixelButton("✖", onCancel, Modifier.width(120.dp), color = PixelMagenta)
    }
}

@OptIn(androidx.camera.core.ExperimentalGetImage::class)
@Composable
private fun QrCameraPreview(onCode: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val previewView = remember { androidx.camera.view.PreviewView(context) }
    var handled by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val cameraProviderFuture = androidx.camera.lifecycle.ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = androidx.camera.core.Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            val reader = com.google.zxing.qrcode.QRCodeReader()
            val analysis = androidx.camera.core.ImageAnalysis.Builder()
                .setBackpressureStrategy(androidx.camera.core.ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(
                java.util.concurrent.Executors.newSingleThreadExecutor()
            ) { imageProxy ->
                try {
                    if (!handled) {
                        val mediaImage = imageProxy.image
                        if (mediaImage != null) {
                            val w = mediaImage.width
                            val h = mediaImage.height
                            val buffer = mediaImage.planes[0].buffer
                            val data = ByteArray(buffer.remaining())
                            buffer.get(data)
                            val source = com.google.zxing.PlanarYUVLuminanceSource(
                                data, w, h, 0, 0, w, h, false
                            )
                            val binarizer = com.google.zxing.common.HybridBinarizer(source)
                            val bitmap = com.google.zxing.BinaryBitmap(binarizer)
                            val result = reader.decode(bitmap)
                            val text = result.text?.trim().orEmpty()
                            if (text.isNotBlank()) {
                                handled = true
                                onCode(text)
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Frame sin QR legible: seguir intentando.
                } finally {
                    imageProxy.close()
                }
            }
            runCatching {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    androidx.camera.core.CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )
            }
        }, androidx.core.content.ContextCompat.getMainExecutor(context))
        onDispose {
            runCatching { cameraProviderFuture.get().unbindAll() }
        }
    }
    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
}

@Composable
fun PixelButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = PixelCyan, enabled: Boolean = true, fontSize: Int = 12) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, tween(90), label = "btnscale")
    Button(
        onClick = { pressed = false; onClick() },
        enabled = enabled,
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale },
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.Black, disabledContainerColor = Color(0xFF3A2780)),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 0.dp)
    ) {
        Text(text, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = fontSize.sp, maxLines = 1, softWrap = false)
    }
}
