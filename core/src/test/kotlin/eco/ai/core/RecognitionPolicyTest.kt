package eco.ai.core
import kotlin.test.*
class RecognitionPolicyTest {
    private fun result(confidence: Double = .95, verified: Boolean = true, category: WasteCategory? = WasteCategory.PLASTIC) = Recognition("Бутылка", "PET", confidence, category, "", "", emptyList(), "https://operator.example/rules", "Город", verified)
    @Test fun uncertainNeverGetsCategoryInstructions() { assertEquals(Decision.CLARIFY, RecognitionPolicy.decide(result(.79))) }
    @Test fun missingLocalRulesNeverBecomesSuccess() { assertEquals(Decision.LOCAL_RULES_MISSING, RecognitionPolicy.decide(result(verified = false))) }
    @Test fun specialIsSeparate() { assertEquals(Decision.SPECIAL, RecognitionPolicy.decide(result(category = WasteCategory.ELECTRONICS))) }
    @Test fun invalidConfidenceRejected() { listOf(Double.NaN, -1.0, 2.0).forEach { assertEquals(Decision.CLARIFY, RecognitionPolicy.decide(result(it))) } }
    @Test fun confirmedWorks() { assertEquals(Decision.SUCCESS, RecognitionPolicy.decide(result())) }
    @Test fun unknownRulesAreDistinctFromUncertainObject() { assertEquals(Decision.LOCAL_RULES_MISSING, RecognitionPolicy.decide(result(verified = false, category = null))) }
    @Test fun insecureRuleSourceIsRejected() { assertEquals(Decision.LOCAL_RULES_MISSING, RecognitionPolicy.decide(result().copy(source = "http://example.org"))) }
}
