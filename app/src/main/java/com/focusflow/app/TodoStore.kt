package com.focusflow.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object TodoStore {
    private const val PREF_NAME = "focus_flow_prefs"
    private const val KEY_TODOS = "todos_json"

    fun load(context: Context): List<TodoItem> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_TODOS, null) ?: return emptyList()
        val list = mutableListOf<TodoItem>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    TodoItem(
                        id = obj.optString("id"),
                        title = obj.optString("title"),
                        minutes = obj.optInt("minutes", 25),
                        done = obj.optBoolean("done", false)
                    )
                )
            }
        } catch (_: Exception) {
        }
        return list
    }

    fun save(context: Context, items: List<TodoItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("title", item.title)
            obj.put("minutes", item.minutes)
            obj.put("done", item.done)
            arr.put(obj)
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TODOS, arr.toString())
            .apply()
    }
}
