package com.meetingalert.app.data.local.database

import androidx.room.TypeConverter
import org.json.JSONArray

class Converters {
    @TypeConverter
    fun fromStringList(value: List<String>): String {
        val array = JSONArray()
        value.forEach { array.put(it) }
        return array.toString()
    }

    @TypeConverter
    fun toStringList(value: String): List<String> {
        if (value.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(value)
            List(array.length()) { idx -> array.optString(idx) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }
}
