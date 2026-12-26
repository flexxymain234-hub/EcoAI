package eco.ai.data

import android.content.Context
import android.net.Uri
import eco.ai.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.*
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import android.graphics.Bitmap
import android.graphics.BitmapFactory

data class Scan(val id: String, val photo: String, val result: Recognition, val sorted: Boolean)
class Repository(private val context: Context) {
    private val prefs = context.getSharedPreferences("ecoai", Context.MODE_PRIVATE)
    private val client = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    fun setting(key: String, fallback: String = "") = prefs.getString(key, fallback) ?: fallback
    fun save(key: String, value: String) { prefs.edit().putString(key, value).apply() }
    fun api(): String {
        val value = setting("endpoint").trim().trimEnd('/')
        require(value.startsWith("https://")) { "Сервер EcoAI не подключён. Укажите его HTTPS-адрес в профиле." }
        return value
    }
    suspend fun request(path: String): JSONObject = withContext(Dispatchers.IO) {
        client.newCall(Request.Builder().url(api() + path).build()).execute().use {
            check(it.isSuccessful) { "Сервер недоступен: HTTP ${it.code}" }
            JSONObject(it.body?.string() ?: error("Пустой ответ сервера"))
        }
    }
    suspend fun importPhoto(uri: Uri): String = withContext(Dispatchers.IO) {
        val folder = File(context.filesDir, "photos").apply { mkdirs() }
        val file = File(folder, "${System.currentTimeMillis()}.jpg")
        try {
            context.contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use { out ->
                val bytes = ByteArray(8192); var total = 0
                while (true) { val n = input.read(bytes); if (n < 0) break; total += n; require(total <= 15 * 1024 * 1024) { "Выберите фото до 15 МБ" }; out.write(bytes, 0, n) }
            } }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Изображение повреждено или формат не поддерживается" }
            var sample = 1
            while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
            val bitmap = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample }) ?: error("Не удалось открыть фото")
            val orientation = runCatching { androidx.exifinterface.media.ExifInterface(file.absolutePath).getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)
            val matrix = android.graphics.Matrix().apply { when (orientation) {
                2 -> setScale(-1f, 1f); 3 -> setRotate(180f); 4 -> setScale(1f, -1f)
                5 -> { setRotate(90f); postScale(-1f, 1f) }; 6 -> setRotate(90f)
                7 -> { setRotate(-90f); postScale(-1f, 1f) }; 8 -> setRotate(-90f)
            } }
            val normalized = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            file.outputStream().use { normalized.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            if (normalized !== bitmap) normalized.recycle(); bitmap.recycle()
            file.absolutePath
        } catch (e: Exception) { file.delete(); throw e }
    }
    suspend fun recognize(photo: String, answers: String): Recognition = withContext(Dispatchers.IO) {
        if (setting("endpoint").isBlank()) return@withContext classify(context, photo)
        check(setting("consent") == "true")
        val base = api()
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("region", setting("region"))
            .addFormDataPart("answers", answers)
            .addFormDataPart("photo", "photo.jpg", File(photo).readBytes().toRequestBody(null)) .build()
        client.newCall(Request.Builder().url("$base/v1/recognize").post(body).build()).execute().use {
            check(it.isSuccessful) { when (it.code) { 503 -> "AI на сервере не настроен. Оператору нужно добавить ключ и модель."; 502 -> "AI-сервис временно недоступен. Попробуйте позже."; 429 -> "Слишком много запросов. Подождите минуту."; else -> "Не удалось выполнить распознавание: HTTP ${it.code}. Попробуйте позже." } }
            decode(JSONObject(it.body?.string() ?: error("Пустой ответ")))
        }
    }
    fun decode(j: JSONObject) = Recognition(j.getString("name"), j.getString("material"), j.getDouble("confidence"), WasteCategory.entries.find { it.name == j.optString("category") }, j.optString("instruction"), j.optString("preparation"), j.optJSONArray("questions").strings(), j.optString("source"), j.optString("region"), j.optBoolean("verified"), j.optBoolean("special"))
    private fun encode(r: Recognition) = JSONObject().put("name", r.name).put("material", r.material).put("confidence", r.confidence).put("category", r.category?.name).put("instruction", r.instruction).put("preparation", r.preparation).put("questions", JSONArray(r.questions)).put("source", r.source).put("region", r.region).put("verified", r.verified).put("special", r.special)
    fun history(): List<Scan> = runCatching { val a = JSONArray(setting("history", "[]")); (0 until a.length()).map { val j = a.getJSONObject(it); Scan(j.getString("id"), j.getString("photo"), decode(j.getJSONObject("result")), j.getBoolean("sorted")) } }.getOrDefault(emptyList())
    fun writeHistory(scans: List<Scan>) { scans.drop(200).forEach { File(it.photo).delete() }; save("history", JSONArray().apply { scans.take(200).forEach { put(JSONObject().put("id", it.id).put("photo", it.photo).put("result", encode(it.result)).put("sorted", it.sorted)) } }.toString()) }
    fun clearHistory() { history().forEach { File(it.photo).delete() }; save("history", "[]") }
    fun favoriteIds() = setting("favorites").split('|').filter { it.isNotBlank() }.toSet()
    fun toggleFavorite(id: String) { val ids = favoriteIds().toMutableSet(); if (!ids.add(id)) ids.remove(id); save("favorites", ids.joinToString("|")) }
    fun visitedIds() = setting("visited").split('|').filter { it.isNotBlank() }.toSet()
    fun visit(id: String) { save("visited", (visitedIds() + id).joinToString("|")) }
}
fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { getString(it) }
