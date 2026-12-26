package eco.ai.core

import kotlin.test.*

class SortingAssistantTest {
    @Test fun topics() {
        mapOf("Куда сдать картон?" to "Картон", "С чего начать?" to "Раздельный сбор",
            "Коробка от пиццы" to "Коробка от пиццы", "Пакет от молока" to "Упаковка для напитков",
            "Куда выбросить батарейку?" to "Батарейки", "Как сдать стекло?" to "Стекло",
            "Пластиковая бутылка" to "Пластик", "Как сдать металл?" to "Металл",
            "Как сдать бумагу?" to "Бумага", "Что делать со старыми джинсами?" to "Одежда",
            "Куда выбросить алюминиевую банку?" to "Металл").forEach { (text, topic) ->
            assertEquals(topic, SortingAssistant.answer(text).topic, text)
        }
    }
    @Test fun clarification() {
        for (q in listOf("Как хранить?", "Куда сдать банку?", "какая погода", "разбитая стеклянная бутылка"))
            assertNull(SortingAssistant.answer(q).topic,q)
    }
    @Test fun exceptions() {
        assertNull(SortingAssistant.answer("Пластиковая бутылка из-под бензина").topic)
        assertNull(SortingAssistant.answer("???", "Картон").topic)
        assertEquals("Пластик", SortingAssistant.answer("PET 1").topic)
        assertEquals("Электроника", SortingAssistant.answer("Куда сдать старый телефон?").topic)
    }
    @Test fun followUp() {
        val first = SortingAssistant.answer("Картон")
        assertContains(SortingAssistant.answer("А как хранить?", first.topic).text, "плоско")
        assertEquals("Батарейки", SortingAssistant.answer("Батарейки", first.topic).topic)
        assertNull(SortingAssistant.answer("Неизвестный материал", first.topic).topic)
    }
}
