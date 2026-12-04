package eco.ai.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import coil.compose.AsyncImage
import eco.ai.core.*
import org.json.JSONObject
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.util.GeoPoint
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

@Composable fun RemoteContent(vm: EcoViewModel, path: String, body: @Composable (JSONObject) -> Unit) {
    var data by remember(path, vm.setting("endpoint")) { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(path, vm.setting("endpoint"), retry) { error = null; data = null; try { data = vm.content(path) } catch (e: Exception) { error = e.message ?: "Нет соединения" } }
    when { error != null -> { Note(error!!); OutlinedButton(onClick = { retry++ }) { Text("Повторить") } }; data == null -> LinearProgressIndicator(Modifier.fillMaxWidth()); else -> body(data!!) }
}
@Composable fun MapScreen(vm: EcoViewModel) {
    val context = LocalContext.current
    var filter by remember { mutableStateOf<WasteCategory?>(null) }
    var favorites by remember { mutableStateOf(false) }
    var location by remember { mutableStateOf<GeoPoint?>(null) }
    var city by remember { mutableStateOf(vm.setting("region")) }
    var query by remember { mutableStateOf(vm.setting("region")) }
    var displayedPoints by remember(query, vm.setting("endpoint")) { mutableStateOf<List<CollectionPoint>>(emptyList()) }
    var searchCenter by remember { mutableStateOf<GeoPoint?>(null) }
    var searchRequest by remember { mutableIntStateOf(if (query.isBlank()) 0 else 1) }
    var locating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val connected = vm.setting("endpoint").isNotBlank()
    LaunchedEffect(searchRequest) {
        if (searchRequest == 0 || query.isBlank()) return@LaunchedEffect
        val address = withContext(Dispatchers.IO) {
            runCatching {
                @Suppress("DEPRECATION")
                android.location.Geocoder(context).getFromLocationName(query, 1)?.firstOrNull()
            }.getOrNull()
        }
        if (address != null) searchCenter = GeoPoint(address.latitude, address.longitude)
        else vm.message("Не удалось найти место на карте. Проверьте название или переместите карту вручную.")
    }
    fun locate() {
        if (locating) return
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        scope.launch {
            locating = true
            try {
                val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
                    .filter(manager::isProviderEnabled)
                var fix = providers.mapNotNull { provider ->
                    runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
                }.filter { android.os.SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos in 0..120_000_000_000L }
                    .maxByOrNull { it.elapsedRealtimeNanos }
                for (provider in providers.filterNot { it == LocationManager.PASSIVE_PROVIDER }) {
                    if (fix != null) break
                    fix = withTimeoutOrNull(5_000) {
                        suspendCancellableCoroutine<android.location.Location?> { continuation ->
                            val signal = CancellationSignal()
                            continuation.invokeOnCancellation { signal.cancel() }
                            try {
                                LocationManagerCompat.getCurrentLocation(manager, provider, signal, ContextCompat.getMainExecutor(context)) {
                                    if (continuation.isActive) continuation.resume(it)
                                }
                            } catch (_: SecurityException) {
                                continuation.resume(null)
                            } catch (_: IllegalArgumentException) {
                                continuation.resume(null)
                            }
                        }
                    }
                }
                if (fix == null) {
                    vm.message("Позиция недоступна. Введите город вручную.")
                } else {
                    searchCenter = null
                    location = GeoPoint(fix.latitude, fix.longitude)
                    val request = searchRequest
                    vm.detectRegion(fix.latitude, fix.longitude) {
                        if (searchRequest == request) { city = it; query = it }
                    }
                }
            } finally {
                locating = false
            }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.any { it }) locate() else vm.message("Введите город вручную.")
    }
    Page("Пункты приёма") {
        OutlinedTextField(city, { city = it }, label = { Text("Город или адрес") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = city.isNotBlank() && !locating, onClick = { query = city.trim(); searchCenter = null; searchRequest++ }) { Text("Найти") }
            OutlinedButton(enabled = !locating, onClick = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) locate()
                else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }) { Text(if (locating) "Определяем…" else "Моё местоположение") }
        }
        OsmMap(displayedPoints, location, searchCenter)
        if (!connected) {
            Text("Метки появятся после подключения каталога в настройках.", style = MaterialTheme.typography.bodyMedium)
            return@Page
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { FilterChip(filter == null, { filter = null }, { Text("Все") }); WasteCategory.entries.forEach { cat -> FilterChip(filter == cat, { filter = cat }, { Text(cat.title) }) } }
        Toggle("Только избранные", favorites) { favorites = it }
        RemoteContent(vm, "/v1/points?region=${URLEncoder.encode(query, "UTF-8")}") { data ->
            val array = data.optJSONArray("points")
            val points = (0 until (array?.length() ?: 0)).mapNotNull { i -> runCatching {
                val j = array!!.getJSONObject(i)
                CollectionPoint(j.getString("id"), j.getString("name"), j.getString("address"), j.getDouble("latitude"), j.getDouble("longitude"), j.getJSONArray("categories").let { a -> (0 until a.length()).mapNotNull { n -> WasteCategory.entries.find { it.name == a.getString(n) } }.toSet() }, j.optString("hours"), j.optString("contact"), j.getString("source"), j.getString("verifiedAt"), j.optBoolean("specialized"))
            }.getOrNull() }.filter { it.source.startsWith("https://") && it.verifiedAt.isNotBlank() && it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 }.filter { (filter == null || filter in it.categories) && (!favorites || it.id in vm.repository.favoriteIds()) }.sortedBy { p -> location?.distanceToAsDouble(GeoPoint(p.latitude, p.longitude)) ?: 0.0 }
            if (points.isEmpty()) Note("Подтверждённых пунктов по этому запросу нет. Выберите другой город или фильтр.")
            LaunchedEffect(points) { displayedPoints = points }
            points.forEach { p -> Card { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(p.name, style = MaterialTheme.typography.titleLarge); Text(p.address); Text(if (p.specialized) "Специализированный пункт" else "Контейнер / пункт вторсырья"); Text(p.categories.joinToString { it.title }); Text("График: ${p.hours.ifBlank { "уточните у оператора" }}"); Text("Контакты: ${p.contact}"); Text("Проверено: ${p.verifiedAt}")
                location?.let { Text("По прямой: ${"%.1f".format(it.distanceToAsDouble(GeoPoint(p.latitude, p.longitude)) / 1000)} км") }
                Link("Источник и подробности", p.source); Link("Маршрут", "https://www.openstreetmap.org/directions?to=${p.latitude}%2C${p.longitude}")
                OutlinedButton(onClick = { vm.repository.toggleFavorite(p.id); vm.refresh() }) { Text(if (p.id in vm.repository.favoriteIds()) "Убрать из избранного" else "В избранное") }
                TextButton(onClick = { vm.repository.visit(p.id); vm.refresh(); vm.message("Посещение отмечено") }) { Text(if (p.id in vm.repository.visitedIds()) "Пункт использован ✓" else "Я воспользовался пунктом") }
            } } }
        }
    }
}
@Composable fun OsmMap(points: List<CollectionPoint>, location: GeoPoint?, searchCenter: GeoPoint?) {
    val context = LocalContext.current
    val map = remember {
        org.osmdroid.config.Configuration.getInstance().apply {
            userAgentValue = "EcoAI/1.0 (Android)"
            osmdroidBasePath = java.io.File(context.cacheDir, "osmdroid").apply { mkdirs() }
            osmdroidTileCache = java.io.File(osmdroidBasePath, "tiles").apply { mkdirs() }
        }
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(1.0)
            controller.setCenter(GeoPoint(25.0, 0.0))
            setOnTouchListener { view, event ->
                view.parent?.requestDisallowInterceptTouchEvent(
                    event.actionMasked != android.view.MotionEvent.ACTION_UP &&
                        event.actionMasked != android.view.MotionEvent.ACTION_CANCEL
                )
                false
            }
        }
    }
    DisposableEffect(map) { map.onResume(); onDispose { map.onPause(); map.onDetach() } }
    val center = searchCenter ?: location ?: points.firstOrNull()?.let { GeoPoint(it.latitude, it.longitude) }
    LaunchedEffect(map, center) {
        if (center != null) {
            map.controller.setZoom(12.0)
            map.controller.setCenter(center)
        }
    }
    AndroidView(factory = { map }, modifier = Modifier.fillMaxWidth().height(300.dp).clipToBounds(), update = { view -> view.overlays.clear(); points.forEach { p -> view.overlays.add(Marker(view).apply { position = GeoPoint(p.latitude, p.longitude); title = p.name; snippet = p.address; setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM) }) }; location?.let { view.overlays.add(Marker(view).apply { position = it; title = "Ваша позиция" }) }; view.invalidate() })
    Link("© OpenStreetMap contributors", "https://www.openstreetmap.org/copyright")
}
@Composable fun Shop(vm: EcoViewModel) { Page("Сортировка начинается дома") {
    Note("Демонстрационный каталог. Это примеры категорий, а не реальные предложения. Цены и покупка недоступны.")
    listOf("Контейнер для пластика", "Контейнер для бумаги", "Контейнер для стекла", "Контейнер для металла", "Набор для домашней сортировки", "Компостер", "Многоразовая сумка").forEach { name -> Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Text("◇  ДЕМО", style = MaterialTheme.typography.labelMedium); Text(name, style = MaterialTheme.typography.titleLarge); Text("Подберите объём и формат под ваш дом. Изображение и цена появятся в каталоге партнёра.") } } }
    Text("Предложения партнёров", style = MaterialTheme.typography.titleLarge)
    RemoteContent(vm, "/v1/products") { data -> val a = data.optJSONArray("products"); if (a == null || a.length() == 0) Text("Реальных предложений пока нет.") else (0 until a.length()).forEach { i -> val p = a.getJSONObject(i); Card { Column(Modifier.padding(16.dp)) { if (p.optString("image").startsWith("https://")) AsyncImage(p.getString("image"), p.optString("name"), Modifier.fillMaxWidth().height(160.dp)); Text(p.optString("name"), style = MaterialTheme.typography.titleLarge); Text(p.optString("description")); Text(p.optString("price", "Цена у продавца")); Text(if (p.optBoolean("affiliate")) "Партнёрская ссылка: оператор может получить комиссию" else "Внешний магазин"); Link("Открыть магазин", p.optString("url")) } } } }
} }
@Composable fun Events(vm: EcoViewModel) { Page("Вместе для природы") {
    Text("Субботники, сбор батареек, посадка деревьев, образование и волонтёрство.")
    RemoteContent(vm, "/v1/events?region=${URLEncoder.encode(vm.setting("region"), "UTF-8")}") { data -> val a = data.optJSONArray("events"); if (a == null || a.length() == 0) Note("Подтверждённых мероприятий пока нет. Администратор может добавить их на сервере.") else (0 until a.length()).forEach { i -> val e = a.getJSONObject(i); Card { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (e.optString("image").startsWith("https://")) AsyncImage(e.getString("image"), e.optString("name"), Modifier.fillMaxWidth().height(180.dp)); Text(e.optString("name"), style = MaterialTheme.typography.titleLarge); Text(e.optString("date")); Text(e.optString("place")); Text(e.optString("description")); Text("Организатор: ${e.optString("organizer")}"); Link("Участие и регистрация", e.optString("url")); TextButton(onClick = { vm.save("eventAttended", "true"); vm.message("Участие отмечено") }) { Text("Я участвовал(а)") }
    } } } }
} }
@Composable fun AdBanner(vm: EcoViewModel) {
    var ad by remember(vm.setting("endpoint")) { mutableStateOf<JSONObject?>(null) }
    LaunchedEffect(vm.setting("endpoint")) { ad = runCatching { vm.content("/v1/banner") }.getOrNull()?.takeIf { it.optBoolean("enabled") && it.optString("url").startsWith("https://") } }
    ad?.let { Surface(tonalElevation = 3.dp) { Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) { Text("Реклама", style = MaterialTheme.typography.labelSmall); Link(it.optString("title"), it.optString("url")) } } }
}
