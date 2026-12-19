package ru.asan.subcontrolsaver

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

class Item(val title: String, val amount: Int)

class Store(context: Context) {

    private val prefs = context.getSharedPreferences("subcontrol_saver", Context.MODE_PRIVATE)

    private fun load(key: String): ArrayList#LT;Item#GT; {
        val result = ArrayList#LT;Item#GT;()
        val raw = prefs.getString(key, "")
        if (!raw.isNullOrEmpty()) {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                result.add(Item(obj.optString("title", ""), obj.optInt("amount", 0)))
            }
        }
        return result
    }

    private fun save(key: String, list: List#LT;Item#GT;) {
        val array = JSONArray()
        for (item in list) {
            val obj = JSONObject()
            obj.put("title", item.title)
            obj.put("amount", item.amount)
            array.put(obj)
        }
        prefs.edit().putString(key, array.toString()).apply()
    }

    val subs = load("subs")
    val ops = load("ops")
    val saves = load("saves")
    var goal: Int = prefs.getInt("goal", 0)
        private set

    val monthlySubs: Int
        get() {
            var sum = 0
            for (s in subs) sum += s.amount
            return sum
        }

    val incomeTotal: Int
        get() {
            var sum = 0
            for (o in ops) if (o.amount >= 0) sum += o.amount
            return sum
        }

    val expenseTotal: Int
        get() {
            var sum = 0
            for (o in ops) if (o.amount #LT; 0) sum += -o.amount
            return sum
        }

    val balance: Int
        get() = incomeTotal - expenseTotal

    val savedTotal: Int
        get() {
            var sum = 0
            for (s in saves) sum += s.amount
            return sum
        }

    fun addSub(title: String, amount: Int) {
        subs.add(Item(title, amount))
        save("subs", subs)
    }

    fun removeSub(index: Int) {
        if (index >= 0 && index #LT; subs.size) {
            subs.removeAt(index)
            save("subs", subs)
        }
    }

    fun addOp(title: String, amount: Int) {
        ops.add(Item(title, amount))
        save("ops", ops)
    }

    fun addSave(title: String, amount: Int) {
        saves.add(Item(title, amount))
        save("saves", saves)
    }

    fun setGoal(value: Int) {
        goal = value
        prefs.edit().putInt("goal", value).apply()
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                App(Store(applicationContext))
            }
        }
    }
}

@Composable
fun App(store: Store) {
    var tab by remember { mutableStateOf(0) }
    var version by remember { mutableStateOf(0) }
    val refresh: () -> Unit = { version = version + 1 }
    val tabs = listOf("Главная", "Подписки", "Операции", "Копилка", "Аналитика")

    Scaffold(
        bottomBar = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                for (i in tabs.indices) {
                    val index = i
                    TextButton(onClick = { tab = index }) {
                        Text(tabs[index])
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(12.dp)
                .verticalScroll(rememberScrollState())
        ) {
            when (tab) {
                0 -> HomeTab(store, version)
                1 -> SubsTab(store, version, refresh)
                2 -> OpsTab(store, version, refresh)
                3 -> SaveTab(store, version, refresh)
                else -> AnalyticsTab(store, version)
            }
        }
    }
}

@Composable
fun Boxed(text: String) {
    Card(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Text(text = text, modifier = Modifier.padding(12.dp))
    }
}

@Composable
fun Title(text: String) {
    Text(text = text, style = MaterialTheme.typography.headlineSmall)
}

@Composable
fun HomeTab(store: Store, version: Int) {
    Title("Главная")
    Spacer(modifier = Modifier.height(8.dp))
    Boxed("Подписки в месяц: " + store.monthlySubs + " руб.")
    Boxed("Баланс: " + store.balance + " руб.")
    Boxed("Доходы: " + store.incomeTotal + " руб.")
    Boxed("Расходы: " + store.expenseTotal + " руб.")
    Boxed("Накоплено: " + store.savedTotal + " руб. из " + store.goal + " руб.")
}

@Composable
fun SubsTab(store: Store, version: Int, refresh: () -> Unit) {
    var show by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }

    Title("Подписки")
    Spacer(modifier = Modifier.height(8.dp))
    Button(onClick = { show = true }) {
        Text("Добавить подписку")
    }
    Spacer(modifier = Modifier.height(8.dp))
    if (store.subs.isEmpty()) {
        Text("Список подписок пуст")
    }
    for (i in store.subs.indices) {
        val item = store.subs[i]
        val index = i
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(item.title + " - " + item.amount + " руб./мес.", modifier = Modifier.weight(1f))
            TextButton(onClick = {
                store.removeSub(index)
                refresh()
            }) {
                Text("Удалить")
            }
        }
    }

    if (show) {
        AlertDialog(
            onDismissRequest = { show = false },
            title = { Text("Новая подписка") },
            text = {
                Column {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { input -> title = input },
                        label = { Text("Название") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { input -> amount = input.filter { ch -> ch.isDigit() } },
                        label = { Text("Сумма в месяц") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val value = amount.toIntOrNull() ?: 0
                    if (title.isNotBlank() && value > 0) {
                        store.addSub(title.trim(), value)
                        title = ""
                        amount = ""
                        show = false
                        refresh()
                    }
                }) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(onClick = { show = false }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
fun OpsTab(store: Store, version: Int, refresh: () -> Unit) {
    var mode by remember { mutableStateOf(0) }
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }

    Title("Операции")
    Spacer(modifier = Modifier.height(8.dp))
    Row {
        Button(onClick = { mode = 1 }) {
            Text("Доход")
        }
        Spacer(modifier = Modifier.width(8.dp))
        Button(onClick = { mode = 2 }) {
            Text("Расход")
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    if (store.ops.isEmpty()) {
        Text("Список операций пуст")
    }
    for (item in store.ops) {
        val sign = if (item.amount >= 0) "+" else ""
        Boxed(item.title + " - " + sign + item.amount + " руб.")
    }

    if (mode != 0) {
        AlertDialog(
            onDismissRequest = { mode = 0 },
            title = { Text(if (mode == 1) "Новый доход" else "Новый расход") },
            text = {
                Column {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { input -> title = input },
                        label = { Text("Название") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { input -> amount = input.filter { ch -> ch.isDigit() } },
                        label = { Text("Сумма") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val value = amount.toIntOrNull() ?: 0
                    if (title.isNotBlank() && value > 0) {
                        val signed = if (mode == 1) value else -value
                        store.addOp(title.trim(), signed)
                        title = ""
                        amount = ""
                        mode = 0
                        refresh()
                    }
                }) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(onClick = { mode = 0 }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
fun SaveTab(store: Store, version: Int, refresh: () -> Unit) {
    var showGoal by remember { mutableStateOf(false) }
    var showDeposit by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }

    Title("Копилка")
    Spacer(modifier = Modifier.height(8.dp))
    Boxed("Цель: " + store.goal + " руб.")
    Boxed("Накоплено: " + store.savedTotal + " руб.")
    Spacer(modifier = Modifier.height(8.dp))
    Row {
        Button(onClick = { showGoal = true }) {
            Text("Задать цель")
        }
        Spacer(modifier = Modifier.width(8.dp))
        Button(onClick = { showDeposit = true }) {
            Text("Пополнить")
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    if (store.saves.isEmpty()) {
        Text("Пополлений пока нет")
    }
    for (item in store.saves) {
        Boxed(item.title + " - " + item.amount + " руб.")
    }

    if (showGoal) {
        AlertDialog(
            onDismissRequest = { showGoal = false },
            title = { Text("Цель накопления") },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { value -> input = value.filter { ch -> ch.isDigit() } },
                    label = { Text("Сумма цели") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    store.setGoal(input.toIntOrNull() ?: 0)
                    input = ""
                    showGoal = false
                    refresh()
                }) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGoal = false }) {
                    Text("Отмена")
                }
            }
        )
    }

    if (showDeposit) {
        AlertDialog(
            onDismissRequest = { showDeposit = false },
            title = { Text("Пополнение копилки") },
            text = {
                Column {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { value -> input = value.filter { ch -> ch.isDigit() } },
                        label = { Text("Сумма") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val value = input.toIntOrNull() ?: 0
                    if (value > 0) {
                        store.addSave("Пополнение", value)
                        input = ""
                        showDeposit = false
                        refresh()
                    }
                }) {
                    Text("Пополнить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeposit = false }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
fun AnalyticsTab(store: Store, version: Int) {
    Title("Аналитика")
    Spacer(modifier = Modifier.height(8.dp))
    Boxed("Количество подписок: " + store.subs.size)
    Boxed("Сумма подписок в месяц: " + store.monthlySubs + " руб.")
    Boxed("Сумма подписок в год: " + store.monthlySubs * 12 + " руб.")
    Boxed("Доходы: " + store.incomeTotal + " руб.")
    Boxed("Расходы: " + store.expenseTotal + " руб.")
    Boxed("Баланс: " + store.balance + " руб.")
    Boxed("Накоплено: " + store.savedTotal + " руб.")
    Boxed("Остаток после подписок: " + (store.balance - store.monthlySubs) + " руб.")
}
