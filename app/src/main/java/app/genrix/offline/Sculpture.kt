package app.genrix.offline

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.core.graphics.ColorUtils
import kotlin.math.*

val Motion = staticCompositionLocalOf { true }

// Project a tubular trefoil in perspective. Each segment has a cached cross-section
// shader, so motion doesn't allocate new shaders or bitmaps on every frame.
private class Ribbon {
    private val count=240
    private val ramps=intArrayOf(0xff6560fa.toInt(),0xffa285ff.toInt(),0xffff91c7.toInt(),
        0xfffcaa79.toInt(),0xff9573ff.toInt(),0xff467cff.toInt(),0xff50dcd1.toInt(),0xff6560fa.toInt())
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val path=Path()
    private val matrix=Matrix()
    private val black=0xff251069.toInt()
    private class Slice(val a:Float,val b:Float,val c:Float,val shader:LinearGradient) {
        var x=0f; var y=0f; var z=0f; var r=0f
        var dx=0f; var dy=0f
    }
    private val segments=Array(count) { i ->
        val t=i*2*PI/count
        val stop=i.toFloat()/count*(ramps.size-1)
        val base=ColorUtils.blendARGB(ramps[stop.toInt()],ramps[stop.toInt()+1],stop%1f)
        fun light(v:Float)=ColorUtils.blendARGB(base,if(v<0) black else -1,abs(v))
        val shader=LinearGradient(-1f,0f,1f,0f,
            intArrayOf(light(.25f),light(-.36f),light(-.05f),light(.45f),light(.84f),light(.32f),light(.04f),light(.54f)),
            floatArrayOf(0f,.08f,.35f,.6f,.75f,.87f,.96f,1f),Shader.TileMode.CLAMP)
        Slice((sin(t)+2*sin(2*t)).toFloat(),(cos(t)-2*cos(2*t)).toFloat(),(-sin(3*t)).toFloat(),shader)
    }
    private val order=Array(count){it}
    private val byDepth=compareBy<Int> {segments[it].z}
    fun paint(canvas:Canvas,w:Float,h:Float,phase:Float) {
        val tilt=.28f*sin(phase)
        val angle=.32f*cos(phase)+.22f
        val spin=phase-.36f
        val ca=cos(tilt); val sa=sin(tilt); val cb=cos(angle); val sb=sin(angle)
        val cr=cos(spin); val sr=sin(spin)
        val unit=min(w,h)/7.95f
        for(p in segments) {
            val y=p.b*ca-p.c*sa
            val z=p.b*sa+p.c*ca
            val x=p.a*cb+z*sb
            p.z=z*cb-p.a*sb
            val k=unit*14f/(14f-p.z)
            p.x=w*.5f+k*(x*cr-y*sr)
            p.y=h*.5f+k*(y*cr+x*sr)
            p.r=k*.67f
        }
        for(i in segments.indices) {
            val p=segments[i];val a=segments[(i+count-1)%count];val b=segments[(i+1)%count]
            val x=b.x-a.x;val y=b.y-a.y
            val d=max(.01f,hypot(x,y))
            p.dx=-y/d*p.r;p.dy=x/d*p.r
        }
        order.sortWith(byDepth)
        for(i in order) {
            val p=segments[i];val q=segments[(i+1)%count]
            val over=-.92f/p.r
            val ox=p.dy*over;val oy=-p.dx*over
            path.rewind()
            path.moveTo(p.x+p.dx+ox,p.y+p.dy+oy)
            path.lineTo(q.x+q.dx-ox,q.y+q.dy-oy)
            path.lineTo(q.x-q.dx-ox,q.y-q.dy-oy)
            path.lineTo(p.x-p.dx+ox,p.y-p.dy+oy)
            path.close()
            matrix.setScale(p.r,p.r)
            matrix.postRotate(atan2(p.dy+q.dy,p.dx+q.dx)*57.29578f)
            matrix.postTranslate((p.x+q.x)/2,(p.y+q.y)/2)
            p.shader.setLocalMatrix(matrix)
            paint.shader=p.shader
            canvas.drawPath(path,paint)
        }
    }
}
@Composable fun Sculpture(modifier:Modifier) {
    val mesh=remember { Ribbon() }
    val phase=if(Motion.current) rememberInfiniteTransition(label="Sculpture").animateFloat(
        0f,6.2831855f,infiniteRepeatable(tween(30000,easing=LinearEasing)),label="Orbit") else null
    Canvas(modifier) {mesh.paint(drawContext.canvas.nativeCanvas,size.width,size.height,phase?.value ?: 0f)}
}
