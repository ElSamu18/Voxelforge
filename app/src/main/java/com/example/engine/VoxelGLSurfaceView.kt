package com.example.engine

import android.opengl.GLSurfaceView
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun VoxelGLSurfaceView(
  renderer: VoxelRenderer,
  onLookDrag: (dx: Float, dy: Float) -> Unit,
  onTapWorld: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val glView = remember {
    var downX = 0f
    var downY = 0f
    var lastX = 0f
    var lastY = 0f
    var moved = false

    object : GLSurfaceView(context) {
      override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
          MotionEvent.ACTION_DOWN -> {
            downX = event.x
            downY = event.y
            lastX = event.x
            lastY = event.y
            moved = false
            return true
          }
          MotionEvent.ACTION_MOVE -> {
            val dx = event.x - lastX
            val dy = event.y - lastY
            lastX = event.x
            lastY = event.y
            if (kotlin.math.abs(event.x - downX) > 14f || kotlin.math.abs(event.y - downY) > 14f) {
              moved = true
            }
            onLookDrag(dx, dy)
            return true
          }
          MotionEvent.ACTION_UP -> {
            if (!moved) {
              onTapWorld()
            }
            return true
          }
        }
        return super.onTouchEvent(event)
      }
    }.apply {
      setEGLContextClientVersion(2)
      preserveEGLContextOnPause = true
      setRenderer(renderer)
      renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
    }
  }

  DisposableEffect(glView) {
    glView.onResume()
    onDispose {
      glView.onPause()
    }
  }

  AndroidView(
    factory = { glView },
    modifier = modifier,
  )
}
