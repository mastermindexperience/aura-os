package com.auraos.customizer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.util.Xml
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.IdentityHashMap
import java.util.Locale
import java.util.Random
import java.util.zip.ZipInputStream
import android.os.PowerManager
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class TendiesState { SLEEP, LOCKED, UNLOCK }

data class TendiesPackInfo(
    val id: String,
    val name: String,
    val dir: File,
    val isBuiltIn: Boolean
)

data class CaKeyframeAnim(
    val keyPath: String,
    val duration: Float,
    val speed: Float,
    val keyTimes: FloatArray,
    val values: FloatArray
) {
    fun sample(timeSec: Float): Float {
        if (values.isEmpty()) return 0f
        if (values.size == 1 || duration <= 0f) return values[0]
        val effDur = (duration / max(0.001f, speed))
        val phase = ((timeSec % effDur) / effDur).coerceIn(0f, 1f)
        if (keyTimes.size != values.size || keyTimes.isEmpty()) {
            val idx = (phase * (values.size - 1)).toInt().coerceIn(0, values.size - 2)
            val localT = (phase * (values.size - 1)) - idx
            return values[idx] + (values[idx + 1] - values[idx]) * localT
        }
        if (phase <= keyTimes[0]) return values[0]
        for (i in 0 until keyTimes.size - 1) {
            val t0 = keyTimes[i]
            val t1 = keyTimes[i + 1]
            if (phase <= t1) {
                val span = max(0.0001f, t1 - t0)
                val u = ((phase - t0) / span).coerceIn(0f, 1f)
                // Smooth cubic ease
                val s = u * u * (3f - 2f * u)
                return values[i] + (values[i + 1] - values[i]) * s
            }
        }
        return values.last()
    }
}

data class CaEmitterCellDef(
    val assetSrc: String,
    val birthRate: Float,
    val lifetime: Float,
    val velocity: Float,
    val velocityRange: Float,
    val emissionLongitude: Float,
    val emissionRange: Float,
    val yAcceleration: Float,
    val scale: Float,
    val scaleRange: Float,
    val scaleSpeed: Float,
    val spin: Float,
    val spinRange: Float,
    val rotation: Float,
    val rotationRange: Float,
    val contentsScale: Float
)

data class CaEmitterLayerDef(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val speed: Float,
    val rotationDeg: Float,
    val scaleX: Float,
    val scaleY: Float,
    val cells: List<CaEmitterCellDef>
)

data class CaLayerNode(
    val id: String,
    val name: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val anchorX: Float,
    val anchorY: Float,
    val scaleX: Float,
    val scaleY: Float,
    val rotationDeg: Float,
    val opacity: Float,
    val zPosition: Float,
    val hidden: Boolean,
    val assetSrc: String?,
    val multiplyOpacity: Float,
    val animations: List<CaKeyframeAnim>,
    val emitters: List<CaEmitterLayerDef>,
    val sublayers: List<CaLayerNode>
)

data class StateValues(
    var transX: Float = 0f,
    var transY: Float = 0f,
    var scale: Float = 1f
)

data class TendiesScene(
    val packName: String,
    val bgDir: File?,
    val bgAsset: String?,
    val bgMultiplyOpacity: Float,
    val floatingDir: File?,
    val floatingRoot: CaLayerNode?,
    val containerWidth: Float,
    val containerHeight: Float,
    val targetLayerId: String,
    val sleepState: StateValues,
    val lockedState: StateValues,
    val unlockState: StateValues
)

object TendiesRepository {
    private const val PREFS = "auraos_tendies_prefs"
    private const val KEY_ACTIVE_ID = "active_pack_id"
    const val BUILTIN_ID = "minecraft"

    fun getRootDir(context: Context): File = File(context.filesDir, "tendies").apply { mkdirs() }

    fun getActivePackId(context: Context): String {
        ensureBuiltIn(context)
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = sp.getString(KEY_ACTIVE_ID, BUILTIN_ID) ?: BUILTIN_ID
        val dir = File(getRootDir(context), saved)
        return if (dir.exists()) saved else BUILTIN_ID
    }

    fun setActivePackId(context: Context, id: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTIVE_ID, id)
            .apply()
    }

    fun ensureBuiltIn(context: Context) {
        val dir = File(getRootDir(context), BUILTIN_ID)
        val marker = File(dir, ".ok")
        if (marker.exists()) return
        try {
            context.assets.open("wallpapers/minecraft.tendies").use { input ->
                unzipPack(input, dir, "Minecraft 3D (iOS Poster)")
            }
        } catch (_: Exception) {}
    }

    fun importFromUri(context: Context, uri: Uri, displayName: String?): TendiesPackInfo? {
        val rawName = displayName?.substringBeforeLast('.')?.trim().orEmpty()
            .ifEmpty { "Tendies_${System.currentTimeMillis() % 10000}" }
        val slug = rawName.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_-]+"), "_")
            .trim('_')
            .ifEmpty { "pack_${System.currentTimeMillis() % 10000}" }
        val uniqueId = if (slug == BUILTIN_ID) "${slug}_custom" else slug
        val dir = File(getRootDir(context), uniqueId)
        context.contentResolver.openInputStream(uri)?.use { input ->
            if (!unzipPack(input, dir, rawName)) return null
        } ?: return null
        setActivePackId(context, uniqueId)
        return TendiesPackInfo(uniqueId, rawName, dir, false)
    }

    fun listPacks(context: Context): List<TendiesPackInfo> {
        ensureBuiltIn(context)
        val root = getRootDir(context)
        val out = mutableListOf<TendiesPackInfo>()
        root.listFiles()?.sortedBy { it.name }?.forEach { dir ->
            if (dir.isDirectory && File(dir, ".ok").exists()) {
                val metaFile = File(dir, "meta.json")
                val name = try {
                    if (metaFile.exists()) JSONObject(metaFile.readText()).optString("name", dir.name) else dir.name
                } catch (_: Exception) {
                    dir.name
                }
                out.add(TendiesPackInfo(dir.name, name, dir, dir.name == BUILTIN_ID))
            }
        }
        return out
    }

    fun listPacksJson(context: Context): String {
        val active = getActivePackId(context)
        val arr = JSONArray()
        for (p in listPacks(context)) {
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("active", p.id == active)
                put("builtIn", p.isBuiltIn)
            })
        }
        return arr.toString()
    }

    fun loadActiveScene(context: Context): TendiesScene? {
        ensureBuiltIn(context)
        val id = getActivePackId(context)
        val dir = File(getRootDir(context), id)
        if (!dir.exists()) return null
        val name = try {
            val mf = File(dir, "meta.json")
            if (mf.exists()) JSONObject(mf.readText()).optString("name", id) else id
        } catch (_: Exception) {
            id
        }
        return TendiesParser.parsePack(dir, name)
    }

    private fun unzipPack(input: InputStream, targetDir: File, packName: String): Boolean {
        if (targetDir.exists()) targetDir.deleteRecursively()
        targetDir.mkdirs()
        val canonicalRoot = targetDir.canonicalPath + File.separator
        var fileCount = 0
        ZipInputStream(input.buffered()).use { zis ->
            var entry = zis.nextEntry
            val buf = ByteArray(16 * 1024)
            while (entry != null) {
                val name = entry.name.replace('\\', '/')
                if (!entry.isDirectory && !name.contains("__MACOSX") && !name.endsWith(".DS_Store")) {
                    val outFile = File(targetDir, name)
                    if (outFile.canonicalPath.startsWith(canonicalRoot)) {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            while (true) {
                                val read = zis.read(buf)
                                if (read <= 0) break
                                fos.write(buf, 0, read)
                            }
                        }
                        fileCount++
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        if (fileCount == 0) {
            targetDir.deleteRecursively()
            return false
        }
        File(targetDir, "meta.json").writeText(JSONObject().apply {
            put("name", packName)
        }.toString())
        File(targetDir, ".ok").writeText("1")
        return true
    }
}

object TendiesParser {

    fun parsePack(packDir: File, packName: String): TendiesScene? {
        val caDirs = mutableListOf<File>()
        packDir.walkTopDown().forEach { f ->
            if (f.isDirectory && f.name.endsWith(".ca", ignoreCase = true) && File(f, "main.caml").exists()) {
                caDirs.add(f)
            }
        }
        if (caDirs.isEmpty()) return null

        val bgDir = caDirs.firstOrNull { it.name.contains("Background", ignoreCase = true) }
        val floatingDir = caDirs.firstOrNull { it.name.contains("Floating", ignoreCase = true) }
            ?: caDirs.firstOrNull { it != bgDir }
            ?: caDirs.first()

        var bgAsset: String? = null
        var bgMultiplyOpacity = 0.84f
        if (bgDir != null) {
            val bgParsed = parseCaml(File(bgDir, "main.caml"))
            val firstImg = findFirstImageLayer(bgParsed.root)
            bgAsset = firstImg?.assetSrc ?: findFallbackImageAsset(bgDir)
            if (firstImg != null) bgMultiplyOpacity = firstImg.multiplyOpacity
        }

        val floatParsed = parseCaml(File(floatingDir, "main.caml"))
        // Find primary design canvas size ("Overall Scale" or "Floating" or first sized container)
        val container = findContainerSize(floatParsed.root)
        val targetId = floatParsed.states["Unlock"]?.keys?.firstOrNull()
            ?: floatParsed.states["Locked"]?.keys?.firstOrNull()
            ?: "#1"

        fun extractState(prefix: String, defaultTransY: Float, defaultScale: Float): StateValues {
            val map = floatParsed.states.entries
                .firstOrNull { it.key.equals(prefix, ignoreCase = true) || it.key.startsWith(prefix, ignoreCase = true) }
                ?.value
            val sv = StateValues(0f, defaultTransY, defaultScale)
            if (map != null) {
                val props = map[targetId] ?: map.values.firstOrNull()
                if (props != null) {
                    sv.transX = props["transform.translation.x"] ?: 0f
                    sv.transY = props["transform.translation.y"] ?: defaultTransY
                    sv.scale = props["transform.scale.xy"] ?: defaultScale
                }
            }
            return sv
        }

        return TendiesScene(
            packName = packName,
            bgDir = bgDir,
            bgAsset = bgAsset,
            bgMultiplyOpacity = bgMultiplyOpacity,
            floatingDir = floatingDir,
            floatingRoot = floatParsed.root,
            containerWidth = container.first,
            containerHeight = container.second,
            targetLayerId = targetId,
            sleepState = extractState("Sleep", 1100f, 0.7f),
            lockedState = extractState("Locked", 0f, 1.0f),
            unlockState = extractState("Unlock", -600f, 1.7f)
        )
    }

    private fun findFallbackImageAsset(caDir: File): String? {
        val assets = File(caDir, "assets")
        val f = assets.listFiles()?.firstOrNull {
            val n = it.name.lowercase(Locale.US)
            n.endsWith(".webp") || n.endsWith(".png") || n.endsWith(".jpg")
        }
        return if (f != null) "assets/${f.name}" else null
    }

    private fun findFirstImageLayer(node: CaLayerNode?): CaLayerNode? {
        if (node == null) return null
        if (!node.assetSrc.isNullOrBlank()) return node
        for (c in node.sublayers) {
            val found = findFirstImageLayer(c)
            if (found != null) return found
        }
        return null
    }

    private fun findContainerSize(root: CaLayerNode?): Pair<Float, Float> {
        if (root == null) return 390f to 844f
        fun search(n: CaLayerNode): CaLayerNode? {
            if (n.name.contains("Overall Scale", ignoreCase = true) && n.width > 100f && n.height > 100f) return n
            for (c in n.sublayers) {
                search(c)?.let { return it }
            }
            return null
        }
        val overall = search(root)
        if (overall != null) return overall.width to overall.height
        val firstChild = root.sublayers.firstOrNull { it.width > 100f && it.height > 200f }
        if (firstChild != null) return firstChild.width to firstChild.height
        return 390f to 844f
    }

    private class ParsedCaml(
        val root: CaLayerNode?,
        val states: Map<String, Map<String, Map<String, Float>>>
    )

    private fun parseCaml(file: File): ParsedCaml {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        FileInputStream(file).use { fis ->
            parser.setInput(fis, "UTF-8")
            var event = parser.eventType
            var rootLayer: CaLayerNode? = null
            val states = LinkedHashMap<String, MutableMap<String, MutableMap<String, Float>>>()
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    when (parser.name) {
                        "CALayer" -> {
                            if (rootLayer == null) {
                                rootLayer = readLayer(parser, states)
                            }
                        }
                        "LKState" -> readState(parser, states)
                    }
                }
                event = parser.next()
            }
            return ParsedCaml(rootLayer, states)
        }
    }

    private fun readLayer(
        parser: XmlPullParser,
        states: MutableMap<String, MutableMap<String, MutableMap<String, Float>>>
    ): CaLayerNode {
        val id = parser.getAttributeValue(null, "id").orEmpty()
        val name = parser.getAttributeValue(null, "name").orEmpty()
        val bounds = parseFloats(parser.getAttributeValue(null, "bounds"))
        val pos = parseFloats(parser.getAttributeValue(null, "position"))
        val anchor = parseFloats(parser.getAttributeValue(null, "anchorPoint"))
        val transformStr = parser.getAttributeValue(null, "transform").orEmpty()
        val (sx, sy) = parseTransformScale(transformStr)
        val rot = parseTransformRotateDeg(transformStr)
        val opacity = parser.getAttributeValue(null, "opacity")?.toFloatOrNull() ?: 1f
        val zPos = parser.getAttributeValue(null, "zPosition")?.toFloatOrNull() ?: 0f
        val hidden = parser.getAttributeValue(null, "hidden") == "1"

        var assetSrc: String? = null
        var multOpacity = 1f
        val anims = mutableListOf<CaKeyframeAnim>()
        val emitters = mutableListOf<CaEmitterLayerDef>()
        val sublayers = mutableListOf<CaLayerNode>()

        val depth = parser.depth
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == depth)) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "contents" -> {
                        val src = parser.getAttributeValue(null, "src")
                        if (!src.isNullOrBlank()) assetSrc = src
                        skipElement(parser)
                    }
                    "contentsMultiplyColor" -> {
                        multOpacity = parser.getAttributeValue(null, "opacity")?.toFloatOrNull() ?: 1f
                        skipElement(parser)
                    }
                    "animation" -> anims.add(readAnimation(parser))
                    "CAEmitterLayer" -> emitters.add(readEmitterLayer(parser))
                    "CALayer" -> sublayers.add(readLayer(parser, states))
                    "LKState" -> readState(parser, states)
                }
            }
            event = parser.next()
        }

        return CaLayerNode(
            id = id,
            name = name,
            x = pos.getOrElse(0) { 0f },
            y = pos.getOrElse(1) { 0f },
            width = bounds.getOrElse(2) { 0f },
            height = bounds.getOrElse(3) { 0f },
            anchorX = anchor.getOrElse(0) { 0.5f },
            anchorY = anchor.getOrElse(1) { 0.5f },
            scaleX = sx,
            scaleY = sy,
            rotationDeg = rot,
            opacity = opacity,
            zPosition = zPos,
            hidden = hidden,
            assetSrc = assetSrc,
            multiplyOpacity = multOpacity,
            animations = anims,
            emitters = emitters,
            sublayers = sublayers
        )
    }

    private fun readAnimation(parser: XmlPullParser): CaKeyframeAnim {
        val keyPath = parser.getAttributeValue(null, "keyPath").orEmpty()
        val duration = parser.getAttributeValue(null, "duration")?.toFloatOrNull() ?: 1f
        val speed = parser.getAttributeValue(null, "speed")?.toFloatOrNull() ?: 1f
        val keyTimes = mutableListOf<Float>()
        val values = mutableListOf<Float>()
        var section = ""

        val depth = parser.depth
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == depth)) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "keyTimes" -> section = "times"
                    "values" -> section = "values"
                    "integer", "real" -> {
                        val v = parser.getAttributeValue(null, "value")?.toFloatOrNull()
                        if (v != null) {
                            if (section == "times") keyTimes.add(v) else if (section == "values") values.add(v)
                        }
                    }
                }
            } else if (event == XmlPullParser.END_TAG && (parser.name == "keyTimes" || parser.name == "values")) {
                section = ""
            }
            event = parser.next()
        }
        return CaKeyframeAnim(keyPath, duration, speed, keyTimes.toFloatArray(), values.toFloatArray())
    }

    private fun readEmitterLayer(parser: XmlPullParser): CaEmitterLayerDef {
        val pos = parseFloats(parser.getAttributeValue(null, "position"))
        val size = parseFloats(parser.getAttributeValue(null, "emitterSize"))
        val speed = parser.getAttributeValue(null, "speed")?.toFloatOrNull() ?: 1f
        val tr = parser.getAttributeValue(null, "transform").orEmpty()
        val (sx, sy) = parseTransformScale(tr)
        val rot = parseTransformRotateDeg(tr)
        val cells = mutableListOf<CaEmitterCellDef>()

        val depth = parser.depth
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == depth)) {
            if (event == XmlPullParser.START_TAG && parser.name == "CAEmitterCell") {
                cells.add(readEmitterCell(parser))
            }
            event = parser.next()
        }
        return CaEmitterLayerDef(
            x = pos.getOrElse(0) { 0f },
            y = pos.getOrElse(1) { 0f },
            width = size.getOrElse(0) { 100f },
            height = size.getOrElse(1) { 100f },
            speed = speed,
            rotationDeg = rot,
            scaleX = sx,
            scaleY = sy,
            cells = cells
        )
    }

    private fun readEmitterCell(parser: XmlPullParser): CaEmitterCellDef {
        val birthRate = parser.getAttributeValue(null, "birthRate")?.toFloatOrNull() ?: 1f
        val lifetime = parser.getAttributeValue(null, "lifetime")?.toFloatOrNull() ?: 10f
        val velocity = parser.getAttributeValue(null, "velocity")?.toFloatOrNull() ?: 100f
        val velocityRange = parser.getAttributeValue(null, "velocityRange")?.toFloatOrNull() ?: 0f
        val emissionLong = parser.getAttributeValue(null, "emissionLongitude")?.toFloatOrNull() ?: 0f
        val emissionRange = parser.getAttributeValue(null, "emissionRange")?.toFloatOrNull() ?: 1f
        val yAcc = parser.getAttributeValue(null, "yAcceleration")?.toFloatOrNull() ?: 0f
        val scale = parser.getAttributeValue(null, "scale")?.toFloatOrNull() ?: 1f
        val scaleRange = parser.getAttributeValue(null, "scaleRange")?.toFloatOrNull() ?: 0f
        val scaleSpeed = parser.getAttributeValue(null, "scaleSpeed")?.toFloatOrNull() ?: 0f
        val spin = parser.getAttributeValue(null, "spin")?.toFloatOrNull() ?: 0f
        val spinRange = parser.getAttributeValue(null, "spinRange")?.toFloatOrNull() ?: 0f
        val rotation = parser.getAttributeValue(null, "rotation")?.toFloatOrNull() ?: 0f
        val rotationRange = parser.getAttributeValue(null, "rotationRange")?.toFloatOrNull() ?: 0f
        val contentsScale = parser.getAttributeValue(null, "contentsScale")?.toFloatOrNull() ?: 1f
        var assetSrc = ""

        val depth = parser.depth
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == depth)) {
            if (event == XmlPullParser.START_TAG && parser.name == "contents") {
                assetSrc = parser.getAttributeValue(null, "src").orEmpty()
                skipElement(parser)
            }
            event = parser.next()
        }
        return CaEmitterCellDef(
            assetSrc = assetSrc,
            birthRate = birthRate,
            lifetime = lifetime,
            velocity = velocity,
            velocityRange = velocityRange,
            emissionLongitude = emissionLong,
            emissionRange = emissionRange,
            yAcceleration = yAcc,
            scale = scale,
            scaleRange = scaleRange,
            scaleSpeed = scaleSpeed,
            spin = spin,
            spinRange = spinRange,
            rotation = rotation,
            rotationRange = rotationRange,
            contentsScale = contentsScale
        )
    }

    private fun readState(
        parser: XmlPullParser,
        states: MutableMap<String, MutableMap<String, MutableMap<String, Float>>>
    ) {
        val stateName = parser.getAttributeValue(null, "name").orEmpty()
        val stateMap = states.getOrPut(stateName) { LinkedHashMap() }
        val depth = parser.depth
        var event = parser.next()
        var currentTarget = ""
        var currentKey = ""
        while (!(event == XmlPullParser.END_TAG && parser.depth == depth)) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "LKStateSetValue" -> {
                        currentTarget = parser.getAttributeValue(null, "targetId").orEmpty()
                        currentKey = parser.getAttributeValue(null, "keyPath").orEmpty()
                    }
                    "value" -> {
                        val v = parser.getAttributeValue(null, "value")?.toFloatOrNull()
                        if (v != null && currentTarget.isNotEmpty() && currentKey.isNotEmpty()) {
                            stateMap.getOrPut(currentTarget) { LinkedHashMap() }[currentKey] = v
                        }
                    }
                }
            }
            event = parser.next()
        }
    }

    private fun skipElement(parser: XmlPullParser) {
        val depth = parser.depth
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == depth)) {
            event = parser.next()
        }
    }

    private fun parseFloats(raw: String?): FloatArray {
        if (raw.isNullOrBlank()) return FloatArray(0)
        return raw.trim().split(Regex("\\s+")).mapNotNull { it.toFloatOrNull() }.toFloatArray()
    }

    private fun parseTransformScale(raw: String): Pair<Float, Float> {
        val m = Regex("scale\\(([^,)]+),\\s*([^,)]+)").find(raw)
        return if (m != null) {
            (m.groupValues[1].toFloatOrNull() ?: 1f) to (m.groupValues[2].toFloatOrNull() ?: 1f)
        } else 1f to 1f
    }

    private fun parseTransformRotateDeg(raw: String): Float {
        val m = Regex("rotate\\(([^d)]+)deg").find(raw)
        return m?.groupValues?.get(1)?.toFloatOrNull() ?: 0f
    }
}

class TendiesSceneRenderer(private val context: Context, val scene: TendiesScene) {

    private class Particle(
        val cell: CaEmitterCellDef,
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var rotDeg: Float,
        var spinDegPerSec: Float,
        var scale: Float,
        var age: Float,
        val maxLife: Float
    )

    private val bitmaps = HashMap<String, Bitmap>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bgPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val drawMatrix = Matrix()
    private val rng = Random()
    private val particles = ArrayList<Particle>(32)
    private var emitterSpawnAccum = 0f

    // Continuous state progress: 0 = SLEEP, 1 = LOCKED, 2 = UNLOCK
    private var currentProgress = 1f
    private var targetProgress = 1f
    private var velocity = 0f
    private var isScrubbing = false
    private var animTimeSec = 0f
    private var enableParticlesNow = true
    private var lastPrefsCheckMs = 0L
    private val powerMgr by lazy { context.getSystemService(Context.POWER_SERVICE) as PowerManager }
    private val cachedEmitters: List<CaEmitterLayerDef>
    private val sortedSublayersCache = IdentityHashMap<CaLayerNode, List<CaLayerNode>>()
    private val hasKeyframes: Boolean

    init {
        val emitters = ArrayList<CaEmitterLayerDef>()
        var anyAnim = false
        fun indexNode(n: CaLayerNode) {
            if (n.hidden || n.opacity <= 0.005f) return
            if (n.animations.isNotEmpty()) anyAnim = true
            if (n.emitters.isNotEmpty()) emitters.addAll(n.emitters)
            if (n.sublayers.size > 1) {
                sortedSublayersCache[n] = n.sublayers.sortedBy { it.zPosition }
            }
            n.sublayers.forEach { indexNode(it) }
        }
        scene.floatingRoot?.let { indexNode(it) }
        cachedEmitters = emitters
        hasKeyframes = anyAnim
        refreshPrefs()
        preloadBitmaps()
    }

    fun refreshPrefs() {
        lastPrefsCheckMs = System.currentTimeMillis()
        val powerSave = try { powerMgr.isPowerSaveMode } catch (_: Exception) { false }
        enableParticlesNow = !powerSave && WidgetPrefs.load(context).tendiesParticles
        if (!enableParticlesNow) particles.clear()
    }

    fun isTransitioning(): Boolean =
        isScrubbing || currentProgress != targetProgress || velocity != 0f

    fun needsContinuousRedraw(): Boolean =
        isTransitioning() || hasKeyframes || (enableParticlesNow && cachedEmitters.isNotEmpty())

    private fun preloadBitmaps() {
        val bgDir = scene.bgDir
        if (bgDir != null && !scene.bgAsset.isNullOrBlank()) {
            loadBitmap(bgDir, scene.bgAsset, 1920)?.let { bitmaps["bg:${scene.bgAsset}"] = it }
        }
        val flDir = scene.floatingDir ?: return
        fun walk(node: CaLayerNode) {
            if (!node.assetSrc.isNullOrBlank()) {
                loadBitmap(flDir, node.assetSrc, 1024)?.let { bitmaps["fl:${node.assetSrc}"] = it }
            }
            for (em in node.emitters) {
                for (c in em.cells) {
                    if (c.assetSrc.isNotBlank() && !bitmaps.containsKey("fl:${c.assetSrc}")) {
                        loadBitmap(flDir, c.assetSrc, 256)?.let { bitmaps["fl:${c.assetSrc}"] = it }
                    }
                }
            }
            node.sublayers.forEach { walk(it) }
        }
        scene.floatingRoot?.let { walk(it) }
    }

    private fun loadBitmap(caDir: File, relPath: String, maxDim: Int): Bitmap? {
        val file = File(caDir, relPath)
        if (!file.exists()) return null
        return try {
            val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, optsBounds)
            var sample = 1
            while ((optsBounds.outWidth / sample) > maxDim || (optsBounds.outHeight / sample) > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (_: Exception) {
            null
        }
    }

    fun setState(state: TendiesState, immediate: Boolean = false) {
        isScrubbing = false
        targetProgress = when (state) {
            TendiesState.SLEEP -> 0f
            TendiesState.LOCKED -> 1f
            TendiesState.UNLOCK -> 2f
        }
        if (immediate) {
            currentProgress = targetProgress
            velocity = 0f
        }
    }

    fun setScrubRatio(lockedToUnlockRatio: Float) {
        isScrubbing = true
        val clamped = lockedToUnlockRatio.coerceIn(0f, 1.08f)
        currentProgress = 1f + clamped
        targetProgress = currentProgress
        velocity = 0f
    }

    fun endScrub(commitUnlock: Boolean) {
        isScrubbing = false
        targetProgress = if (commitUnlock) 2f else 1f
    }

    fun step(dtSec: Float) {
        val dt = dtSec.coerceIn(0.001f, 0.05f)
        animTimeSec += dt

        if (!isScrubbing) {
            // Smooth spring towards targetProgress
            val stiffness = if (targetProgress > currentProgress) 140f else 110f
            val damping = 20f
            val force = (targetProgress - currentProgress) * stiffness - velocity * damping
            velocity += force * dt
            currentProgress += velocity * dt
            if (kotlin.math.abs(targetProgress - currentProgress) < 0.001f && kotlin.math.abs(velocity) < 0.01f) {
                currentProgress = targetProgress
                velocity = 0f
            }
        }

        // Step particles for emitters (respecting user toggle and battery saver)
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastPrefsCheckMs > 3000L) {
            refreshPrefs()
        }
        if (enableParticlesNow && cachedEmitters.isNotEmpty()) stepParticles(dt)
    }

    private fun stepParticles(dt: Float) {
        if (cachedEmitters.isEmpty()) return

        // Update existing particles
        val it = particles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.age += dt
            if (p.age >= p.maxLife || p.y > 1400f || p.y < -900f || p.x < -700f || p.x > 1100f) {
                it.remove()
                continue
            }
            p.vy += p.cell.yAcceleration * 0.45f * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.rotDeg += p.spinDegPerSec * dt
            p.scale = max(0.05f, p.scale + p.cell.scaleSpeed * dt * 0.1f)
        }

        // Spawn new particles up to safe cap (20) for low battery impact
        val maxParticles = 20
        if (particles.size < maxParticles) {
            val em = cachedEmitters[0]
            if (em.cells.isNotEmpty()) {
                val totalBirthRate = em.cells.sumOf { it.birthRate.toDouble() }.toFloat().coerceAtLeast(1f)
                val spawnPerSec = (totalBirthRate * em.speed * 0.48f).coerceIn(2f, 8f)
                emitterSpawnAccum += spawnPerSec * dt
                while (emitterSpawnAccum >= 1f && particles.size < maxParticles) {
                    emitterSpawnAccum -= 1f
                    val cell = pickWeightedCell(em.cells, totalBirthRate)
                    // Launch diagonally across the 390x844 scene from upper-right / right edge
                    val angle = (-2.45f + (rng.nextFloat() - 0.5f) * 1.15f)
                    val spd = (cell.velocity + (rng.nextFloat() - 0.5f) * cell.velocityRange) * 1.45f
                    val spawnX = 360f + (rng.nextFloat() - 0.5f) * 260f
                    val spawnY = -40f + rng.nextFloat() * 340f
                    particles.add(
                        Particle(
                            cell = cell,
                            x = spawnX,
                            y = spawnY,
                            vx = cos(angle.toDouble()).toFloat() * spd - 45f,
                            vy = sin(angle.toDouble()).toFloat() * spd * 0.4f + 40f,
                            rotDeg = rng.nextFloat() * 360f,
                            spinDegPerSec = ((cell.spin + (rng.nextFloat() - 0.5f) * cell.spinRange) * (180f / PI.toFloat())),
                            scale = (cell.scale + (rng.nextFloat() - 0.5f) * cell.scaleRange).coerceIn(0.45f, 1.35f),
                            age = 0f,
                            maxLife = min(14f, cell.lifetime)
                        )
                    )
                }
            }
        }
    }

    private fun pickWeightedCell(cells: List<CaEmitterCellDef>, totalWeight: Float): CaEmitterCellDef {
        var r = rng.nextFloat() * totalWeight
        for (c in cells) {
            r -= c.birthRate
            if (r <= 0f) return c
        }
        return cells.last()
    }

    fun draw(canvas: Canvas, viewWidth: Int, viewHeight: Int, xOffsetRatio: Float) {
        val w = viewWidth.toFloat()
        val h = viewHeight.toFloat()
        canvas.drawColor(Color.BLACK)

        // 1. Background image (CENTER_CROP + subtle parallax + brightness modulation)
        val bgBmp = scene.bgAsset?.let { bitmaps["bg:$it"] }
        if (bgBmp != null) {
            val scale = max(w / bgBmp.width.toFloat(), h / bgBmp.height.toFloat()) * 1.08f
            val dw = bgBmp.width * scale
            val dh = bgBmp.height * scale
            val parallaxX = (0.5f - xOffsetRatio) * (dw - w) * 0.65f
            val left = (w - dw) * 0.5f + parallaxX
            val top = (h - dh) * 0.5f
            drawMatrix.reset()
            drawMatrix.postScale(scale, scale)
            drawMatrix.postTranslate(left, top)
            // Darken slightly in Sleep, brighten slightly on Unlock
            val stateAlpha = when {
                currentProgress <= 1f -> 0.55f + 0.28f * currentProgress
                else -> 0.83f + 0.14f * (currentProgress - 1f).coerceIn(0f, 1f)
            }
            bgPaint.alpha = (255f * stateAlpha).toInt().coerceIn(80, 255)
            canvas.drawBitmap(bgBmp, drawMatrix, bgPaint)
        }

        // 2. Floating interactive scene (mapped from 390x844 iPhone space to phone screen)
        val root = scene.floatingRoot ?: return
        val sceneScale = min(w / scene.containerWidth, h / scene.containerHeight)
        val offsetX = (w - scene.containerWidth * sceneScale) * 0.5f + (0.5f - xOffsetRatio) * 32f
        val offsetY = (h - scene.containerHeight * sceneScale) * 0.5f

        canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.scale(sceneScale, sceneScale)

        // Compute interpolated state transform for targetLayerId (#1)
        val (stX, stY, stScale) = sampleStateTransform()
        drawFloatingSubtree(canvas, root, stX, stY, stScale, isInsideTarget = false)

        canvas.restore()
    }

    private fun sampleStateTransform(): Triple<Float, Float, Float> {
        val p = currentProgress
        return if (p <= 1f) {
            val t = p.coerceIn(0f, 1f)
            Triple(
                lerp(scene.sleepState.transX, scene.lockedState.transX, t),
                lerp(scene.sleepState.transY, scene.lockedState.transY, t),
                lerp(scene.sleepState.scale, scene.lockedState.scale, t)
            )
        } else {
            val t = (p - 1f).coerceIn(0f, 1.2f)
            Triple(
                lerp(scene.lockedState.transX, scene.unlockState.transX, t),
                lerp(scene.lockedState.transY, scene.unlockState.transY, t),
                lerp(scene.lockedState.scale, scene.unlockState.scale, t)
            )
        }
    }

    private fun drawFloatingSubtree(
        canvas: Canvas,
        node: CaLayerNode,
        stX: Float,
        stY: Float,
        stScale: Float,
        isInsideTarget: Boolean
    ) {
        if (node.hidden || node.opacity <= 0.005f) return

        // Root Layer (3176x3176) & Floating (414x736 * 3) are outer iPad/Mica wrappers; skip their giant wrapper transform and enter from "Overall Scale" (390x844)
        val isOuterWrapper = node.name == "Root Layer" || node.name == "Floating"
        if (isOuterWrapper) {
            for (child in node.sublayers) {
                drawFloatingSubtree(canvas, child, stX, stY, stScale, isInsideTarget)
            }
            return
        }

        val isTarget = node.id == scene.targetLayerId
        var curX = node.x
        var curY = node.y
        var curScaleX = node.scaleX
        var curScaleY = node.scaleY
        var curRot = node.rotationDeg

        for (anim in node.animations) {
            val v = anim.sample(animTimeSec)
            when (anim.keyPath) {
                "position.x" -> curX = v
                "position.y" -> curY = v
                "transform.rotation.z" -> curRot = v * (180f / PI.toFloat())
                "transform.scale.xy" -> { curScaleX = v; curScaleY = v }
            }
        }

        canvas.save()
        if (node.name.contains("Overall Scale", ignoreCase = true)) {
            // Already normalized to containerWidth x containerHeight
        } else {
            if (isTarget) {
                canvas.translate(curX + stX, curY + stY)
                canvas.scale(curScaleX * stScale, curScaleY * stScale)
            } else {
                canvas.translate(curX, curY)
                canvas.scale(curScaleX, curScaleY)
            }
            if (curRot != 0f) canvas.rotate(curRot)
            // Shift origin to layer's top-left from its anchor point
            canvas.translate(-node.width * node.anchorX, -node.height * node.anchorY)
        }

        // Draw emitters at this node level
        if (node.emitters.isNotEmpty()) {
            drawParticles(canvas)
        }

        // Draw this node's sprite if present
        if (!node.assetSrc.isNullOrBlank()) {
            val bmp = bitmaps["fl:${node.assetSrc}"]
            if (bmp != null && node.width > 0f && node.height > 0f) {
                paint.alpha = (255f * node.opacity).toInt().coerceIn(0, 255)
                drawMatrix.reset()
                drawMatrix.postScale(node.width / bmp.width.toFloat(), node.height / bmp.height.toFloat())
                canvas.drawBitmap(bmp, drawMatrix, paint)
            }
        }

        // Draw sublayers using pre-sorted cache (zero per-frame list allocation)
        val sortedChildren = sortedSublayersCache[node] ?: node.sublayers
        for (child in sortedChildren) {
            drawFloatingSubtree(canvas, child, stX, stY, stScale, isInsideTarget || isTarget)
        }

        canvas.restore()
    }

    private fun drawParticles(canvas: Canvas) {
        for (p in particles) {
            val bmp = bitmaps["fl:${p.cell.assetSrc}"] ?: continue
            val ptSize = (max(bmp.width, bmp.height).toFloat() / max(1f, p.cell.contentsScale)) * p.scale * 1.15f
            val baseScale = ptSize / max(1f, max(bmp.width, bmp.height).toFloat())
            val fadeIn = (p.age / 0.35f).coerceIn(0f, 1f)
            val fadeOut = ((p.maxLife - p.age) / 0.8f).coerceIn(0f, 1f)
            paint.alpha = (255f * min(fadeIn, fadeOut)).toInt().coerceIn(0, 255)

            drawMatrix.reset()
            drawMatrix.postTranslate(-bmp.width * 0.5f, -bmp.height * 0.5f)
            drawMatrix.postScale(baseScale, baseScale)
            drawMatrix.postRotate(p.rotDeg)
            drawMatrix.postTranslate(p.x, p.y)
            canvas.drawBitmap(bmp, drawMatrix, paint)
        }
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    fun release() {
        for (bmp in bitmaps.values) {
            if (!bmp.isRecycled) bmp.recycle()
        }
        bitmaps.clear()
        particles.clear()
    }
}
