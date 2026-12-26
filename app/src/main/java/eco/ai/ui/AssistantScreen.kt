package eco.ai.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import eco.ai.core.*

data class Exchange(val question: String, val answer: Advice)

@Composable
fun AssistantScreen(vm: EcoViewModel) {
    var draft by rememberSaveable { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val list = rememberLazyListState()
    fun send(text: String) {
        if (text.isBlank()) return
        keyboard?.hide()
        vm.ask(text)
        draft = ""
    }
    LaunchedEffect(vm.chat.size, vm.chat.lastOrNull()) {
        if (vm.chat.isNotEmpty()) list.scrollToItem(vm.chat.size)
    }
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Справочник на устройстве", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { vm.chat.clear(); draft = "" }, enabled = vm.chat.isNotEmpty()) { Text("Очистить") }
        }
        LazyColumn(Modifier.weight(1f), state = list, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Note("Что хотите сдать? Назовите предмет и материал. Я подскажу, как его подготовить. Местные условия уточните у пункта приёма.")
            }
            items(vm.chat) { turn ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(Modifier.align(Alignment.End).padding(start = 32.dp), color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(18.dp)) {
                        Text(turn.question,Modifier.padding(14.dp))
                    }
                    Surface(Modifier.padding(end = 16.dp), color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(14.dp)) {
                            Text(turn.answer.text)
                            turn.answer.source?.let { Link("Справочник Собиратора",it) }
                        }
                    }
                }
            }
        }
        val prompts = if (vm.chat.lastOrNull()?.answer?.topic != null)
            listOf("Как хранить?", "Где сдать?", "Батарейки", "Коробка от пиццы")
        else listOf("С чего начать?", "Коробка от пиццы", "Батарейки", "Пластиковая бутылка", "Пакет от молока")
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            prompts.forEach { prompt -> SuggestionChip(onClick = { send(prompt) }, label = { Text(prompt) }) }
        }
        OutlinedTextField(
            value = draft, onValueChange = { draft = it.take(400) },
            placeholder = { Text("Вопрос о сортировке") }, shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp), maxLines = 3,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send(draft) }),
            trailingIcon = {
                IconButton(enabled = draft.isNotBlank(), onClick = { send(draft) }) {
                    Icon(Icons.Outlined.Send, "Отправить")
                }
            }
        )
    }
}
