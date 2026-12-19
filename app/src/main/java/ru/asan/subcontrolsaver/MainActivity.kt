package ru.asan.subcontrolsaver

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import ru.asan.subcontrolsaver.data.*
import kotlin.math.roundToInt

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("subcontrol_saver", Context.MODE_PRIVATE)
    private var nextId: Long = prefs.getLong("nextId", 1L)

    val subscriptions: MutableList Subscription> = loadList("subs") { Subscription.fromJson(it) }
    val transactions: MutableList Transaction> = loadList("ops") { Transaction.fromJson(it) }
    val savingsGoals: MutableList SavingsGoal> = loadList("goals") { SavingsGoal.fromJson(it) }
    val templates: MutableList ServiceTemplate> = loadList("templates") { ServiceTemplate.fromJson(it) }
    var settings: AppSettings = AppSettings.fromJson(
        runCatching { JSONObject(prefs.getString("settings", "") ?: "") }.getOrDefault(JSONObject())
    ).also { s -> s.currency = prefs.getString("currency", "RUB") ?: "RUB"; s.themeMode = ThemeMode.fromString(prefs.getString("theme", "LIGHT") ?: "LIGHT") }

    private inline fun  MutableList reified loadList(key: String, parse: (JSONObject) -> T): MutableList T {
        val list = mutableListOf()
        val raw = prefs.getString(key, "")
        if (!raw.isNullOrEmpty()) {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) { try { list.add(parse(arr.getJSONObject(i))) } catch (_: Exception) {} }
        }
        return list
    }

    fun saveId() { nextId++; prefs.edit().putLong("nextId", nextId).apply() }
    fun generateId(): Long { val id = nextId; saveId(); return id }

    fun saveSubs() { save("subs", subscriptions) { it.toJson() } }
    fun saveOps() { save("ops", transactions) { it.toJson() } }
    fun saveGoals() { save("goals", savingsGoals) { it.toJson() } }
    fun saveTemplates() { save("templates", templates) { it.toJson() } }
    fun saveSettings() { prefs.edit().putString("currency", settings.currency).putString("theme", settings.themeMode.name).apply() }

    private inline fun  save(key: String, list: List, mapper: (T) -> JSONObject) {
        val arr = JSONArray(); list.forEach { arr.put(mapper(it)) }
        prefs.edit().putString(key, arr.toString()).apply()
    }

    fun addSubscription(name: String, cost: Long, interval: Interval) {
        subscriptions.add(Subscription(generateId(), name, cost, interval, DateUtils.today(), true))
        saveSubs()
    }
    fun removeSubscription(id: Long) { subscriptions.removeAll { it.id == id }; saveSubs() }
    fun updateSubscription(id: Long, name: String, cost: Long, interval: Interval) {
        val idx = subscriptions.indexOfFirst { it.id == id }
        if (idx >= 0) subscriptions[idx] = subscriptions[idx].copy(name = name, cost = cost, interval = interval)
        saveSubs()
    }
    fun toggleSubscription(id: Long) {
        val idx = subscriptions.indexOfFirst { it.id == id }
        if (idx >= 0) subscriptions[idx] = subscriptions[idx].copy(active = !subscriptions[idx].active)
        saveSubs()
    }

    fun addTransaction(title: String, amount: Long, isIncome: Boolean) {
        transactions.add(Transaction(generateId(), title, amount, DateUtils.today(), isIncome))
        saveOps()
    }
    fun removeTransaction(id: Long) { transactions.removeAll { it.id == id }; saveOps() }

    fun addGoal(name: String, target: Long) {
        savingsGoals.add(SavingsGoal(generateId(), name, target, mutableListOf()))
        saveGoals()
    }
    fun removeGoal(id: Long) { savingsGoals.removeAll { it.id == id }; saveGoals() }
    fun addDeposit(goalId: Long, amount: Long) {
        val g = savingsGoals.find { it.id == goalId }
        if (g != null) { g.deposits.add(Deposit(generateId(), amount, DateUtils.today())); saveGoals() }
    }

    fun addTemplate(name: String, cost: Long, interval: Interval) {
        templates.add(ServiceTemplate(generateId(), name, cost, interval))
        saveTemplates()
    }
    fun removeTemplate(id: Long) { templates.removeAll { it.id == id }; saveTemplates() }

    val monthlySubs: Long get() = subscriptions.filter { it.active }.sumOf { it.monthlyEquivalent() }
    val yearlySubs: Long get() = subscriptions.filter { it.active }.sumOf { it.yearlyEquivalent() }
    val income: Long get() = transactions.filter { it.isIncome }.sumOf { it.amount }
    val expenses: Long get() = transactions.filter { !it.isIncome }.sumOf { it.amount }
    val balance: Long get() = income - expenses
    val totalSaved: Long get() = savingsGoals.sumOf { it.savedAmount }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store(applicationContext)
        setContent {
            val dark = store.settings.themeMode == ThemeMode.DARK
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                App(store)
            }
        }
    }
}

@Composable
fun App(store: Store) {
    var tab by remember { mutableStateOf(0) }
    var ver by remember { mutableStateOf(0) }
    val refresh: () -> Unit = { ver++ }
    var showSettings by remember { mutableStateOf(false) }
    val tabs = listOf("Главная", "Подписки", "Операции", "Копилка", "Аналитика")
    val icons = listOf("🏠", "📱", "💳", "🎯", "📊")

    Scaffold(
        topBar = { TopAppBar(title = { Text("SubControl Saver") }, actions = { IconButton(onClick = { showSettings = true }) { Text("⚙") } }) },
        bottomBar = { NavigationBar { tabs.forEachIndexed { i, t -> NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Text(icons[i]) }, label = { Text(t, fontSize = 11.sp) }) } }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(12.dp).verticalScroll(rememberScrollState())) {
            when (tab) {
                0 -> HomeTab(store, ver)
                1 -> SubsTab(store, ver, refresh)
                2 -> OpsTab(store, ver, refresh)
                3 -> SaveTab(store, ver, refresh)
                4 -> AnalyticsTab(store, ver)
            }
        }
        if (showSettings) SettingsDialog(store, onDismiss = { showSettings = false }, onRefresh = refresh)
    }
}

@Composable
fun Card(text: String, sub: String = "", color: Color = MaterialTheme.colorScheme.surfaceVariant) {
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = color)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(sub, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun ItemRow(text: String, sub: String = "", onDelete: (() -> Unit)? = null, onClick: (() -> Unit)? = null, extra: @Composable (() -> Unit)? = null) {
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)) {
        Row(modifier = Modifier.padding(12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text, fontWeight = FontWeight.Medium)
                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            extra?.invoke()
            if (onDelete != null) { TextButton(onClick = onDelete) { Text("✕", color = MaterialTheme.colorScheme.error) } }
        }
    }
}

@Composable
fun HomeTab(store: Store, ver: Int) {
    val cur = store.settings.currency
    Text("Обзор", style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(8.dp))
    Card("Подписки/мес", "${store.monthlySubs} $cur")
    Card("Подписки/год", "${store.yearlySubs} $cur")
    Card("Баланс", "${store.balance} $cur")
    Card("Доходы", "${store.income} $cur")
    Card("Расходы", "${store.expenses} $cur")
    Card("Накоплено", "${store.totalSaved} $cur")
    val upcoming = store.subscriptions.filter { it.active }.sortedBy { it.nextPaymentDate }.take(3)
    if (upcoming.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Text("Ближайшие платежи", style = MaterialTheme.typography.titleMedium)
        upcoming.forEach { s -> ItemRow(s.name, "${DateUtils.formatForDisplay(s.nextPaymentDate)} • ${s.monthlyEquivalent()} $cur/мес") }
    }
}

@Composable
fun SubsTab(store: Store, ver: Int, refresh: () -> Unit) {
    val cur = store.settings.currency
    var showAdd by remember { mutableStateOf(false) }
    var showTemplates by remember { mutableStateOf(false) }
    var editId by remember { mutableStateOf Long?>(null) }
    Text("Подписки", style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { showAdd = true }) { Text("Добавить") }
        OutlinedButton(onClick = { showTemplates = true }) { Text("Шаблоны") }
    }
    Spacer(Modifier.height(8.dp))
    if (store.subscriptions.isEmpty()) Text("Нет подписок", color = MaterialTheme.colorScheme.onSurfaceVariant)
    store.subscriptions.forEach { s ->
        val days = DateUtils.daysUntil(s.nextPaymentDate)
        val status = if (!s.active) "⏸ Пауза" else when { days == 0 -> "⚠ Сегодня"; days in 1..3 -> "⏰ Через $days дн."; else -> "📅 ${DateUtils.formatForDisplay(s.nextPaymentDate)}" }
        ItemRow(s.name, "${s.cost} $cur/${s.interval.label.lowercase()} • ${s.monthlyEquivalent()} $cur/мес • ${s.yearlyEquivalent()} $cur/год • $status",
            onDelete = { store.removeSubscription(s.id); refresh() },
            onClick = { editId = s.id },
            extra = { TextButton(onClick = { store.toggleSubscription(s.id); refresh() }) { Text(if (s.active) "⏸" else "▶") } })
    }
    if (showAdd) AddSubDialog(store, editId = null, onDismiss = { showAdd = false }, onSaved = { refresh(); showAdd = false })
    if (editId != null) AddSubDialog(store, editId = editId, onDismiss = { editId = null }, onSaved = { refresh(); editId = null })
    if (showTemplates) TemplateDialog(store, onDismiss = { showTemplates = false }, onRefresh = refresh)
}

@Composable
fun AddSubDialog(store: Store, editId: Long?, onDismiss: () -> Unit, onSaved: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    var interval by remember { mutableStateOf(Interval.MONTHLY) }
    val existing = editId?.let { id -> store.subscriptions.find { it.id == id } }
    LaunchedEffect(existing) { if (existing != null) { name = existing.name; cost = existing.cost.toString(); interval = existing.interval } }
    var error by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (editId != null) "Редактировать" else "Новая подписка") }, text = {
        Column {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Название") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = cost, onValueChange = { cost = it.filter { c -> c.isDigit() } }, label = { Text("Стоимость") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Interval.entries.forEach { iv -> FilterChip(selected = interval == iv, onClick = { interval = iv }, label = { Text(iv.label) }) }
            }
            if (error.isNotEmpty()) { Spacer(Modifier.height(4.dp)); Text(error, color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = { Button(onClick = {
        val c = cost.toLongOrNull()
        when { name.isBlank() -> error = "Введите название"; c == null || c  0) -> error = "Введите сумму > 0"
            else -> { if (editId != null) store.updateSubscription(editId, name.trim(), c, interval) else store.addSubscription(name.trim(), c, interval); onSaved() } }
    }) { Text("Сохранить") }) }, dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } })
}

@Composable
fun TemplateDialog(store: Store, onDismiss: () -> Unit, onRefresh: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    var interval by remember { mutableStateOf(Interval.MONTHLY) }
    val defaults = listOf(Triple("Netflix", 990L, Interval.MONTHLY), Triple("Яндекс.Плюс", 299L, Interval.MONTHLY), Triple("Spotify", 249L, Interval.MONTHLY))
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Шаблоны сервисов") }, text = {
        Column(modifier = Modifier.widthIn(max = 400.dp)) {
            Text("Быстрые шаблоны:", fontWeight = FontWeight.Bold)
            defaults.forEach { (n, c, iv) -> ItemRow(n, "$c ${store.settings.currency}/${iv.label}", onClick = { store.addSubscription(n, c, iv); onRefresh() }) }
            Divider(Modifier.padding(vertical = 8.dp))
            Text("Свой шаблон:", fontWeight = FontWeight.Bold)
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Название") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = cost, onValueChange = { cost = it.filter { c -> c.isDigit() } }, label = { Text("Стоимость") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { Interval.entries.forEach { iv -> FilterChip(selected = interval == iv, onClick = { interval = iv }, label = { Text(iv.label) }) } }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { val c = cost.toLongOrNull(); if (name.isNotBlank() && c != null && c > 0) { store.addTemplate(name.trim(), c, interval); name = ""; cost = "" } }) { Text("Сохранить") }
            }
            if (store.templates.isNotEmpty()) { Spacer(Modifier.height(8.dp)); Text("Мои шаблоны:"); store.templates.forEach { t -> ItemRow(t.name, "${t.defaultCost} ${store.settings.currency}", onDelete = { store.removeTemplate(t.id); onRefresh() }) } }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } })
}

@Composable
fun OpsTab(store: Store, ver: Int, refresh: () -> Unit) {
    val cur = store.settings.currency
    var showAdd by remember { mutableStateOf(false) }
    var isIncome by remember { mutableStateOf(true) }
    Text("Транзакции", style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(8.dp))
    Card("Доходы", "${store.income} $cur"); Card("Расходы", "${store.expenses} $cur"); Card("Баланс", "${store.balance} $cur")
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { isIncome = true; showAdd = true }) { Text("+ Доход") }
        Button(onClick = { isIncome = false; showAdd = true }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("- Расход") }
    }
    Spacer(Modifier.height(8.dp))
    if (store.transactions.isEmpty()) Text("Нет транзакций")
    store.transactions.sortedByDescending { it.date }.forEach { t ->
        ItemRow(t.title, "${DateUtils.formatForDisplay(t.date)} • ${if (t.isIncome) "+" else "-"}${t.amount} $cur", onDelete = { store.removeTransaction(t.id); refresh() })
    }
    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        var error by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { showAdd = false }, title = { Text(if (isIncome) "Новый доход" else "Новый расход") }, text = { Column {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Название") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = amount, onValueChange = { amount = it.filter { c -> c.isDigit() } }, label = { Text("Сумма") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            if (error.isNotEmpty()) { Text(error, color = MaterialTheme.colorScheme.error) }
        }}, confirmButton = { Button(onClick = {
            val a = amount.toLongOrNull()
            when { name.isBlank() -> error = "Введите название"; a == null || a  0) { store.addTransaction(name.trim(), a, isIncome); showAdd = false; refresh() }
        }) { Text("Сохранить") }) }, dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Отмена") } })
    }
}

@Composable
fun SaveTab(store: Store, ver: Int, refresh: () -> Unit) {
    val cur = store.settings.currency
    var showAdd by remember { mutableStateOf(false) }
    var depositGoal by remember { mutableStateOf Long?>(null) }
    Text("Накопления", style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(8.dp))
    Card("Всего накоплено", "${store.totalSaved} $cur")
    Spacer(Modifier.height(8.dp))
    Button(onClick = { showAdd = true }) { Text("Новая цель") }
    Spacer(Modifier.height(8.dp))
    if (store.savingsGoals.isEmpty()) Text("Нет целей накопления")
    store.savingsGoals.forEach { g ->
        Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(g.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("${g.savedAmount} / ${g.targetAmount} $cur (${(g.progress * 100).roundToInt()}%)")
                LinearProgressIndicator(progress = { g.progress }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { depositGoal = g.id }) { Text("Пополнить") }
                    TextButton(onClick = { store.removeGoal(g.id); refresh() }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                }
                if (g.deposits.isNotEmpty()) { Text("Пополнения:", fontSize = 12.sp); g.deposits.takeLast(5).forEach { d -> Text("• ${d.amount} $cur — ${DateUtils.formatForDisplay(d.date)}", fontSize = 12.sp) } }
            }
        }
    }
    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var target by remember { mutableStateOf("") }
        var error by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { showAdd = false }, title = { Text("Новая цель") }, text = { Column {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Название") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = target, onValueChange = { target = it.filter { c -> c.isDigit() } }, label = { Text("Целевая сумма") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
        }}, confirmButton = { Button(onClick = {
            val t = target.toLongOrNull()
            when { name.isBlank() -> error = "Введите название"; t == null || t  0) { store.addGoal(name.trim(), t); showAdd = false; refresh() }
        }) { Text("Создать") }) }, dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Отмена") } })
    }
    if (depositGoal != null) {
        var amount by remember { mutableStateOf("") }
        val g = store.savingsGoals.find { it.id == depositGoal }
        AlertDialog(onDismissRequest = { depositGoal = null }, title = { Text("Пополнить: ${g?.name ?: ""}") }, text = {
            OutlinedTextField(value = amount, onValueChange = { amount = it.filter { c -> c.isDigit() } }, label = { Text("Сумма") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        }, confirmButton = { Button(onClick = { val a = amount.toLongOrNull(); if (a != null && a > 0) { store.addDeposit(depositGoal!!, a); depositGoal = null; refresh() } }) { Text("Пополнить") }) }, dismissButton = { TextButton(onClick = { depositGoal = null }) { Text("Отмена") } })
    }
}

@Composable
fun AnalyticsTab(store: Store, ver: Int) {
    val cur = store.settings.currency
    Text("Аналитика", style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(12.dp))
    Text("Подписки по стоимости", fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(4.dp))
    if (store.subscriptions.isNotEmpty()) BarChart(store.subscriptions.map { it.name to it.monthlyEquivalent() })
    Spacer(Modifier.height(16.dp))
    Text("Доходы vs Расходы", fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(4.dp))
    BarChart(listOf("Доходы" to store.income, "Расходы" to store.expenses))
    Spacer(Modifier.height(16.dp))
    Text("Цели накопления", fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(4.dp))
    if (store.savingsGoals.isNotEmpty()) BarChart(store.savingsGoals.map { it.name to it.savedAmount })
    Spacer(Modifier.height(16.dp))
    Card("Итого/мес (подписки)", "${store.monthlySubs} $cur")
    Card("Итого/год (подписки)", "${store.yearlySubs} $cur")
    Card("Баланс", "${store.balance} $cur")
    val afterSubs = store.balance - store.monthlySubs
    Card("Баланс - подписки", "${afterSubs} $cur", color = if (afterSubs >= 0) Color(0xFFC8E6C9) else Color(0xFFFFCDD2))
}

@Composable
fun BarChart(data: List Pair>) {
    if (data.isEmpty()) return
    val maxVal = data.maxOf { it.second }.coerceAtLeast(1L)
    val barColor = MaterialTheme.colorScheme.primary
    Column {
        data.forEach { (label, value) ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, modifier = Modifier.width(80.dp), fontSize = 12.sp, maxLines = 1)
                Canvas(modifier = Modifier.weight(1f).height(24.dp)) {
                    val w = (value.toFloat() / maxVal) * size.width
                    drawRoundRect(color = barColor, cornerRadius = CornerRadius(4f, 4f), size = Size(w.coerceAtLeast(4f), size.height))
                }
                Text(" $value", fontSize = 11.sp, modifier = Modifier.width(60.dp))
            }
        }
    }
}

@Composable
fun SettingsDialog(store: Store, onDismiss: () -> Unit, onRefresh: () -> Unit) {
    val currencies = listOf("RUB", "USD", "EUR", "UAH", "KZT", "BYN")
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Настройки") }, text = {
        Column {
            Text("Валюта", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                currencies.forEach { c -> FilterChip(selected = store.settings.currency == c, onClick = { store.settings.currency = c; store.saveSettings(); onRefresh() }, label = { Text(c) }) }
            }
            Spacer(Modifier.height(12.dp))
            Text("Тема", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = store.settings.themeMode == ThemeMode.LIGHT, onClick = { store.settings.themeMode = ThemeMode.LIGHT; store.saveSettings(); onRefresh() }, label = { Text("☀ Светлая") })
                FilterChip(selected = store.settings.themeMode == ThemeMode.DARK, onClick = { store.settings.themeMode = ThemeMode.DARK; store.saveSettings(); onRefresh() }, label = { Text("🌙 Тёмная") })
            }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } })
}
