@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package eco.ai.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.navigation.compose.*
import coil.compose.AsyncImage
import eco.ai.core.*
import org.json.JSONObject
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.util.GeoPoint
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import java.io.File
import java.net.URLEncoder

private val tabs = listOf("scanner", "map", "shop", "profile")
private val titles = listOf("Сканер", "Карта", "Магазин", "Профиль")
@Composable fun EcoApp(vm: EcoViewModel, state: UiState) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: "scanner"
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(state.message) { state.message?.let { snack.showSnackbar(it); vm.message(null) } }
    Scaffold(snackbarHost = { SnackbarHost(snack) }, topBar = {
        TopAppBar(title = { Text(if (route == "assistant") "ИИ-помощник" else "EcoAI", fontWeight = FontWeight.Bold) }, actions = {
            if (route != "assistant") IconButton(onClick = { nav.navigate("assistant") { launchSingleTop = true } }) {
                Icon(Icons.Outlined.ChatBubbleOutline, "ИИ-помощник")
            }
            if (route == "scanner") IconButton(onClick = { nav.navigate("history") }) { Icon(Icons.Outlined.History, "История сканирований") }
        }, navigationIcon = {
            if (route !in tabs) IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.Outlined.ArrowBack, "Назад") }
        })
    }, bottomBar = {
        Column {
            if (vm.setting("ads", "false") == "true") AdBanner(vm)
            NavigationBar { tabs.forEachIndexed { i, item ->
                NavigationBarItem(selected = route == item, onClick = { nav.navigate(item) { popUpTo(nav.graph.startDestinationId) { saveState = true }; launchSingleTop = true; restoreState = true } }, icon = { Icon(listOf(Icons.Outlined.QrCodeScanner, Icons.Outlined.Place, Icons.Outlined.ShoppingCart, Icons.Outlined.Settings)[i], titles[i]) }, label = { Text(titles[i]) })
            } }
        }
    }) { padding ->
        NavHost(nav, "scanner", Modifier.padding(padding).consumeWindowInsets(padding)) {
            composable("assistant") { AssistantScreen(vm) }
            composable("scanner") {
                Scanner(vm, state, { nav.navigate("map") }) {
                    val r = state.result
                    if (r != null && RecognitionPolicy.decide(r) != Decision.CLARIFY) {
                        val material = when (r.category) {
                            WasteCategory.PAPER -> if ("картон" in r.material.lowercase()) "картон" else "бумагу"
                            WasteCategory.GLASS -> "стекло"
                            WasteCategory.METAL -> "металл"
                            WasteCategory.PLASTIC -> "пластик"
                            else -> r.material
                        }
                        vm.ask("Как сдать " + material + "?", false)
                    }
                    nav.navigate("assistant") { launchSingleTop = true }
                }
            }
            composable("connection") { ConnectionSettings(vm, state) { nav.popBackStack() } }
            composable("map") { MapScreen(vm) }
            composable("shop") { Shop(vm) }
            composable("profile") { Profile(vm, state, { nav.navigate(it) }) }
            composable("events") { Events(vm) }
            composable("history") { Page("История сканирований") { if (state.scans.isEmpty()) Text("Здесь появятся ваши распознавания."); state.scans.forEach { scan -> Card(Modifier.fillMaxWidth().clickable { vm.open(scan); nav.navigate("scanner") }) { Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { AsyncImage(File(scan.photo), scan.result.name, Modifier.size(64.dp)); Column(Modifier.padding(start = 12.dp)) { Text(scan.result.name, fontWeight = FontWeight.Bold); Text(if (scan.sorted) "Вы отметили: отсортировано" else "${(scan.result.confidence * 100).toInt()}% уверенности") } } }; }; if (state.scans.isNotEmpty()) OutlinedButton(onClick = vm::clear) { Text("Удалить историю и фотографии") } } }
            composable("categories") { Categories(vm) }
            composable("privacy") { Page("Конфиденциальность") { Text("Чат помощника обрабатывается на устройстве. Последние 40 вопросов и ответов хранятся в памяти до очистки чата или завершения сеанса."); Text("Фото хранятся в приватной папке приложения. Выбранная фотография, регион и ответы отправляются на настроенный сервер только после согласия и нажатия «Распознать». Сервер может передать фото AI-провайдеру. Перед подключением сервера ознакомьтесь с его политикой обработки данных."); Text("Геолокация используется по нажатию кнопки на карте. Карта загружает тайлы OpenStreetMap: поставщик получает IP-адрес и область карты. Ссылки открываются во внешних приложениях. Облачная авторизация и рекламные сети не подключены."); Text("Удалите историю кнопкой в разделе истории. Системное удаление данных приложения удаляет все настройки и фото. Для публикации оператор сервера должен дополнить эту политику сроками хранения, контактами и реквизитами.") } }
        }
    }
}
@Composable fun Page(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold); content(); Spacer(Modifier.height(12.dp)) }
}
@Composable fun Note(text: String) { Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(20.dp)) { Text(text, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium) } }
@Composable fun Scanner(vm: EcoViewModel, state: UiState, map: () -> Unit, assistant: () -> Unit) {
    val context = LocalContext.current
    var cameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> cameraUri?.let { value ->
        if (ok) vm.photo(Uri.parse(value), true)
        else runCatching { context.contentResolver.delete(Uri.parse(value), null, null) }
        cameraUri = null
    } }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { uri -> vm.photo(uri) } }
    var confirmUpload by rememberSaveable { mutableStateOf(false) }
    val connected = remember(state.revision) { vm.setting("endpoint").isNotBlank() }
    fun takePhoto() {
            val folder = File(context.filesDir, "photos").apply { mkdirs() }; val file = File.createTempFile("camera_", ".jpg", folder)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file); cameraUri = uri.toString()
            runCatching { camera.launch(uri) }.onFailure { file.delete(); vm.message("Не удалось открыть камеру. Выберите фото из галереи.") }
    }
    fun pickPhoto() {
        gallery.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    Page("Что это за предмет?") {
        if (state.photo == null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.CenterFocusStrong, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("Один предмет на фото", fontWeight = FontWeight.SemiBold)
                    Text("По возможности снимите маркировку.", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Button(enabled = !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), onClick = ::takePhoto) { Icon(Icons.Outlined.PhotoCamera, null); Spacer(Modifier.width(8.dp)); Text("Сфотографировать") }
            OutlinedButton(enabled = !state.busy, modifier = Modifier.fillMaxWidth(), onClick = ::pickPhoto) { Text("Выбрать фото") }
        } else {
            AsyncImage(File(state.photo), "Выбранный предмет", Modifier.fillMaxWidth().height(176.dp))
            Button(enabled = !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), onClick = {
                when {
                    !connected -> vm.recognize()
                    vm.setting("consent") != "true" -> confirmUpload = true
                    else -> vm.recognize()
                }
            }) { Text(if (connected) "Распознать фото" else "Распознать на устройстве") }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton(enabled = !state.busy, onClick = ::takePhoto) { Icon(Icons.Outlined.PhotoCamera, "Переснять") }
                IconButton(enabled = !state.busy, onClick = ::pickPhoto) { Icon(Icons.Outlined.PhotoLibrary, "Заменить фото") }
                IconButton(enabled = !state.busy, onClick = vm::remove) { Icon(Icons.Outlined.DeleteOutline, "Удалить фото") }
            }
        }
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        FilledTonalButton(onClick = assistant, enabled = !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
            Icon(Icons.Outlined.ChatBubbleOutline, null)
            Spacer(Modifier.width(8.dp))
            Text(if (state.result == null) "Спросить ИИ-помощника" else "Как сортировать этот предмет?")
        }
        state.result?.let { ResultCard(it, vm, map, state) }
    }
    if (confirmUpload) {
        AlertDialog(
            onDismissRequest = { confirmUpload = false },
            title = { Text("Отправить фото для распознавания?") },
            text = { Text("Фото будет отправлено на настроенный сервер и AI-провайдеру. Координаты не отправляются. Согласие можно отозвать в настройках.") },
            confirmButton = { TextButton(onClick = { confirmUpload = false; vm.save("consent", "true"); vm.recognize() }) { Text("Разрешить") } },
            dismissButton = { TextButton(onClick = { confirmUpload = false }) { Text("Отмена") } }
        )
    }
}
@Composable fun ResultCard(result: Recognition, vm: EcoViewModel, map: () -> Unit, state: UiState) {
    val decision = RecognitionPolicy.decide(result.copy(verified = result.verified && result.region.equals(vm.setting("region"), ignoreCase = true)))
    var answer by rememberSaveable(result.name) { mutableStateOf("") }
    Card { Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (decision == Decision.CLARIFY) "Нужно уточнение" else result.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Уверенность: ${(result.confidence.coerceIn(0.0, 1.0) * 100).toInt()}%")
        when (decision) {
            Decision.CLARIFY -> {
                Text("Не удалось уверенно определить предмет. Сделайте более чёткое фото или снимите маркировку с другой стороны.")
                (result.questions.ifEmpty { listOf("Какой это материал?", "Есть ли маркировка переработки?", "Есть ли остатки содержимого или разные материалы?") }).forEach { Text("• $it") }
                if (vm.setting("endpoint").isNotBlank()) {
                    OutlinedTextField(answer, { answer = it }, label = { Text("Ваши ответы") }, modifier = Modifier.fillMaxWidth())
                Button(enabled = answer.isNotBlank() && !state.busy, onClick = { vm.recognize(answer) }) { Text("Уточнить распознавание") }
                }
            }
            Decision.LOCAL_RULES_MISSING -> {
                if (result.region == "offline" && !result.verified) {
                    Text("Локальная модель • " + (result.category?.title ?: "Материал не определён"))
                    Text(result.instruction)
                    if (result.preparation.isNotBlank()) {
                        Text("Как хранить до сдачи", fontWeight = FontWeight.Bold)
                        Text(result.preparation)
                    }
                    if (result.source.isNotBlank()) Link("Справочник Собиратора", result.source)
                } else {
                Text("Материал: ${result.material}")
                Text(if (vm.setting("region").isBlank()) "Для инструкции по сортировке укажите город в настройках и повторите скан." else "Для этого предмета нет подтверждённых местных правил.")
                TextButton(onClick = map) { Text("Открыть карту") }
                }
            }
            else -> {
                val cat = result.category!!
                Surface(color = categoryColor(vm, cat).copy(alpha = .18f), shape = RoundedCornerShape(16.dp)) { Text("${cat.symbol}  ${if (decision == Decision.SPECIAL) "Неперерабатываемые или специальные отходы" else cat.title}", Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge) }
                Text("Материал: ${result.material}")
                Text(result.instruction)
                if (result.preparation.isNotBlank()) Text("Подготовка: ${result.preparation}")
                Link("Источник местных правил", result.source)
                Button(onClick = map) { Text("Найти пункт приёма") }
                val sorted = state.scans.any { it.photo == state.photo && it.sorted }
                OutlinedButton(enabled = !sorted, onClick = vm::sorted) { Text(if (sorted) "Отмечено: отсортировано" else "Я правильно отсортировал(а)") }
            }
        }
    } }
}
fun categoryColor(vm: EcoViewModel, cat: WasteCategory): Color = Color(vm.setting("color_${cat.name}").toLongOrNull(16) ?: cat.color)
@Composable fun Categories(vm: EcoViewModel) { Page("Справочник материалов") { Note("Общие ориентиры, а не подтверждение приёма. Точные инструкции доступны только с проверенным источником для вашего города."); WasteCategory.entries.forEach { cat -> Card { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Text("${cat.symbol}  ${cat.title}", color = categoryColor(vm, cat), style = MaterialTheme.typography.titleLarge); Text(cat.description); Text("Примеры: ${cat.examples}"); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(cat.color, 0xFF4F83CC, 0xFF399C77, 0xFFE1AD36, 0xFF9265BB).distinct().forEach { color -> Surface(onClick = { vm.save("color_${cat.name}", color.toString(16)) }, color = Color(color), shape = RoundedCornerShape(20.dp), modifier = Modifier.size(32.dp)) { } } } } } } } }
@Composable fun Link(label: String, url: String) { val c = LocalContext.current; TextButton(onClick = { openLink(c, url) }, enabled = url.startsWith("https://")) { Text(label) } }
fun openLink(context: Context, url: String) { if (url.startsWith("https://") || url.startsWith("geo:") || url.startsWith("mailto:") || url.startsWith("android.settings")) runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }

@Composable fun Profile(vm: EcoViewModel, state: UiState, navigate: (String) -> Unit) {
    val context = LocalContext.current
    fun reminders(enabled: Boolean) { vm.save("reminders", enabled.toString()); eco.ai.data.ReminderWorker.schedule(context, enabled) }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> reminders(granted); if (!granted) vm.message("Уведомления не разрешены. Разрешение можно изменить в Android.") }
    var region by rememberSaveable { mutableStateOf(vm.setting("region")) }
    val sorted = state.scans.count { it.sorted }
    Page("Настройки") {
        OutlinedButton(onClick = { navigate("connection") }, modifier = Modifier.fillMaxWidth()) { Text("Сервер и отправка фото") }
        OutlinedTextField(region, { region = it }, label = { Text("Город для правил сортировки") }, supportingText = { Text("Необязательно для сканирования") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        TextButton(onClick = { vm.save("region", region.trim()); vm.message("Регион сохранён") }) { Text("Сохранить город") }
        Card { Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Text("${state.scans.count { it.result.confidence >= .8 }} распознано · $sorted отсортировано", style = MaterialTheme.typography.titleLarge); Text("Использовано пунктов: ${vm.repository.visitedIds().size}"); Text("Статистика по последним 200 записям. Неуверенные результаты не считаются распознанными."); WasteCategory.entries.forEach { cat -> val n = state.scans.count { it.result.category == cat && it.sorted }; if (n > 0) Text("${cat.title}: $n") } } }
        Text("Достижения", style = MaterialTheme.typography.titleLarge)
        listOf(1, 10, 50, 100).forEach { count -> Text("${if (sorted >= count) "★" else "☆"} $count отсортированных предметов") }
        Text("${if (vm.setting("eventAttended") == "true") "★" else "☆"} Участие в экологическом мероприятии")
        Text("Оформление", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("system" to "Авто", "light" to "Светлая", "dark" to "Тёмная").forEach { (key, label) -> FilterChip(vm.setting("theme", "system") == key, { vm.save("theme", key) }, { Text(label) }) } }
        Text("Язык интерфейса: русский. Другие локализации пока не включены.")
        OutlinedButton(onClick = { context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }) { Text("Разрешения геолокации в Android") }
        Toggle("Показывать рекламные предложения", vm.setting("ads") == "true") { vm.save("ads", it.toString()) }
        Toggle("Ежедневное напоминание о сортировке", vm.setting("reminders") == "true") { enabled -> if (enabled && android.os.Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS) else reminders(enabled) }
        Text("Время доставки определяет Android. Отдельные уведомления о мероприятиях требуют серверного сервиса.")
        TextButton(onClick = { navigate("history") }) { Text("История сканирований") }
        TextButton(onClick = { navigate("map") }) { Text("Избранные пункты приёма (${vm.repository.favoriteIds().size})") }
        TextButton(onClick = { navigate("categories") }) { Text("Категории и цвета") }
        TextButton(onClick = { navigate("events") }) { Text("Экологические мероприятия") }
        TextButton(onClick = { navigate("privacy") }) { Text("Политика конфиденциальности") }
        Text("EcoAI 1.0 • Помощник по сортировке. Статистика основана на ваших отметках, без расчётов предотвращённых выбросов.")
        Text("Обратная связь: контакт оператора отображается после подключения сервера.")
    }
}
@Composable private fun ConnectionSettings(vm: EcoViewModel, state: UiState, back: () -> Unit) {
    var address by rememberSaveable { mutableStateOf(vm.setting("endpoint")) }
    val consent = remember(state.revision) { vm.setting("consent") == "true" }
    Page("Подключение EcoAI") {
        Text("Укажите HTTPS-адрес развёрнутого сервера EcoAI. Если сервер ещё не развёрнут, потребуется настроить его отдельно.")
        OutlinedTextField(address, { address = it }, label = { Text("Адрес сервера") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Button(onClick = {
            val value = address.trim().trimEnd('/')
            if (value.isNotEmpty() && (Uri.parse(value).scheme != "https" || Uri.parse(value).host.isNullOrBlank())) vm.message("Введите полный HTTPS-адрес.")
            else {
                if (value != vm.setting("endpoint")) vm.save("consent", "false")
                vm.save("endpoint", value)
                back()
            }
        }) { Text("Сохранить") }
        if (consent) TextButton(onClick = { vm.save("consent", "false") }) { Text("Отозвать согласие на отправку фото") }
    }
}
@Composable fun Toggle(text: String, value: Boolean, change: (Boolean) -> Unit) { Row(verticalAlignment = Alignment.CenterVertically) { Text(text, Modifier.weight(1f)); Switch(value, change) } }
