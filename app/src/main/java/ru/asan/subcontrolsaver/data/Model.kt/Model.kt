package ru.asan.subcontrolsaver.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class Interval(val label: String) {
    WEEKLY("Неделя"), MONTHLY("Месяц"), YEARLY("Год");
    companion object {
        fun fromString(s: String): Interval = when (s.uppercase()) {
            "WEEKLY" -> WEEKLY; "YEARLY" -> YEARLY; else -> MONTHLY
        }
    }
}

enum class ThemeMode(val label: String) {
    LIGHT("Светлая"), DARK("Тёмная");
    companion object {
        fun fromString(s: String): ThemeMode = when (s.uppercase()) {
            "DARK" -> DARK; else -> LIGHT
        }
    }
}

data class ServiceTemplate(
    val id: Long, val name: String, val defaultCost: Long, val interval: Interval
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("defaultCost", defaultCost); put("interval", interval.name)
    }
    companion object {
        fun fromJson(o: JSONObject) = ServiceTemplate(
            o.optLong("id"), o.optString("name"), o.optLong("defaultCost"), Interval.fromString(o.optString("interval"))
        )
    }
}

data class Subscription(
    val id: Long, val name: String, val cost: Long, val interval: Interval,
    val nextPaymentDate: String, val active: Boolean, val templateId: Long? = null
) {
    fun monthlyEquivalent(): Long = when (interval) {
        Interval.WEEKLY -> cost * 52L / 12L
        Interval.MONTHLY -> cost
        Interval.YEARLY -> cost / 12L
    }
    fun yearlyEquivalent(): Long = when (interval) {
        Interval.WEEKLY -> cost * 52L
        Interval.MONTHLY -> cost * 12L
        Interval.YEARLY -> cost
    }
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("cost", cost); put("interval", interval.name)
        put("nextPaymentDate", nextPaymentDate); put("active", active)
        if (templateId != null) put("templateId", templateId)
    }
    companion object {
        fun fromJson(o: JSONObject) = Subscription(
            o.optLong("id"), o.optString("name"), o.optLong("cost"), Interval.fromString(o.optString("interval")),
            o.optString("nextPaymentDate"), o.optBoolean("active", true),
            if (o.has("templateId")) o.optLong("templateId") else null
        )
    }
}

data class Transaction(
    val id: Long, val title: String, val amount: Long, val date: String, val isIncome: Boolean
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("title", title); put("amount", amount); put("date", date); put("isIncome", isIncome)
    }
    companion object {
        fun fromJson(o: JSONObject) = Transaction(
            o.optLong("id"), o.optString("title"), o.optLong("amount"), o.optString("date"), o.optBoolean("isIncome")
        )
    }
}

data class Deposit(val id: Long, val amount: Long, val date: String) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("amount", amount); put("date", date)
    }
    companion object {
        fun fromJson(o: JSONObject) = Deposit(o.optLong("id"), o.optLong("amount"), o.optString("date"))
    }
}

data class SavingsGoal(
    val id: Long, val name: String, val targetAmount: Long, val deposits: MutableList Long> = mutableListOf()
) {
    val savedAmount: Long get() = deposits.sumOf { it.amount }
    val progress: Float get() = if (targetAmount > 0) (savedAmount.toFloat() / targetAmount).coerceIn(0f, 1f) else 0f
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("targetAmount", targetAmount)
        val arr = JSONArray(); deposits.forEach { arr.put(it.toJson()) }; put("deposits", arr)
    }
    companion object {
        fun fromJson(o: JSONObject): SavingsGoal {
            val deps = mutableListOf()
            val arr = o.optJSONArray("deposits")
            if (arr != null) for (i in 0 until arr.length()) deps.add(Deposit.fromJson(arr.getJSONObject(i)))
            return SavingsGoal(o.optLong("id"), o.optString("name"), o.optLong("targetAmount"), deps)
        }
    }
}

data class AppSettings(var currency: String = "RUB", var themeMode: ThemeMode = ThemeMode.LIGHT) {
    fun toJson(): JSONObject = JSONObject().apply { put("currency", currency); put("themeMode", themeMode.name) }
    companion object {
        fun fromJson(o: JSONObject) = AppSettings(o.optString("currency", "RUB"), ThemeMode.fromString(o.optString("themeMode")))
    }
}

object DateUtils {
    private val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    fun today(): String = fmt.format(Calendar.getInstance().time)
    fun parse(s: String): Calendar? = try { val c = Calendar.getInstance(); c.time = fmt.parse(s); c } catch (_: Exception) { null }
    fun nextPayment(currentDate: String, interval: Interval): String {
        val c = parse(currentDate) ?: return today()
        when (interval) {
            Interval.WEEKLY -> c.add(Calendar.DAY_OF_YEAR, 7)
            Interval.MONTHLY -> c.add(Calendar.MONTH, 1)
            Interval.YEARLY -> c.add(Calendar.YEAR, 1)
        }
        return fmt.format(c.time)
    }
    fun formatForDisplay(s: String): String {
        val c = parse(s) ?: return s
        return SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(c.time)
    }
    fun daysUntil(s: String): Int {
        val c = parse(s) ?: return 0
        val now = Calendar.getInstance()
        val diff = c.timeInMillis - now.get(Calendar.HOUR_OF_DAY) * 3600000L
        return ((c.timeInMillis - now.timeInMillis) / (24 * 3600000L)).toInt()
    }
}
