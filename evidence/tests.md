# Проверка Android-модуля core

Код [7a316e7](https://github.com/flexxymain234-hub/EcoAI/commit/7a316e71f7655f5dbce04d88259bb3e09bbf654a). Повторная проверка из корня ветки main — `./gradlew :core:test --rerun-tasks`. Результаты извлечены из XML-отчётов Gradle.

| Набор | Тест | Статус |
|---|---|---|
| RecognitionPolicyTest | specialIsSeparate() | Пройден |
| RecognitionPolicyTest | missingLocalRulesNeverBecomesSuccess() | Пройден |
| RecognitionPolicyTest | insecureRuleSourceIsRejected() | Пройден |
| RecognitionPolicyTest | invalidConfidenceRejected() | Пройден |
| RecognitionPolicyTest | unknownRulesAreDistinctFromUncertainObject() | Пройден |
| RecognitionPolicyTest | uncertainNeverGetsCategoryInstructions() | Пройден |
| RecognitionPolicyTest | confirmedWorks() | Пройден |
| SortingAssistantTest | exceptions() | Пройден |
| SortingAssistantTest | topics() | Пройден |
| SortingAssistantTest | followUp() | Пройден |
| SortingAssistantTest | clarification() | Пройден |
