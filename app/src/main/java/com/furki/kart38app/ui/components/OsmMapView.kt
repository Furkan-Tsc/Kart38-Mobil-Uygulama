package com.furki.kart38app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.furki.kart38app.BuildConfig
import com.furki.kart38app.data.location.DeviceCoordinates
import com.furki.kart38app.domain.model.PointCategory
import com.furki.kart38app.domain.util.TransitCalculator
import com.furki.kart38app.ui.screens.points.ServicePointWithDistance
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.ItemizedIconOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.OverlayItem
import java.io.File

@Composable
fun OsmMapView(
    points: List<ServicePointWithDistance>,
    pointsVersion: Int,
    userCoordinates: DeviceCoordinates?,
    selectedPoint: ServicePointWithDistance?,
    centerTrigger: Int,
    onSelectPoint: (ServicePointWithDistance) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnSelect by rememberUpdatedState(onSelectPoint)

    val mapView = remember(context) {
        val cfg = Configuration.getInstance()
        cfg.userAgentValue = BuildConfig.APPLICATION_ID
        val tileCache = File(context.cacheDir, "osmdroid").apply { mkdirs() }
        cfg.osmdroidBasePath = tileCache
        cfg.osmdroidTileCache = File(tileCache, "tiles").apply { mkdirs() }

        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            isTilesScaledToDpi = true
            clipToOutline = true
            outlineProvider = ViewOutlineProvider.BOUNDS
            minZoomLevel = 11.0
            maxZoomLevel = 19.0
            setScrollableAreaLimitLatitude(39.15, 38.25, 0)
            setScrollableAreaLimitLongitude(34.85, 36.25, 0)
            controller.setZoom(15.0)
            val startLat = userCoordinates?.lat ?: TransitCalculator.KAYSERI_CENTER_LAT
            val startLng = userCoordinates?.lng ?: TransitCalculator.KAYSERI_CENTER_LNG
            controller.setCenter(GeoPoint(startLat, startLng))
        }
    }

    val container = remember(context, mapView) {
        FrameLayout(context).apply {
            clipChildren = true
            clipToPadding = true
            clipToOutline = true
            outlineProvider = ViewOutlineProvider.BOUNDS
            addView(
                mapView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
        }
    }

    val pinIcons = remember(context) {
        mapOf(
            PointCategory.STOP_TRAM to createPinDrawable(context, 0xFFDC2626.toInt(), 36),
            PointCategory.STOP_BUS to createPinDrawable(context, 0xFF16A34A.toInt(), 34),
            PointCategory.KIOSK to createPinDrawable(context, 0xFF0284C7.toInt(), 32),
            PointCategory.DEALER to createPinDrawable(context, 0xFFD97706.toInt(), 30),
        )
    }
    val userIcon = remember(context) { createUserDotDrawable(context, 42) }
    var lastRenderedKey by remember { mutableStateOf<Pair<Int, DeviceCoordinates?>?>(null) }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    LaunchedEffect(userCoordinates, centerTrigger) {
        if (userCoordinates != null || centerTrigger > 0) {
            val targetLat = userCoordinates?.lat ?: TransitCalculator.KAYSERI_CENTER_LAT
            val targetLng = userCoordinates?.lng ?: TransitCalculator.KAYSERI_CENTER_LNG
            mapView.controller.animateTo(GeoPoint(targetLat, targetLng))
        }
    }

    LaunchedEffect(selectedPoint) {
        selectedPoint?.let {
            mapView.controller.animateTo(GeoPoint(it.point.lat, it.point.lng))
        }
    }

    AndroidView(
        modifier = modifier.clipToBounds(),
        factory = { container },
        update = {
            val currentKey = pointsVersion to userCoordinates
            if (lastRenderedKey == currentKey) return@AndroidView
            lastRenderedKey = currentKey

            mapView.overlays.clear()

            val capped = points.take(50)
            if (capped.isNotEmpty()) {
                val overlayItems = capped.map { item ->
                    OverlayItem(
                        item.point.name,
                        item.point.address,
                        GeoPoint(item.point.lat, item.point.lng),
                    ).apply {
                        setMarker(pinIcons[item.point.category])
                        markerHotspot = OverlayItem.HotspotPlace.CENTER
                    }
                }

                val gestureListener = object : ItemizedIconOverlay.OnItemGestureListener<OverlayItem> {
                    override fun onItemSingleTapUp(index: Int, item: OverlayItem?): Boolean {
                        capped.getOrNull(index)?.let { latestOnSelect(it) }
                        return true
                    }

                    override fun onItemLongPress(index: Int, item: OverlayItem?): Boolean = false
                }

                val itemizedOverlay = ItemizedIconOverlay(context, overlayItems, gestureListener)
                mapView.overlays.add(itemizedOverlay)
            }

            if (userCoordinates != null) {
                val userMarker = Marker(mapView).apply {
                    position = GeoPoint(userCoordinates.lat, userCoordinates.lng)
                    title = "Konumunuz"
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = userIcon
                    setInfoWindow(null)
                }
                mapView.overlays.add(userMarker)
            }

            mapView.invalidate()
        },
    )
}

private fun createPinDrawable(context: Context, fillColor: Int, sizePx: Int): Drawable {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val r = sizePx / 2f
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColor
        style = Paint.Style.FILL
    }
    canvas.drawCircle(r, r, r - 2f, borderPaint)
    canvas.drawCircle(r, r, r - 6f, fillPaint)
    return BitmapDrawable(context.resources, bmp)
}

private fun createUserDotDrawable(context: Context, sizePx: Int): Drawable {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val r = sizePx / 2f
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x440EA5E9
        style = Paint.Style.FILL
    }
    val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
    }
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0284C7.toInt()
        style = Paint.Style.FILL
    }
    canvas.drawCircle(r, r, r, haloPaint)
    canvas.drawCircle(r, r, r * 0.55f, whitePaint)
    canvas.drawCircle(r, r, r * 0.40f, dotPaint)
    return BitmapDrawable(context.resources, bmp)
}
