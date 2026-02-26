package com.project.safety.utils

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.project.safety.models.SafePlace

/**
 * Manages a local JSON cache of SafePlace objects so the app can show
 * safe locations even when the device has no network connectivity.
 *
 * Usage:
 *   OfflineCacheManager.cacheSafePlaces(context, list)
 *   val places = OfflineCacheManager.getCachedSafePlaces(context)
 */
object OfflineCacheManager {

    private const val PREF_FILE  = "offline_cache"
    private const val KEY_PLACES = "safe_places"
    private const val KEY_TIMESTAMP = "places_cached_at"

    /** How long (ms) the cache is considered fresh — 24 hours */
    private const val CACHE_TTL_MS = 24 * 60 * 60 * 1000L

    private val gson = Gson()

    // ──────────────────────────────────────────────────────────────────────────
    // Public API
    // ──────────────────────────────────────────────────────────────────────────

    /** Persist a list of safe places to SharedPreferences. */
    fun cacheSafePlaces(context: Context, places: List<SafePlace>) {
        val json = gson.toJson(places)
        prefs(context).edit()
            .putString(KEY_PLACES, json)
            .putLong(KEY_TIMESTAMP, System.currentTimeMillis())
            .apply()
    }

    /** Retrieve cached safe places. Returns empty list if nothing cached or cache expired. */
    fun getCachedSafePlaces(context: Context): List<SafePlace> {
        val p = prefs(context)
        val json = p.getString(KEY_PLACES, null) ?: return emptyList()
        val type = object : TypeToken<List<SafePlace>>() {}.type
        return try {
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** True if cached data exists and is still within the TTL window. */
    fun isCacheFresh(context: Context): Boolean {
        val ts = prefs(context).getLong(KEY_TIMESTAMP, 0L)
        return ts > 0L && (System.currentTimeMillis() - ts) < CACHE_TTL_MS
    }

    /** Add a single new safe place to the existing cache without re-fetching all. */
    fun addSafePlace(context: Context, place: SafePlace) {
        val existing = getCachedSafePlaces(context).toMutableList()
        // Avoid duplicates by id
        existing.removeAll { it.id == place.id }
        existing.add(place)
        cacheSafePlaces(context, existing)
    }

    /** Remove a safe place from cache by id. */
    fun removeSafePlace(context: Context, placeId: String) {
        val existing = getCachedSafePlaces(context).toMutableList()
        existing.removeAll { it.id == placeId }
        cacheSafePlaces(context, existing)
    }

    /** Clear entire safe-places cache. */
    fun clearCache(context: Context) {
        prefs(context).edit().remove(KEY_PLACES).remove(KEY_TIMESTAMP).apply()
    }

    /** Return how many places are currently cached. */
    fun getCacheSize(context: Context): Int = getCachedSafePlaces(context).size

    /** Return human-readable timestamp of last cache update. */
    fun getLastCacheTime(context: Context): Long {
        return prefs(context).getLong(KEY_TIMESTAMP, 0L)
    }

    // ──────────────────────────────────────────────────────────────────────────
    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
}
