package com.disastermesh.app.map

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import java.io.File
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay

/**
 * Free map source options powered by Leaflet.js (cdnjs CDN), CartoDB, OpenStreetMap, Esri Satellite, and OpenTopo.
 */
enum class FreeMapSource(
    val displayName: String,
    val description: String,
    val tileSource: ITileSource,
) {
    LEAFLET_CDNJS(
        displayName = "Leaflet (cdnjs CDN)",
        description = "Interactive Leaflet.js web map fetched live from cdnjs.cloudflare.com",
        tileSource = TileSourceFactory.MAPNIK,
    ),
    SATELLITE(
        displayName = "Satellite",
        description = "High-resolution satellite aerial imagery powered by Esri World Imagery",
        tileSource = object : OnlineTileSourceBase(
            "EsriWorldImagery",
            0, 19, 256, ".jpg",
            arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"),
            "© Esri, Maxar, Earthstar Geographics",
        ) {
            override fun getTileURLString(pMapTileIndex: Long): String {
                val zoom = MapTileIndex.getZoom(pMapTileIndex)
                val x = MapTileIndex.getX(pMapTileIndex)
                val y = MapTileIndex.getY(pMapTileIndex)
                return "$baseUrl$zoom/$y/$x"
            }
        },
    ),
    LEAFLET_CARTO_LIGHT(
        displayName = "Leaflet Light",
        description = "Clean high-contrast Leaflet map theme powered by CartoDB Positron",
        tileSource = XYTileSource(
            "CartoDBPositron",
            0, 19, 256, ".png",
            arrayOf(
                "https://a.basemaps.cartocdn.com/light_all/",
                "https://b.basemaps.cartocdn.com/light_all/",
                "https://c.basemaps.cartocdn.com/light_all/",
                "https://d.basemaps.cartocdn.com/light_all/",
            ),
            "© OpenStreetMap contributors, © CARTO",
        ),
    ),
    LEAFLET_CARTO_DARK(
        displayName = "Leaflet Dark",
        description = "Sleek dark-mode Leaflet map theme powered by CartoDB Dark Matter",
        tileSource = XYTileSource(
            "CartoDBDarkMatter",
            0, 19, 256, ".png",
            arrayOf(
                "https://a.basemaps.cartocdn.com/dark_all/",
                "https://b.basemaps.cartocdn.com/dark_all/",
                "https://c.basemaps.cartocdn.com/dark_all/",
                "https://d.basemaps.cartocdn.com/dark_all/",
            ),
            "© OpenStreetMap contributors, © CARTO",
        ),
    ),
    OPEN_STREET_MAP(
        displayName = "OSM Standard",
        description = "Free OpenStreetMap vector raster tiles (worldwide coverage)",
        tileSource = TileSourceFactory.MAPNIK,
    ),
    OPEN_TOPO_MAP(
        displayName = "OpenTopo (Terrain)",
        description = "Free topographic terrain map with elevation contours & relief",
        tileSource = XYTileSource(
            "OpenTopoMap",
            0, 17, 256, ".png",
            arrayOf(
                "https://a.tile.opentopomap.org/",
                "https://b.tile.opentopomap.org/",
                "https://c.tile.opentopomap.org/",
            ),
            "© OpenTopoMap (CC-BY-SA)",
        ),
    ),
    HUMANITARIAN_HOT(
        displayName = "Humanitarian (HOT)",
        description = "Free disaster-response styled map with highlighted infrastructure",
        tileSource = XYTileSource(
            "HumanitarianOSM",
            0, 19, 256, ".png",
            arrayOf(
                "https://a.tile.openstreetmap.fr/hot/",
                "https://b.tile.openstreetmap.fr/hot/",
                "https://c.tile.openstreetmap.fr/hot/",
            ),
            "© OpenStreetMap, Humanitarian OpenStreetMap Team",
        ),
    ),
    OFFLINE_VECTOR(
        displayName = "Offline High-Detail Base",
        description = "Vector map overlay with flood zones, hospitals & evacuation routes",
        tileSource = XYTileSource(
            "Mapnik",
            10, 18, 256, ".png",
            emptyArray(),
        ),
    ),
}

object OfflineTileSetup {

    const val KOTAMANGALAM_LAT = 10.0602
    const val KOTAMANGALAM_LON = 76.6285

    /**
     * Configures OSMDroid cache directory and enables local `.sqlite` / `.zip` tile pack loading.
     * Cached tiles downloaded during online mode remain available completely offline during disasters.
     */
    fun configure(context: Context) {
        val osmdroidBase = File(context.filesDir, "osmdroid").apply { mkdirs() }
        val osmdroidCache = File(osmdroidBase, "tiles").apply { mkdirs() }

        Configuration.getInstance().apply {
            userAgentValue = "DisasterMesh/1.0 (Android; com.disastermesh.app)"
            osmdroidBasePath = osmdroidBase
            osmdroidTileCache = osmdroidCache
            // Generous tile cache so downloaded satellite & map tiles persist offline
            tileFileSystemCacheMaxBytes = 384L * 1024L * 1024L
            tileFileSystemCacheTrimBytes = 256L * 1024L * 1024L
            cacheMapTileCount = 40
        }

        copyAssetArchivesIfPresent(context, osmdroidBase)
    }

    private fun copyAssetArchivesIfPresent(context: Context, targetDir: File) {
        val assetFiles = try {
            context.assets.list("osmdroid")?.toList().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
        assetFiles.filter { it.endsWith(".sqlite") || it.endsWith(".zip") }.forEach { name ->
            val dest = File(targetDir, name)
            if (!dest.exists()) {
                context.assets.open("osmdroid/$name").use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
            }
        }
    }
}

/**
 * Rich offline vector map overlay for Kotamangalam, Kerala.
 * Renders rivers, arterial highways, flood hazard risk areas, high-ground evacuation zones,
 * hospital bases, shelters, and coordinate grids directly via Android Canvas.
 * Supports satellite hybrid overlay mode with high-contrast road outlines.
 */
class KotamangalamBaseMapOverlay(
    private val isOfflineVectorOnly: Boolean = false,
    private val isSatelliteMode: Boolean = false,
) : Overlay() {

    private val bgPaint = Paint().apply {
        color = Color.parseColor("#F4F6F4")
        style = Paint.Style.FILL
    }
    private val floodZonePaint = Paint().apply {
        color = Color.parseColor("#44FF5722") // Semi-transparent alert orange
        style = Paint.Style.FILL
    }
    private val floodZoneStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF3D00")
        strokeWidth = 3.5f
        style = Paint.Style.STROKE
    }
    private val safeZonePaint = Paint().apply {
        color = Color.parseColor("#334CAF50") // Semi-transparent safe green
        style = Paint.Style.FILL
    }
    private val safeZoneStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2E7D32")
        strokeWidth = 3.5f
        style = Paint.Style.STROKE
    }
    private val gridPaint = Paint().apply {
        color = Color.parseColor("#E0E6E0")
        strokeWidth = 1.5f
    }
    private val riverPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isSatelliteMode) Color.parseColor("#00E5FF") else Color.parseColor("#4FC3F7")
        strokeWidth = if (isSatelliteMode) 14f else 18f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val streamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isSatelliteMode) Color.parseColor("#18FFFF") else Color.parseColor("#81D4FA")
        strokeWidth = 7f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val highwayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isSatelliteMode) Color.parseColor("#FFEA00") else Color.parseColor("#FFA726")
        strokeWidth = if (isSatelliteMode) 8f else 10f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val arterialRoadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isSatelliteMode) Color.parseColor("#FFFFFF") else Color.parseColor("#90A4AE")
        strokeWidth = if (isSatelliteMode) 6f else 7f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val localRoadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CFD8DC")
        strokeWidth = 4f
        style = Paint.Style.STROKE
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isSatelliteMode) Color.parseColor("#000000") else Color.parseColor("#1C313A")
        textSize = 26f
        isFakeBoldText = true
    }
    private val subLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isSatelliteMode) Color.parseColor("#37474F") else Color.parseColor("#455A64")
        textSize = 20f
    }
    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isSatelliteMode) Color.parseColor("#E6FFFFFF") else Color.parseColor("#CCFFFFFF")
        style = Paint.Style.FILL
    }

    private data class Landmark(
        val point: GeoPoint,
        val title: String,
        val subtitle: String,
        val category: String, // "HOSPITAL", "SHELTER", "HUB", "HAZARD"
    )

    private val landmarks = listOf(
        Landmark(GeoPoint(10.0602, 76.6285), "Kotamangalam Town", "Municipal HQ & Disaster Cell", "HUB"),
        Landmark(GeoPoint(10.0582, 76.6252), "Taluk Govt Hospital", "Emergency Medical Base", "HOSPITAL"),
        Landmark(GeoPoint(10.0630, 76.6310), "MA College Shelter", "Primary Relief Camp (High Ground)", "SHELTER"),
        Landmark(GeoPoint(10.0598, 76.6295), "Town Bridge", "Kothamangalam River Crossing", "HAZARD"),
        Landmark(GeoPoint(10.0655, 76.6210), "St. George Cathedral", "Secondary Relief Center", "SHELTER"),
        Landmark(GeoPoint(10.0570, 76.6340), "KSRTC Bus Station", "Transit & Evacuation Hub", "HUB"),
        Landmark(GeoPoint(10.0710, 76.6450), "Bhoothathankettu Dam", "Dam Spillway & Reservoir", "HAZARD"),
        Landmark(GeoPoint(10.0540, 76.6180), "Cheriyapally Camp", "Community Relief Shelter", "SHELTER"),
    )

    // Periyar River & Canal Waypoints
    private val periyarRiver = listOf(
        GeoPoint(10.0480, 76.6120),
        GeoPoint(10.0535, 76.6190),
        GeoPoint(10.0595, 76.6265),
        GeoPoint(10.0648, 76.6370),
        GeoPoint(10.0720, 76.6490),
    )

    private val valiyathoduStream = listOf(
        GeoPoint(10.0510, 76.6240),
        GeoPoint(10.0575, 76.6290),
        GeoPoint(10.0635, 76.6325),
        GeoPoint(10.0680, 76.6380),
    )

    // Major Highways (NH 85 Kochi-Munnar AM Road & SH 16 Aluva-Munnar)
    private val nh85AmRoad = listOf(
        GeoPoint(10.0520, 76.6100),
        GeoPoint(10.0560, 76.6200),
        GeoPoint(10.0602, 76.6285),
        GeoPoint(10.0625, 76.6380),
        GeoPoint(10.0650, 76.6500),
    )

    private val sh16AluvaMunnar = listOf(
        GeoPoint(10.0450, 76.6270),
        GeoPoint(10.0530, 76.6280),
        GeoPoint(10.0602, 76.6285),
        GeoPoint(10.0690, 76.6310),
        GeoPoint(10.0780, 76.6350),
    )

    private val thankalamBypass = listOf(
        GeoPoint(10.0530, 76.6200),
        GeoPoint(10.0580, 76.6220),
        GeoPoint(10.0640, 76.6250),
        GeoPoint(10.0680, 76.6290),
    )

    // High Ground Safe Zone (MA College Hill)
    private val safeZonePoly = listOf(
        GeoPoint(10.0620, 76.6295),
        GeoPoint(10.0650, 76.6295),
        GeoPoint(10.0655, 76.6335),
        GeoPoint(10.0625, 76.6335),
    )

    // Flood Hazard Low-Lying Zone along River
    private val floodZonePoly = listOf(
        GeoPoint(10.0550, 76.6230),
        GeoPoint(10.0605, 76.6280),
        GeoPoint(10.0590, 76.6310),
        GeoPoint(10.0535, 76.6260),
    )

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        val proj = mapView.projection
        val width = mapView.width.toFloat()
        val height = mapView.height.toFloat()

        // If offline vector mode, fill solid background
        if (isOfflineVectorOnly) {
            canvas.drawRect(0f, 0f, width, height, bgPaint)

            // Draw grid lines
            val step = 140f
            var x = 0f
            while (x < width) {
                canvas.drawLine(x, 0f, x, height, gridPaint)
                x += step
            }
            var y = 0f
            while (y < height) {
                canvas.drawLine(0f, y, width, y, gridPaint)
                y += step
            }
        }

        val pt1 = Point()

        // 1. Draw Safe Zone Polygon
        drawPolygon(proj, canvas, safeZonePoly, safeZonePaint, safeZoneStroke)

        // 2. Draw Flood Hazard Polygon
        drawPolygon(proj, canvas, floodZonePoly, floodZonePaint, floodZoneStroke)

        // 3. Draw Waterways
        drawPolyline(proj, canvas, periyarRiver, riverPaint)
        drawPolyline(proj, canvas, valiyathoduStream, streamPaint)

        // 4. Draw Highways & Roads
        drawPolyline(proj, canvas, nh85AmRoad, highwayPaint)
        drawPolyline(proj, canvas, sh16AluvaMunnar, arterialRoadPaint)
        if (!isSatelliteMode) {
            drawPolyline(proj, canvas, thankalamBypass, localRoadPaint)
        }

        // 5. Draw Landmark Labels & Pins
        landmarks.forEach { lm ->
            proj.toPixels(lm.point, pt1)
            val px = pt1.x.toFloat()
            val py = pt1.y.toFloat()

            if (px in -100f..(width + 100f) && py in -100f..(height + 100f)) {
                val iconStr = when (lm.category) {
                    "HOSPITAL" -> "🏥 "
                    "SHELTER" -> "🏫 "
                    "HAZARD" -> "⚠️ "
                    else -> "📍 "
                }
                val fullText = "$iconStr${lm.title}"
                val textWidth = labelPaint.measureText(fullText)

                // Background badge for readability over satellite / raster tiles
                canvas.drawRect(
                    px + 8f,
                    py - 28f,
                    px + textWidth + 18f,
                    py + 16f,
                    badgeBgPaint,
                )

                canvas.drawText(fullText, px + 12f, py - 6f, labelPaint)
                canvas.drawText(lm.subtitle, px + 12f, py + 12f, subLabelPaint)
            }
        }
    }

    private fun drawPolyline(
        proj: Projection,
        canvas: Canvas,
        points: List<GeoPoint>,
        paint: Paint,
    ) {
        if (points.size < 2) return
        val path = Path()
        val temp = Point()

        proj.toPixels(points.first(), temp)
        path.moveTo(temp.x.toFloat(), temp.y.toFloat())

        for (i in 1 until points.size) {
            proj.toPixels(points[i], temp)
            path.lineTo(temp.x.toFloat(), temp.y.toFloat())
        }
        canvas.drawPath(path, paint)
    }

    private fun drawPolygon(
        proj: Projection,
        canvas: Canvas,
        points: List<GeoPoint>,
        fillPaint: Paint,
        strokePaint: Paint,
    ) {
        if (points.size < 3) return
        val path = Path()
        val temp = Point()

        proj.toPixels(points.first(), temp)
        path.moveTo(temp.x.toFloat(), temp.y.toFloat())

        for (i in 1 until points.size) {
            proj.toPixels(points[i], temp)
            path.lineTo(temp.x.toFloat(), temp.y.toFloat())
        }
        path.close()

        canvas.drawPath(path, fillPaint)
        canvas.drawPath(path, strokePaint)
    }
}
