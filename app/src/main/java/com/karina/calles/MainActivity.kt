package com.karina.calles

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import android.os.Bundle
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import okhttp3.OkHttpClient
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.module.http.HttpRequestUtil
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.maps.Style
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Green = Color(0xFF147D73)
private val Ink = Color(0xFF172B2A)
private val Muted = Color(0xFF657774)
private val Canvas = Color(0xFFF4F7F4)

class MainActivity : ComponentActivity() {
    private lateinit var repository: ReportRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MapLibre.getInstance(this)
        HttpRequestUtil.setOkHttpClient(
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val request = chain.request().newBuilder()
                        .header("User-Agent", "CalleClara/1.0 (com.karina.calles)")
                        .build()
                    chain.proceed(request)
                }
                .build(),
        )
        repository = ReportRepository(this)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Green,
                    onPrimary = Color.White,
                    background = Canvas,
                    surface = Color.White,
                    onSurface = Ink,
                    secondary = Color(0xFFE4A34A),
                ),
            ) {
                CalleClaraApp(repository)
            }
        }
    }

    override fun onDestroy() {
        if (::repository.isInitialized) repository.close()
        super.onDestroy()
    }
}

private enum class MainTab { MAP, REPORTS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalleClaraApp(repository: ReportRepository) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val locationClient = remember { LocationServices.getFusedLocationProviderClient(context) }
    var reports by remember { mutableStateOf(emptyList<Report>()) }
    var selectedTab by remember { mutableStateOf(MainTab.MAP) }
    var showForm by remember { mutableStateOf(false) }
    var selectedType by remember { mutableStateOf(ReportType.POTHOLE) }
    var description by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var pendingDraft by remember { mutableStateOf<ReportDraft?>(null) }
    var permissionResult by remember { mutableStateOf<Boolean?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(repository) {
        repository.load { reports = it }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview(),
    ) { capturedPhoto ->
        if (capturedPhoto != null) photo = capturedPhoto
    }

    @SuppressLint("MissingPermission")
    fun getLocationAndSave() {
        val draft = pendingDraft ?: return
        isSaving = true
        locationClient.getCurrentLocation(
            Priority.PRIORITY_HIGH_ACCURACY,
            CancellationTokenSource().token,
        ).addOnSuccessListener { currentLocation ->
            val useLocation: (Location?) -> Unit = { location ->
                if (location == null) {
                    isSaving = false
                    message = "No se obtuvo la ubicación. Activa el GPS y vuelve a intentarlo."
                } else {
                    repository.save(
                        type = draft.type,
                        description = draft.description,
                        latitude = location.latitude,
                        longitude = location.longitude,
                        photo = draft.photo,
                    ) { updatedReports, error ->
                        isSaving = false
                        if (updatedReports == null) {
                            message = error
                        } else {
                            reports = updatedReports.orEmpty()
                            showForm = false
                            selectedTab = MainTab.REPORTS
                            description = ""
                            photo = null
                            pendingDraft = null
                            message = error ?: "Reporte guardado y sincronizado con Supabase."
                        }
                    }
                }
            }

            if (currentLocation != null) {
                useLocation(currentLocation)
            } else {
                locationClient.lastLocation.addOnSuccessListener(useLocation)
            }
        }.addOnFailureListener {
            isSaving = false
            message = "No se pudo leer el GPS. Revisa los permisos y vuelve a intentar."
        }
    }

    LaunchedEffect(permissionResult) {
        when (permissionResult) {
            true -> getLocationAndSave()
            false -> {
                isSaving = false
                message = "Necesitamos permiso de ubicación para poner el reporte en el mapa."
            }
            null -> Unit
        }
        permissionResult = null
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        permissionResult = permissions.values.any { it }
    }

    fun saveDraft() {
        val capturedPhoto = photo
        if (description.isBlank()) {
            message = "Escribe una breve descripción del problema."
            return
        }
        if (capturedPhoto == null) {
            message = "Toma una fotografía para adjuntarla como evidencia."
            return
        }
        pendingDraft = ReportDraft(selectedType, description.trim(), capturedPhoto)
        isSaving = true
        val hasLocationPermission = hasLocationPermission(context)
        if (hasLocationPermission) {
            getLocationAndSave()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    Scaffold(
        containerColor = Canvas,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("CALLE CLARA", fontSize = 12.sp, color = Green, fontWeight = FontWeight.Bold)
                        Text("Reportes de tu zona", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                NavigationBarItem(
                    selected = selectedTab == MainTab.MAP,
                    onClick = { selectedTab = MainTab.MAP },
                    icon = { Text("⌖", fontSize = 21.sp) },
                    label = { Text("Mapa") },
                )
                NavigationBarItem(
                    selected = selectedTab == MainTab.REPORTS,
                    onClick = { selectedTab = MainTab.REPORTS },
                    icon = { Text("▤", fontSize = 18.sp) },
                    label = { Text("Reportes (${reports.size})") },
                )
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    selectedType = ReportType.POTHOLE
                    description = ""
                    photo = null
                    showForm = true
                },
                containerColor = Green,
                contentColor = Color.White,
            ) {
                Text("+ Reportar", modifier = Modifier.padding(horizontal = 10.dp), fontWeight = FontWeight.Bold)
            }
        },
    ) { contentPadding ->
        Box(Modifier.fillMaxSize().padding(contentPadding)) {
            when (selectedTab) {
                MainTab.MAP -> MapScreen(reports)
                MainTab.REPORTS -> ReportsScreen(reports)
            }
        }
    }

    if (showForm) {
        AlertDialog(
            onDismissRequest = { if (!isSaving) showForm = false },
            title = { Text("Nuevo reporte", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("¿Qué problema encontraste?", color = Muted)
                    TypeChoice(
                        label = "Bache",
                        selected = selectedType == ReportType.POTHOLE,
                        onClick = { selectedType = ReportType.POTHOLE },
                    )
                    TypeChoice(
                        label = "Alumbrado público",
                        selected = selectedType == ReportType.LIGHTING,
                        onClick = { selectedType = ReportType.LIGHTING },
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Descripción") },
                        placeholder = { Text("Ej. Bache profundo frente al parque") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        onClick = { cameraLauncher.launch(null) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(if (photo == null) "📷  Tomar fotografía" else "📷  Cambiar fotografía")
                    }
                    photo?.let { captured ->
                        Image(
                            bitmap = captured.asImageBitmap(),
                            contentDescription = "Fotografía del reporte",
                            modifier = Modifier.fillMaxWidth().height(125.dp).clip(RoundedCornerShape(14.dp)),
                        )
                    }
                    Text("La ubicación GPS se agrega al guardar.", fontSize = 12.sp, color = Muted)
                }
            },
            confirmButton = {
                Button(
                    onClick = { saveDraft() },
                    enabled = !isSaving,
                    colors = ButtonDefaults.buttonColors(containerColor = Green),
                ) {
                    Text(if (isSaving) "Guardando…" else "Guardar reporte")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showForm = false }, enabled = !isSaving) {
                    Text("Cancelar")
                }
            },
        )
    }

    message?.let { text ->
        LaunchedEffect(text) {
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
            message = null
        }
    }
}

private data class ReportDraft(
    val type: String,
    val description: String,
    val photo: Bitmap,
)

private fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

@Composable
private fun TypeChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, modifier = Modifier.padding(start = 4.dp), fontWeight = FontWeight.Medium)
    }
}

@Composable
@SuppressLint("MissingPermission")
private fun MapScreen(reports: List<Report>) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val locationClient = remember { LocationServices.getFusedLocationProviderClient(context) }
    var mapView by remember { mutableStateOf<MapView?>(null) }
    var reportSource by remember { mutableStateOf<GeoJsonSource?>(null) }
    var locationPermissionResult by remember { mutableStateOf<Boolean?>(null) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        locationPermissionResult = permissions.values.any { it }
    }

    fun centerOnLocation(location: Location?) {
        if (location == null) {
            Toast.makeText(context, "No se pudo obtener tu ubicación. Activa el GPS e inténtalo de nuevo.", Toast.LENGTH_LONG).show()
            return
        }

        val activeMapView = mapView
        if (activeMapView == null) {
            Toast.makeText(context, "El mapa todavía está cargando. Inténtalo de nuevo.", Toast.LENGTH_SHORT).show()
            return
        }
        activeMapView.getMapAsync { map ->
            map.animateCamera(
                CameraUpdateFactory.newLatLngZoom(
                    LatLng(location.latitude, location.longitude),
                    16.0,
                ),
            )
        }
    }

    fun getCurrentLocation() {
        locationClient.getCurrentLocation(
            Priority.PRIORITY_HIGH_ACCURACY,
            CancellationTokenSource().token,
        ).addOnSuccessListener { currentLocation ->
            if (currentLocation != null) {
                centerOnLocation(currentLocation)
            } else {
                locationClient.lastLocation.addOnSuccessListener(::centerOnLocation)
            }
        }.addOnFailureListener {
            Toast.makeText(context, "No se pudo leer el GPS. Revisa los permisos e inténtalo de nuevo.", Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(locationPermissionResult) {
        when (locationPermissionResult) {
            true -> getCurrentLocation()
            false -> Toast.makeText(context, "Permite el acceso a la ubicación para centrar el mapa.", Toast.LENGTH_LONG).show()
            null -> Unit
        }
        locationPermissionResult = null
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                MapView(context).also { view ->
                    view.onCreate(null)
                    mapView = view
                    view.getMapAsync { map ->
                        map.setStyle(Style.Builder().fromJson(OSM_STYLE_JSON)) { style ->
                            val source = GeoJsonSource(REPORTS_SOURCE_ID, EMPTY_REPORTS_GEOJSON)
                            style.addSource(source)
                            style.addLayer(
                                CircleLayer(REPORTS_LAYER_ID, REPORTS_SOURCE_ID).withProperties(
                                    circleColor("#147D73"),
                                    circleRadius(9f),
                                    circleStrokeColor("#FFFFFF"),
                                    circleStrokeWidth(2f),
                                ),
                            )
                            reportSource = source
                            map.cameraPosition = CameraPosition.Builder()
                                .target(LatLng(19.4326, -99.1332))
                                .zoom(11.0)
                                .build()
                        }
                    }
                }
            },
        )

        Button(
            onClick = {
                if (hasLocationPermission(context)) {
                    getCurrentLocation()
                } else {
                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        ),
                    )
                }
            },
            modifier = Modifier.align(Alignment.TopEnd).padding(16.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = Green,
            ),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("⌖", fontSize = 18.sp)
                Text("Mi ubicación", fontWeight = FontWeight.SemiBold)
            }
        }

        Surface(
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 88.dp),
            shape = RoundedCornerShape(8.dp),
            color = Color.White.copy(alpha = 0.94f),
            shadowElevation = 2.dp,
        ) {
            Text(
                "© OpenStreetMap contributors",
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                color = Ink,
                fontSize = 11.sp,
            )
        }

        if (reports.isEmpty()) {
            Surface(
                modifier = Modifier.align(Alignment.TopStart).padding(16.dp),
                shape = RoundedCornerShape(16.dp),
                color = Color.White.copy(alpha = 0.95f),
                shadowElevation = 3.dp,
            ) {
                Text(
                    "Aún no hay reportes. Usa + Reportar para agregar el primero.",
                    modifier = Modifier.padding(14.dp),
                    color = Ink,
                )
            }
        }
    }

    LaunchedEffect(reportSource, reports) {
        reportSource?.setGeoJson(reports.toGeoJson())
    }

    val activeMapView = mapView
    DisposableEffect(lifecycleOwner, activeMapView) {
        val view = activeMapView
        if (view == null) {
            onDispose { }
        } else {
            val lifecycle = lifecycleOwner.lifecycle
            var started = false
            var resumed = false

            fun start() {
                if (!started) {
                    view.onStart()
                    started = true
                }
            }

            fun resume() {
                start()
                if (!resumed) {
                    view.onResume()
                    resumed = true
                }
            }

            fun pause() {
                if (resumed) {
                    view.onPause()
                    resumed = false
                }
            }

            fun stop() {
                pause()
                if (started) {
                    view.onStop()
                    started = false
                }
            }

            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> start()
                    Lifecycle.Event.ON_RESUME -> resume()
                    Lifecycle.Event.ON_PAUSE -> pause()
                    Lifecycle.Event.ON_STOP -> stop()
                    else -> Unit
                }
            }
            lifecycle.addObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) start()
            if (lifecycle.currentState == Lifecycle.State.RESUMED) resume()

            onDispose {
                lifecycle.removeObserver(observer)
                stop()
                view.onDestroy()
                if (mapView === view) mapView = null
                reportSource = null
            }
        }
    }
}

private const val REPORTS_SOURCE_ID = "street-reports"
private const val REPORTS_LAYER_ID = "street-reports-circles"
private const val EMPTY_REPORTS_GEOJSON = "{\"type\":\"FeatureCollection\",\"features\":[]}"
private const val OSM_STYLE_JSON = """
    {
      "version": 8,
      "sources": {
        "openstreetmap": {
          "type": "raster",
          "tiles": ["https://tile.openstreetmap.org/{z}/{x}/{y}.png"],
          "tileSize": 256,
          "attribution": "© OpenStreetMap contributors"
        }
      },
      "layers": [
        {
          "id": "openstreetmap-raster",
          "type": "raster",
          "source": "openstreetmap",
          "minzoom": 0,
          "maxzoom": 19
        }
      ]
    }
"""

private fun List<Report>.toGeoJson(): String {
    val features = JSONArray()
    forEach { report ->
        val geometry = JSONObject()
            .put("type", "Point")
            .put("coordinates", JSONArray().put(report.longitude).put(report.latitude))
        val feature = JSONObject()
            .put("type", "Feature")
            .put("geometry", geometry)
            .put("properties", JSONObject().put("reportType", report.type))
        features.put(feature)
    }
    return JSONObject()
        .put("type", "FeatureCollection")
        .put("features", features)
        .toString()
}

@Composable
private fun ReportsScreen(reports: List<Report>) {
    if (reports.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("Todavía no hay reportes", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(8.dp))
            Text("Los reportes que agregues aparecerán aquí.", color = Muted)
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(reports, key = { it.id }) { report ->
            ReportCard(report)
        }
    }
}

@Composable
private fun ReportCard(report: Report) {
    val bitmap = remember(report.photoPath) {
        BitmapFactory.decodeFile(report.photoPath)?.asImageBitmap()
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Evidencia: ${report.type}",
                    modifier = Modifier.size(88.dp).clip(RoundedCornerShape(13.dp)),
                )
            } else {
                Box(
                    modifier = Modifier.size(88.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFFE7F1EF)),
                    contentAlignment = Alignment.Center,
                ) { Text("▧", color = Green, fontSize = 25.sp) }
            }
            Spacer(Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(report.type.uppercase(), fontSize = 11.sp, color = Green, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(report.description, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(5.dp))
                Text(dateLabel(report.createdAt), fontSize = 12.sp, color = Muted)
                Text("${"%.5f".format(report.latitude)}, ${"%.5f".format(report.longitude)}", fontSize = 11.sp, color = Muted)
            }
        }
    }
}

private fun dateLabel(time: Long): String =
    SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.forLanguageTag("es-MX")).format(Date(time))

