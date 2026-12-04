package eco.ai.core

enum class WasteCategory(val title: String, val color: Long, val symbol: String, val description: String, val examples: String) {
    PAPER("Бумага и картон", 0xFF4F83CC, "▤", "Сухие и чистые бумага и картон. Условия приёма уточняйте у оператора.", "Коробка, газета, офисная бумага"),
    PLASTIC("Пластик", 0xFFE1AD36, "♳", "Проверьте код материала и список принимаемых видов пластика.", "Бутылка PET, флакон HDPE"),
    GLASS("Стекло", 0xFF399C77, "◉", "Тару сдавайте отдельно от керамики, зеркал и ламп.", "Банка, стеклянная бутылка"),
    METAL("Металл", 0xFF82939F, "▣", "Уточните приём стали и алюминия. Баллоны требуют отдельной проверки.", "Консервная банка, алюминиевая банка"),
    ORGANIC("Органические отходы", 0xFF947246, "❧", "Компостирование возможно только при подходящих условиях и правилах оператора.", "Очистки овощей, растительные остатки"),
    MIXED("Смешанные отходы", 0xFF7B8090, "◌", "Проверьте, нет ли в составе опасных компонентов.", "Остаточные бытовые отходы"),
    ELECTRONICS("Электроника и батарейки", 0xFF9265BB, "ϟ", "Нужен специализированный приём. Не помещайте батарейки в обычный контейнер.", "Телефон, аккумулятор, батарейка"),
    HAZARDOUS("Опасные отходы", 0xFFD45D59, "!", "Не вскрывайте и не смешивайте. Обратитесь к специализированному оператору.", "Ртутная лампа, растворитель"),
    TEXTILE("Одежда и текстиль", 0xFFD480A4, "♧", "Повторное использование и переработка имеют разные условия приёма.", "Одежда, домашний текстиль"),
    SPECIAL("Специальные отходы", 0xFFE07C42, "◇", "Обычный контейнер для вторсырья может не подходить. Нужна проверка местных условий.", "Шины, многослойная упаковка")
}

data class Recognition(
    val name: String, val material: String, val confidence: Double,
    val category: WasteCategory?, val instruction: String, val preparation: String,
    val questions: List<String>, val source: String, val region: String,
    val verified: Boolean, val special: Boolean = false
)
enum class Decision { SUCCESS, CLARIFY, LOCAL_RULES_MISSING, SPECIAL }
object RecognitionPolicy {
    fun decide(r: Recognition): Decision = when {
        !r.confidence.isFinite() || r.confidence !in 0.0..1.0 || r.confidence < 0.8 -> Decision.CLARIFY
        !r.verified || !r.source.startsWith("https://") -> Decision.LOCAL_RULES_MISSING
        r.category == null -> Decision.CLARIFY
        r.special || r.category in setOf(WasteCategory.HAZARDOUS, WasteCategory.ELECTRONICS, WasteCategory.SPECIAL) -> Decision.SPECIAL
        else -> Decision.SUCCESS
    }
}
data class CollectionPoint(val id: String, val name: String, val address: String, val latitude: Double, val longitude: Double, val categories: Set<WasteCategory>, val hours: String, val contact: String, val source: String, val verifiedAt: String, val specialized: Boolean)
data class EcoEvent(val id: String, val name: String, val date: String, val place: String, val description: String, val organizer: String, val url: String, val image: String)
data class Product(val name: String, val description: String, val price: String, val url: String, val image: String, val demo: Boolean)
