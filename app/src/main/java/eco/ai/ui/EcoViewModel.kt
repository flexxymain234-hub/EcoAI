package eco.ai.ui
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import eco.ai.core.*
import eco.ai.data.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import android.net.Uri
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class UiState(val photo: String? = null, val result: Recognition? = null, val busy: Boolean = false, val message: String? = null, val scans: List<Scan> = emptyList(), val revision: Int = 0)
class EcoViewModel(app: Application) : AndroidViewModel(app) {
    val chat = androidx.compose.runtime.mutableStateListOf<Exchange>()
    fun ask(text: String, useContext: Boolean = true) {
        val question = text.trim().take(400)
        if (question.isEmpty()) return
        val last = if (useContext) chat.lastOrNull()?.answer?.topic else null
        chat.add(Exchange(question, SortingAssistant.answer(question, last)))
        if (chat.size > 40) chat.removeAt(0)
    }
    val repository = Repository(app)
    private val mutable = MutableStateFlow(UiState(scans = repository.history()))
    val state = mutable.asStateFlow()
    fun setting(key: String, fallback: String = "") = repository.setting(key, fallback)
    fun save(key: String, value: String) { repository.save(key, value); refresh() }
    fun refresh() { mutable.value = mutable.value.copy(scans = repository.history(), revision = mutable.value.revision + 1) }
    fun message(value: String?) { mutable.value = mutable.value.copy(message = value) }
    fun photo(uri: Uri, deleteOriginal: Boolean = false) { viewModelScope.launch { mutable.value = mutable.value.copy(busy = true); try { val path = repository.importPhoto(uri); remove(); mutable.value = mutable.value.copy(photo = path, result = null) } catch (e: Exception) { message(e.message) } finally { if (deleteOriginal) runCatching { getApplication<Application>().contentResolver.delete(uri, null, null) }; mutable.value = mutable.value.copy(busy = false) } } }
    fun remove() { val path = mutable.value.photo; if (repository.history().none { it.photo == path }) path?.let { java.io.File(it).delete() }; mutable.value = mutable.value.copy(photo = null, result = null) }
    fun recognize(answers: String = "") { if (mutable.value.busy) return; val path = mutable.value.photo ?: return
        if (setting("endpoint").isNotBlank() && setting("consent") != "true") { message("Разрешите отправку выбранного фото AI-сервису в профиле."); return }
        viewModelScope.launch { mutable.value = mutable.value.copy(busy = true, message = null)
            try { val raw = repository.recognize(path, answers)
                val region = setting("region")
                val r = raw.copy(verified = raw.verified && region.isNotBlank() && raw.region.equals(region, ignoreCase = true))
                val scans = repository.history().filterNot { it.photo == path }
                repository.writeHistory(listOf(Scan(System.currentTimeMillis().toString(), path, r, false)) + scans)
                mutable.value = mutable.value.copy(result = r, scans = repository.history())
            } catch (e: Exception) { message(e.message ?: "Ошибка сети") }
            mutable.value = mutable.value.copy(busy = false)
        }
    }
    fun open(scan: Scan) { mutable.value = mutable.value.copy(photo = scan.photo, result = scan.result.copy(verified = false)); message("Это запись истории. Повторите распознавание, чтобы проверить актуальные правила.") }
    fun sorted() { val photo = mutable.value.photo; repository.writeHistory(repository.history().map { if (it.photo == photo) it.copy(sorted = true) else it }); refresh() }
    fun clear() { if (mutable.value.busy) { message("Дождитесь окончания текущей операции перед удалением истории."); return }; repository.clearHistory(); mutable.value = UiState(revision = mutable.value.revision + 1) }
    suspend fun content(path: String): JSONObject = repository.request(path)
    fun detectRegion(latitude: Double, longitude: Double, onRegion: (String) -> Unit) {
        viewModelScope.launch {
            val region = withContext(Dispatchers.IO) { runCatching {
                @Suppress("DEPRECATION")
                val address = android.location.Geocoder(getApplication(), java.util.Locale("ru")).getFromLocation(latitude, longitude, 1)?.firstOrNull()
                address?.let { listOfNotNull(it.countryName, it.locality ?: it.subAdminArea).joinToString(", ") }
            }.getOrNull() }
            if (!region.isNullOrBlank()) onRegion(region)
        }
    }
}
