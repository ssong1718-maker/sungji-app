package com.example.naejido

import org.json.JSONArray
import org.json.JSONObject

data class Place(
    val id: String,
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val content: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("address", address)
        put("latitude", latitude)
        put("longitude", longitude)
        put("content", content)
    }

    companion object {
        fun fromJson(obj: JSONObject): Place = Place(
            id = obj.optString("id"),
            name = obj.optString("name"),
            address = obj.optString("address"),
            latitude = obj.optDouble("latitude"),
            longitude = obj.optDouble("longitude"),
            content = obj.optString("content", "")
        )

        fun defaultPlaces(): List<Place> = listOf(
            Place(
                id = "iljasan",
                name = "일자산",
                address = "서울특별시 강동구 둔촌동 산86",
                latitude = 37.53231,
                longitude = 127.15199,
                content = ""
            ),
            Place(
                id = "juhwangsan",
                name = "주황산",
                address = "",
                latitude = 36.3883,
                longitude = 129.1667,
                content = ""
            )
        )

        fun encodeList(list: List<Place>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        fun decodeList(json: String): List<Place> {
            val arr = JSONArray(json)
            return (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
        }
    }
}

fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
        kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
        kotlin.math.sin(dLon / 2) * kotlin.math.sin(dLon / 2)
    return r * 2 * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
}
