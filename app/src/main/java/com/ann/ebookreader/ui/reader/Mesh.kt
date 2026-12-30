package com.ann.ebookreader.ui.reader

import android.graphics.Canvas.VertexMode
import android.graphics.Paint
import android.os.Build
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.nativeCanvas

/** Before that the screen can't draw bent pictures: pages change without paper. */
val canCurl: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

/** Draws triangles between the [points], three [corners] each, filled from the picture of [paint] at [inPicture]. */
fun Canvas.drawMesh(points: FloatArray, inPicture: FloatArray, corners: ShortArray, paint: Paint) =
    nativeCanvas.drawVertices(VertexMode.TRIANGLES, points.size, points, 0, inPicture, 0, null, 0, corners, 0, corners.size, paint)
