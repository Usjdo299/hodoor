package com.hodoor.school.ml

import android.content.Context
import android.graphics.*
import androidx.camera.core.ImageProxy
import org.tensorflow.lite.Interpreter
import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.*

/**
 * Fully on-device face pipeline:
 *  - BlazeFace short-range TFLite (128x128) for detection
 *  - MobileFaceNet TFLite (112x112 -> 192 floats) for identity embeddings
 * No Google Play Services required.
 */
class FaceEngine(context: Context) {

    data class Face(
        val box: RectF,        // in source-bitmap pixels
        val eyeA: PointF,      // keypoint 0
        val eyeB: PointF,      // keypoint 1
        val score: Float
    )

    data class Match(val personId: Long, val similarity: Float)

    private val detector: Interpreter
    private val embedder: Interpreter
    private val anchors: FloatArray // 896 * 2 (cx, cy normalized)
    private var detBoxIndex = 0
    private var detScoreIndex = 1
    private var embSize = 192

    init {
        val opts = Interpreter.Options().apply { setNumThreads(4) }
        detector = Interpreter(loadModel(context, "face_detection_short_range.tflite"), opts)
        embedder = Interpreter(loadModel(context, "mobilefacenet.tflite"), opts)
        anchors = generateAnchors()
        // map detector outputs by shape: boxes end with 16, scores end with 1
        for (i in 0 until detector.outputTensorCount) {
            val shape = detector.getOutputTensor(i).shape()
            if (shape.isNotEmpty() && shape.last() == 16) detBoxIndex = i
            if (shape.isNotEmpty() && shape.last() == 1) detScoreIndex = i
        }
        val es = embedder.getOutputTensor(0).shape()
        if (es.isNotEmpty()) embSize = es.last()
    }

    private fun loadModel(context: Context, name: String): ByteBuffer {
        return try {
            context.assets.openFd(name).use { afd ->
                FileInputStream(afd.fileDescriptor).channel.use { ch ->
                    ch.map(FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.declaredLength)
                }
            }
        } catch (e: Exception) {
            // asset compressed or fd unavailable: copy into a direct buffer
            val bytes = context.assets.open(name).use { it.readBytes() }
            ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).apply {
                put(bytes); rewind()
            }
        }
    }

    // ---------- detection ----------

    private fun generateAnchors(): FloatArray {
        val strides = intArrayOf(8, 16, 16, 16)
        val input = 128
        val out = ArrayList<Float>()
        var layer = 0
        while (layer < 4) {
            var lastSame = layer
            while (lastSame < 4 && strides[lastSame] == strides[layer]) lastSame++
            val stride = strides[layer]
            val fm = input / stride
            val perCell = if (layer == 0) 2 else 2 * (lastSame - layer)
            for (y in 0 until fm) {
                for (x in 0 until fm) {
                    repeat(perCell) {
                        out.add((x + 0.5f) * stride / input)
                        out.add((y + 0.5f) * stride / input)
                    }
                }
            }
            layer = lastSame
        }
        return out.toFloatArray()
    }

    /** Detect faces in a bitmap of any size. Coordinates returned in bitmap pixels. */
    fun detect(src: Bitmap): List<Face> {
        // center-crop to square, then scale to 128
        val size = min(src.width, src.height)
        val ox = (src.width - size) / 2
        val oy = (src.height - size) / 2
        val sq = Bitmap.createBitmap(src, ox, oy, size, size)
        val input = Bitmap.createScaledBitmap(sq, 128, 128, true)
        if (sq != input) sq.recycle()

        val buf = ByteBuffer.allocateDirect(1 * 128 * 128 * 3 * 4).order(ByteOrder.nativeOrder())
        val pixels = IntArray(128 * 128)
        input.getPixels(pixels, 0, 128, 0, 0, 128, 128)
        input.recycle()
        for (p in pixels) {
            buf.putFloat((((p shr 16) and 0xFF) - 127.5f) / 127.5f)
            buf.putFloat((((p shr 8) and 0xFF) - 127.5f) / 127.5f)
            buf.putFloat(((p and 0xFF) - 127.5f) / 127.5f)
        }
        buf.rewind()

        val boxes = Array(1) { Array(896) { FloatArray(16) } }
        val scores = Array(1) { Array(896) { FloatArray(1) } }
        val outputs = mapOf(detBoxIndex to boxes, detScoreIndex to scores)
        detector.runForMultipleInputsOutputs(arrayOf(buf), outputs)

        // decode + greedy NMS
        data class Cand(val r: RectF, val ea: PointF, val eb: PointF, val s: Float)
        val cands = ArrayList<Cand>()
        for (i in 0 until 896) {
            val raw = boxes[0][i]
            val s = 1f / (1f + exp(-scores[0][i][0]))
            if (s < 0.6f) continue
            val ax = anchors[i * 2]; val ay = anchors[i * 2 + 1]
            val cx = raw[0] / 128f + ax
            val cy = raw[1] / 128f + ay
            val w = raw[2] / 128f
            val h = raw[3] / 128f
            val r = RectF(
                ((cx - w / 2) * size + ox).coerceIn(0f, src.width.toFloat()),
                ((cy - h / 2) * size + oy).coerceIn(0f, src.height.toFloat()),
                ((cx + w / 2) * size + ox).coerceIn(0f, src.width.toFloat()),
                ((cy + h / 2) * size + oy).coerceIn(0f, src.height.toFloat())
            )
            val ea = PointF((raw[4] / 128f + ax) * size + ox, (raw[5] / 128f + ay) * size + oy)
            val eb = PointF((raw[6] / 128f + ax) * size + ox, (raw[7] / 128f + ay) * size + oy)
            if (r.width() > 20 && r.height() > 20) cands.add(Cand(r, ea, eb, s))
        }
        cands.sortByDescending { it.s }
        val kept = ArrayList<Cand>()
        for (c in cands) {
            var ok = true
            for (k in kept) if (iou(c.r, k.r) > 0.3f) { ok = false; break }
            if (ok) kept.add(c)
            if (kept.size >= 5) break
        }
        return kept.map { Face(it.r, it.ea, it.eb, it.s) }
    }

    private fun iou(a: RectF, b: RectF): Float {
        val l = max(a.left, b.left); val t = max(a.top, b.top)
        val r = min(a.right, b.right); val bo = min(a.bottom, b.bottom)
        if (r <= l || bo <= t) return 0f
        val inter = (r - l) * (bo - t)
        return inter / (a.width() * a.height() + b.width() * b.height() - inter)
    }

    // ---------- embedding ----------

    /** Deskew by eye line and crop the face with margin; returns null when unusable. */
    fun alignAndCrop(src: Bitmap, face: Face): Bitmap? {
        return try {
            val dx = face.eyeB.x - face.eyeA.x
            val dy = face.eyeB.y - face.eyeA.y
            val angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
            val m = Matrix()
            m.postRotate(-angle, (face.eyeA.x + face.eyeB.x) / 2, (face.eyeA.y + face.eyeB.y) / 2)
            val rot = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
            val rc = RectF(face.box)
            m.mapRect(rc)
            val margin = rc.width() * 0.28f
            rc.inset(-margin, -margin)
            rc.left = rc.left.coerceIn(0f, rot.width - 8f)
            rc.top = rc.top.coerceIn(0f, rot.height - 8f)
            rc.right = rc.right.coerceIn(rc.left + 8f, rot.width.toFloat())
            rc.bottom = rc.bottom.coerceIn(rc.top + 8f, rot.height.toFloat())
            val crop = Bitmap.createBitmap(rot, rc.left.toInt(), rc.top.toInt(),
                (rc.right - rc.left).toInt(), (rc.bottom - rc.top).toInt())
            val out = Bitmap.createScaledBitmap(crop, 112, 112, true)
            if (crop != out) crop.recycle()
            if (rot != src && rot != crop) rot.recycle()
            out
        } catch (e: Exception) {
            null
        }
    }

    /** 192-float L2-normalized embedding of an aligned 112x112 face crop. */
    fun embed(face112: Bitmap): FloatArray {
        val scaled = if (face112.width != 112 || face112.height != 112)
            Bitmap.createScaledBitmap(face112, 112, 112, true) else face112
        val buf = ByteBuffer.allocateDirect(1 * 112 * 112 * 3 * 4).order(ByteOrder.nativeOrder())
        val pixels = IntArray(112 * 112)
        scaled.getPixels(pixels, 0, 112, 0, 0, 112, 112)
        for (p in pixels) {
            buf.putFloat((((p shr 16) and 0xFF) - 127.5f) / 127.5f)
            buf.putFloat((((p shr 8) and 0xFF) - 127.5f) / 127.5f)
            buf.putFloat(((p and 0xFF) - 127.5f) / 127.5f)
        }
        buf.rewind()
        val out = Array(1) { FloatArray(embSize) }
        embedder.run(buf, out)
        return normalize(out[0])
    }

    fun normalize(v: FloatArray): FloatArray {
        var n = 0f
        for (x in v) n += x * x
        n = sqrt(n)
        if (n <= 0f) return v
        return FloatArray(v.size) { v[it] / n }
    }

    fun average(embs: List<FloatArray>): FloatArray {
        val size = embs.firstOrNull()?.size ?: return FloatArray(0)
        val out = FloatArray(size)
        for (e in embs) for (i in 0 until size) out[i] += e[i]
        for (i in 0 until size) out[i] /= embs.size
        return normalize(out)
    }

    fun cosine(a: FloatArray, b: FloatArray): Float {
        var s = 0f
        for (i in a.indices) s += a[i] * b[i]
        return s
    }

    // ---------- enrollment quality ----------

    data class Quality(val ok: Boolean, val reason: String?)

    /** Gate for enrollment captures: size, centering, brightness, sharpness. */
    fun enrollQuality(src: Bitmap, face: Face): Quality {
        if (face.score < 0.75f) return Quality(false, null)
        val w = face.box.width()
        if (w < src.width * 0.24f) return Quality(false, "اقترب أكثر من الكاميرا")
        if (w > src.width * 0.95f) return Quality(false, "ابتعد قليلاً عن الكاميرا")
        val cx = face.box.centerX() / src.width
        val cy = face.box.centerY() / src.height
        if (cx < 0.28f || cx > 0.72f || cy < 0.28f || cy > 0.72f)
            return Quality(false, "ضع وجهك في منتصف الإطار")
        val left = face.box.left.toInt().coerceIn(0, src.width - 2)
        val top = face.box.top.toInt().coerceIn(0, src.height - 2)
        val cw = face.box.width().toInt().coerceAtMost(src.width - left)
        val ch = face.box.height().toInt().coerceAtMost(src.height - top)
        if (cw < 16 || ch < 16) return Quality(false, null)
        val crop = Bitmap.createBitmap(src, left, top, cw, ch)
        val small = Bitmap.createScaledBitmap(crop, 64, 64, false)
        if (small != crop) crop.recycle()
        val px = IntArray(64 * 64)
        small.getPixels(px, 0, 64, 0, 0, 64, 64)
        small.recycle()
        val lum = DoubleArray(64 * 64)
        var sum = 0.0
        for (i in px.indices) {
            val pxv = px[i]
            lum[i] = 0.299 * ((pxv shr 16) and 0xFF) + 0.587 * ((pxv shr 8) and 0xFF) + 0.114 * (pxv and 0xFF)
            sum += lum[i]
        }
        val mean = sum / px.size
        if (mean < 55) return Quality(false, "الإضاءة ضعيفة، انتقل إلى مكان أوضح")
        if (mean > 218) return Quality(false, "الإضاءة قوية جداً على الوجه")
        var s1 = 0.0; var s2 = 0.0
        for (y in 1 until 63) for (x in 1 until 63) {
            val i = y * 64 + x
            val lap = -4 * lum[i] + lum[i - 1] + lum[i + 1] + lum[i - 64] + lum[i + 64]
            s1 += lap; s2 += lap * lap
        }
        val n = 62.0 * 62.0
        val varLap = s2 / n - (s1 / n) * (s1 / n)
        if (varLap < 40) return Quality(false, "الصورة غير واضحة، ثبّت الهاتف ووجهك")
        return Quality(true, null)
    }

    /** Top two candidates regardless of threshold (for voting and ambiguity handling). */
    fun topTwo(emb: FloatArray, enrolled: List<Pair<Long, FloatArray>>): Pair<Match?, Match?> {
        var best: Match? = null
        var second: Match? = null
        for ((id, e) in enrolled) {
            val sc = cosine(emb, e)
            if (best == null || sc > best!!.similarity) {
                second = best
                best = Match(id, sc)
            } else if (second == null || sc > second!!.similarity) {
                second = Match(id, sc)
            }
        }
        return best to second
    }

    /** Match requiring the best score to clear the threshold AND beat the runner-up by margin. */
    fun matchWithMargin(emb: FloatArray, enrolled: List<Pair<Long, FloatArray>>, threshold: Float, margin: Float): Match? {
        var best: Match? = null
        var second = -1f
        for ((id, e) in enrolled) {
            val sc = cosine(emb, e)
            if (best == null || sc > best!!.similarity) {
                second = best?.similarity ?: -1f
                best = Match(id, sc)
            } else if (sc > second) {
                second = sc
            }
        }
        val b = best ?: return null
        if (b.similarity < threshold) return null
        if (second > 0f && b.similarity - second < margin) return null
        return b
    }

    fun match(emb: FloatArray, enrolled: List<Pair<Long, FloatArray>>, threshold: Float): Match? {
        var best: Match? = null
        for ((id, e) in enrolled) {
            val s = cosine(emb, e)
            if (s >= threshold && (best == null || s > best!!.similarity)) best = Match(id, s)
        }
        return best
    }

    // ---------- serialization ----------

    fun toBytes(emb: FloatArray): ByteArray {
        val b = ByteBuffer.allocate(emb.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (x in emb) b.putFloat(x)
        return b.array()
    }

    fun fromBytes(bytes: ByteArray): FloatArray {
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return FloatArray(bytes.size / 4) { b.float }
    }

    // ---------- camera frame ----------

    fun frameToBitmap(image: ImageProxy): Bitmap {
        val y = image.planes[0].buffer
        val u = image.planes[1].buffer
        val v = image.planes[2].buffer
        val ySize = y.remaining(); val uSize = u.remaining(); val vSize = v.remaining()
        val nv21 = ByteArray(ySize + uSize + vSize)
        y.get(nv21, 0, ySize)
        v.get(nv21, ySize, vSize)
        u.get(nv21, ySize + vSize, uSize)
        val yuv = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
        val out = ByteArrayOutputStream()
        yuv.compressToJpeg(Rect(0, 0, image.width, image.height), 80, out)
        var bmp = BitmapFactory.decodeByteArray(out.toByteArray(), 0, out.size())
        val rot = image.imageInfo.rotationDegrees
        if (rot != 0) {
            val m = Matrix(); m.postRotate(rot.toFloat())
            val r = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            if (r != bmp) { bmp.recycle(); bmp = r }
        }
        return bmp
    }
}
