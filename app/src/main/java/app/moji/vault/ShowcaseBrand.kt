package app.moji.vault

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.min

/** A locally drawn sample tile; no remote favicon requests or user data. */
@Composable
internal fun ShowcaseBrand(brand: String, size: Dp, modifier: Modifier = Modifier) {
    val outer = RoundedCornerShape(size * .25f)
    Box(modifier.size(size).shadow(3.dp, outer, clip = false).clip(outer).background(Color.White), contentAlignment = Alignment.Center) {
        when (brand) {
            "claude" -> BrandInset(R.drawable.sample_brand_claude, Color(0xffd77c5e), Color.White, size)
            "x" -> BrandInset(R.drawable.sample_brand_x, Color(0xff0c0d0f), Color.White, size)
            "spotify" -> BrandInset(R.drawable.sample_brand_spotify, Color(0xff0c0d0f), Color(0xff1ed760), size)
            "youtube" -> BrandGlyph(R.drawable.sample_brand_youtube, Color(0xffff0033), size * .62f)
            "github" -> BrandGlyph(R.drawable.sample_brand_github, Color(0xff17191b), size * .66f)
            "icloud" -> BrandGlyph(R.drawable.sample_brand_icloud, Color(0xff38a8ed), size * .72f)
            "cloudflare" -> BrandGlyph(R.drawable.sample_brand_cloudflare, Color(0xfff47a2b), size * .72f)
            "appstore" -> BrandInset(R.drawable.sample_brand_appstore, Color(0xff168bef), Color.White, size)
            "gemini" -> GeminiMark(size * .67f)
            "fire" -> FireMark(size * .68f)
            "u" -> UMark(size * .65f)
            else -> WaveMark(size * .67f)
        }
    }
}

@Composable private fun BrandInset(resource: Int, bg: Color, ink: Color, size: Dp) {
    Box(Modifier.size(size * .78f).clip(RoundedCornerShape(size * .18f)).background(bg), contentAlignment = Alignment.Center) {
        BrandGlyph(resource, ink, size * .56f)
    }
}

@Composable private fun BrandGlyph(resource: Int, color: Color, size: Dp) {
    Image(painterResource(resource), null, Modifier.size(size), colorFilter = ColorFilter.tint(color))
}

@Composable private fun GeminiMark(size: Dp) {
    Canvas(Modifier.size(size)) {
        val w=this.size.width;val h=this.size.height
        val star=Path().apply {
            moveTo(w*.5f, 0f); cubicTo(w*.54f,h*.27f,w*.73f,h*.46f,w,h*.5f)
            cubicTo(w*.73f,h*.54f,w*.54f,h*.73f,w*.5f,h)
            cubicTo(w*.46f,h*.73f,w*.27f,h*.54f,0f,h*.5f)
            cubicTo(w*.27f,h*.46f,w*.46f,h*.27f,w*.5f,0f);close()
        }
        drawPath(star, Brush.linearGradient(listOf(Color(0xff3c95f5),Color(0xff6968d8),Color(0xffed8887),Color(0xffffd080))))
    }
}

@Composable private fun FireMark(size: Dp) {
    Canvas(Modifier.size(size)) {
        val w=this.size.width;val h=this.size.height
        val flame=Path().apply {
            moveTo(w*.52f,0f);cubicTo(w*.48f,h*.24f,w*.2f,h*.27f,w*.2f,h*.61f)
            cubicTo(w*.2f,h*.87f,w*.34f,h,w*.52f,h);cubicTo(w*.75f,h,w*.85f,h*.82f,w*.8f,h*.58f)
            cubicTo(w*.77f,h*.43f,w*.66f,h*.35f,w*.63f,h*.24f);cubicTo(w*.56f,h*.3f,w*.55f,h*.35f,w*.55f,h*.4f)
            cubicTo(w*.42f,h*.29f,w*.6f,h*.14f,w*.52f,0f);close()
        }
        drawPath(flame,Brush.verticalGradient(listOf(Color(0xffffba45),Color(0xfff14d2c),Color(0xffdc3d24))))
    }
}

@Composable private fun UMark(size: Dp) {
    Canvas(Modifier.size(size)) {
        val stroke=this.size.width*.22f
        drawRoundRect(Color(0xff161a32),cornerRadius=androidx.compose.ui.geometry.CornerRadius(this.size.width*.25f))
        drawArc(brush=Brush.verticalGradient(listOf(Color(0xff7556d4),Color(0xff21aee5))),startAngle=12f,sweepAngle=156f,
            useCenter=false,topLeft=androidx.compose.ui.geometry.Offset(this.size.width*.22f,this.size.height*.20f),
            size=Size(this.size.width*.56f,this.size.height*.56f),style=Stroke(stroke,cap=StrokeCap.Round))
    }
}

@Composable private fun WaveMark(size: Dp) {
    Canvas(Modifier.size(size)) {
        val w=this.size.width;val h=this.size.height
        listOf(Color(0xff2faaf0),Color(0xff21c3b5),Color(0xffffbc36)).forEachIndexed { i,color ->
            val y=h*(.30f+i*.17f)
            val path=Path().apply {moveTo(w*.14f,y);cubicTo(w*.31f,y-h*.18f,w*.47f,y+h*.18f,w*.61f,y);cubicTo(w*.72f,y-h*.12f,w*.8f,y-h*.08f,w*.88f,y)}
            drawPath(path,color,style=Stroke(w*.10f,cap=StrokeCap.Round))
        }
    }
}

/** Vertical ticket with the same small side cut-outs as the reference. */
internal class ShowcaseTicketShape(private val notchAt: Float = .67f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w=size.width;val h=size.height
        val radius=min(with(density){24.dp.toPx()},min(w,h)*.2f)
        val notch=min(with(density){7.dp.toPx()},h*.06f)
        val y=h*notchAt
        val p=Path().apply {
            moveTo(radius,0f);lineTo(w-radius,0f);quadraticTo(w,0f,w,radius)
            lineTo(w,y-notch);cubicTo(w-notch,y-notch,w-notch,y+notch,w,y+notch)
            lineTo(w,h-radius);quadraticTo(w,h,w-radius,h);lineTo(radius,h);quadraticTo(0f,h,0f,h-radius)
            lineTo(0f,y+notch);cubicTo(notch,y+notch,notch,y-notch,0f,y-notch)
            lineTo(0f,radius);quadraticTo(0f,0f,radius,0f);close()
        }
        return Outline.Generic(p)
    }
}

/** Horizontal receipt with a perforated split between the description and amount. */
internal class ShowcaseReceiptShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w=size.width;val h=size.height
        val radius=min(with(density){14.dp.toPx()},h*.22f)
        val notch=min(with(density){5.dp.toPx()},h*.09f)
        val split=w*.70f
        val p=Path().apply {
            moveTo(radius,0f);lineTo(split-notch,0f);cubicTo(split-notch,notch,split+notch,notch,split+notch,0f)
            lineTo(w-radius,0f);quadraticTo(w,0f,w,radius);lineTo(w,h-radius);quadraticTo(w,h,w-radius,h)
            lineTo(split+notch,h);cubicTo(split+notch,h-notch,split-notch,h-notch,split-notch,h)
            lineTo(radius,h);quadraticTo(0f,h,0f,h-radius);lineTo(0f,radius);quadraticTo(0f,0f,radius,0f);close()
        }
        return Outline.Generic(p)
    }
}
