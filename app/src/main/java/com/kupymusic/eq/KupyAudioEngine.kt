package com.kupymusic.eq

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

data class EqState(
    val eqEnabled: Boolean = true,
    val limiterEnabled: Boolean = true,
    val globalMixMode: Boolean = true,
    val activePreset: String = "Flat",
    val gainsDb: List<Float> = List(EqPresets.FREQUENCIES.size) { 0f },
    val preampDb: Float = 0f,
    val bassBoostPercent: Int = 0,
    val attachedSessionId: Int = 0,
    val attachedPackage: String = "Global Mix (0)",
    val statusMessage: String = "พร้อมทำงาน",
    val customPresets: Map<String, List<Float>> = emptyMap(),
    val activeSessions: Map<Int, String> = emptyMap()
)

/**
 * Singleton DSP controller wrapping Android's DynamicsProcessing (31-band post-EQ + limiter)
 * and BassBoost audio effects. Supports both per-app audio sessions and Global Output Mix (0).
 */
object KupyAudioEngine {
    private const val TAG = "KupyAudioEngine"
    private const val PREFS_NAME = "kupy_music_eq_prefs"
    private const val KEY_GAINS = "gains_31"
    private const val KEY_PREAMP = "preamp_db"
    private const val KEY_BASS = "bass_boost_pct"
    private const val KEY_ENABLED = "eq_enabled"
    private const val KEY_LIMITER = "limiter_enabled"
    private const val KEY_PRESET = "active_preset"
    private const val KEY_CUSTOM = "custom_presets_json"

    private val _state = MutableStateFlow(EqState())
    val state: StateFlow<EqState> = _state.asStateFlow()

    private val lock = Any()
    private var initialized = false
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var bassBoost: BassBoost? = null
    private var currentSessionId: Int = -1
    private var prefs: android.content.SharedPreferences? = null

    fun init(context: Context) {
        synchronized(lock) {
            if (initialized) return
            prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            loadPersistedState()
            initialized = true
            attachBestSessionLocked()
        }
    }

    fun onSessionOpened(context: Context, sessionId: Int, packageName: String) {
        init(context)
        if (sessionId <= 0) return
        synchronized(lock) {
            _state.update {
                it.copy(activeSessions = it.activeSessions + (sessionId to packageName))
            }
            if (!_state.value.globalMixMode || currentSessionId <= 0) {
                attachToSessionLocked(sessionId, packageName)
            }
        }
    }

    fun onSessionClosed(context: Context, sessionId: Int) {
        init(context)
        synchronized(lock) {
            val remaining = _state.value.activeSessions - sessionId
            _state.update { it.copy(activeSessions = remaining) }
            if (currentSessionId == sessionId) {
                attachBestSessionLocked()
            }
        }
    }

    fun setGlobalMixMode(enabled: Boolean) {
        synchronized(lock) {
            _state.update { it.copy(globalMixMode = enabled) }
            attachBestSessionLocked()
        }
    }

    fun attachManualSession(sessionId: Int) {
        synchronized(lock) {
            val label = if (sessionId == 0) {
                "Global Mix (0)"
            } else {
                _state.value.activeSessions[sessionId] ?: "Session ($sessionId)"
            }
            _state.update { it.copy(globalMixMode = (sessionId == 0)) }
            attachToSessionLocked(sessionId, label)
        }
    }

    fun setEqEnabled(enabled: Boolean) {
        synchronized(lock) {
            _state.update { it.copy(eqEnabled = enabled) }
            applyAllToEffectsLocked()
            persistStateLocked()
        }
    }

    fun setLimiterEnabled(enabled: Boolean) {
        synchronized(lock) {
            _state.update { it.copy(limiterEnabled = enabled) }
            applyLimiterLocked()
            persistStateLocked()
        }
    }

    fun setBandGain(index: Int, gainDb: Float) {
        if (index !in EqPresets.FREQUENCIES.indices) return
        val clamped = gainDb.coerceIn(-12f, 12f)
        synchronized(lock) {
            val updated = _state.value.gainsDb.toMutableList()
            updated[index] = clamped
            _state.update { it.copy(gainsDb = updated, activePreset = "Custom") }
            applyBandLocked(index, if (_state.value.eqEnabled) clamped else 0f)
            persistStateLocked()
        }
    }

    fun setPreampDb(db: Float) {
        val clamped = db.coerceIn(-12f, 12f)
        synchronized(lock) {
            _state.update { it.copy(preampDb = clamped) }
            dynamicsProcessing?.setInputGainAllChannelsTo(if (_state.value.eqEnabled) clamped else 0f)
            persistStateLocked()
        }
    }

    fun setBassBoostPercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        synchronized(lock) {
            _state.update { it.copy(bassBoostPercent = clamped) }
            applyBassBoostLocked()
            persistStateLocked()
        }
    }

    fun applyPreset(name: String) {
        synchronized(lock) {
            val presetGains = EqPresets.BUILT_IN[name]?.toList()
                ?: _state.value.customPresets[name]
                ?: return
            _state.update { it.copy(gainsDb = presetGains, activePreset = name) }
            applyAllToEffectsLocked()
            persistStateLocked()
        }
    }

    fun saveCustomPreset(rawName: String) {
        val name = rawName.trim().take(24)
        if (name.isEmpty()) return
        synchronized(lock) {
            val updated = _state.value.customPresets + (name to _state.value.gainsDb.toList())
            _state.update { it.copy(customPresets = updated, activePreset = name) }
            persistStateLocked()
        }
    }

    fun resetAll() {
        synchronized(lock) {
            _state.update {
                it.copy(
                    gainsDb = List(EqPresets.FREQUENCIES.size) { 0f },
                    preampDb = 0f,
                    bassBoostPercent = 0,
                    activePreset = "Flat"
                )
            }
            applyAllToEffectsLocked()
            persistStateLocked()
        }
    }

    fun release() {
        synchronized(lock) {
            releaseEffectsLocked()
            currentSessionId = -1
        }
    }

    private fun attachBestSessionLocked() {
        val st = _state.value
        val latest = st.activeSessions.entries.lastOrNull()
        if (!st.globalMixMode && latest != null) {
            attachToSessionLocked(latest.key, latest.value)
        } else {
            attachToSessionLocked(0, "Global Mix (0)")
        }
    }

    private fun attachToSessionLocked(sessionId: Int, label: String) {
        if (currentSessionId == sessionId && dynamicsProcessing != null) return
        releaseEffectsLocked()

        try {
            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2, // Stereo
                false, 0, // Pre-EQ unused
                false, 0, // MBC unused
                true, EqPresets.FREQUENCIES.size, // 31-band Post-EQ
                true // Limiter slot available
            ).build()

            val dp = DynamicsProcessing(0, sessionId, config).apply {
                enabled = _state.value.eqEnabled
            }
            dynamicsProcessing = dp

            bassBoost = runCatching {
                BassBoost(0, sessionId).apply {
                    enabled = _state.value.eqEnabled && _state.value.bassBoostPercent > 0
                }
            }.getOrNull()

            currentSessionId = sessionId
            applyAllToEffectsLocked()

            _state.update {
                it.copy(
                    attachedSessionId = sessionId,
                    attachedPackage = label,
                    statusMessage = if (sessionId == 0) {
                        "แนบกับ Global Mix (0) — ถ้าแอปเพลงไม่เปลี่ยนเสียงให้เปิดเพลงแล้วสลับเป็น Session ของแอปนั้น"
                    } else {
                        "เชื่อมต่อเสียงกับ $label (Session $sessionId) แล้ว"
                    }
                )
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to attach DynamicsProcessing on session $sessionId", t)
            currentSessionId = -1
            _state.update {
                it.copy(
                    attachedSessionId = -1,
                    attachedPackage = label,
                    statusMessage = "เครื่องรุ่นนี้จำกัดการจับ Session $sessionId (${t.localizedMessage ?: "Unsupported"})"
                )
            }
        }
    }

    private fun applyAllToEffectsLocked() {
        val dp = dynamicsProcessing ?: return
        val st = _state.value
        try {
            dp.enabled = st.eqEnabled
            dp.setInputGainAllChannelsTo(if (st.eqEnabled) st.preampDb else 0f)
            for (i in EqPresets.FREQUENCIES.indices) {
                applyBandLocked(i, if (st.eqEnabled) st.gainsDb[i] else 0f)
            }
            applyLimiterLocked()
            applyBassBoostLocked()
        } catch (t: Throwable) {
            Log.e(TAG, "Error applying EQ parameters", t)
        }
    }

    private fun applyBandLocked(index: Int, gainDb: Float) {
        val dp = dynamicsProcessing ?: return
        val band = DynamicsProcessing.EqBand(
            true,
            EqPresets.CUTOFF_FREQUENCIES[index],
            gainDb
        )
        dp.setPostEqBandAllChannelsTo(index, band)
    }

    private fun applyLimiterLocked() {
        val dp = dynamicsProcessing ?: return
        val active = _state.value.eqEnabled && _state.value.limiterEnabled
        val limiter = DynamicsProcessing.Limiter(
            true,
            active,
            0, // linkGroup
            1.5f, // attackTime ms
            80f, // releaseTime ms
            10f, // ratio
            -1.5f, // threshold dB
            0f // postGain dB
        )
        dp.setLimiterAllChannelsTo(limiter)
    }

    private fun applyBassBoostLocked() {
        val bb = bassBoost ?: return
        val pct = _state.value.bassBoostPercent
        runCatching {
            bb.enabled = _state.value.eqEnabled && pct > 0
            bb.setStrength((pct * 10).toShort()) // 0..1000
        }
    }

    private fun releaseEffectsLocked() {
        runCatching { dynamicsProcessing?.release() }
        runCatching { bassBoost?.release() }
        dynamicsProcessing = null
        bassBoost = null
    }

    private fun loadPersistedState() {
        val p = prefs ?: return
        val gainsStr = p.getString(KEY_GAINS, null)
        val gains = if (!gainsStr.isNullOrBlank()) {
            val parts = gainsStr.split(",").mapNotNull { it.toFloatOrNull() }
            if (parts.size == EqPresets.FREQUENCIES.size) parts else List(EqPresets.FREQUENCIES.size) { 0f }
        } else {
            List(EqPresets.FREQUENCIES.size) { 0f }
        }

        val customMap = mutableMapOf<String, List<Float>>()
        runCatching {
            val obj = JSONObject(p.getString(KEY_CUSTOM, "{}") ?: "{}")
            obj.keys().forEach { key ->
                val arr = obj.getJSONArray(key)
                if (arr.length() == EqPresets.FREQUENCIES.size) {
                    customMap[key] = List(arr.length()) { idx -> arr.getDouble(idx).toFloat() }
                }
            }
        }

        _state.update {
            it.copy(
                eqEnabled = p.getBoolean(KEY_ENABLED, true),
                limiterEnabled = p.getBoolean(KEY_LIMITER, true),
                preampDb = p.getFloat(KEY_PREAMP, 0f),
                bassBoostPercent = p.getInt(KEY_BASS, 0),
                activePreset = p.getString(KEY_PRESET, "Flat") ?: "Flat",
                gainsDb = gains,
                customPresets = customMap
            )
        }
    }

    private fun persistStateLocked() {
        val p = prefs ?: return
        val st = _state.value
        val customObj = JSONObject()
        st.customPresets.forEach { (name, list) ->
            val arr = JSONArray()
            list.forEach { arr.put(it.toDouble()) }
            customObj.put(name, arr)
        }
        p.edit()
            .putBoolean(KEY_ENABLED, st.eqEnabled)
            .putBoolean(KEY_LIMITER, st.limiterEnabled)
            .putFloat(KEY_PREAMP, st.preampDb)
            .putInt(KEY_BASS, st.bassBoostPercent)
            .putString(KEY_PRESET, st.activePreset)
            .putString(KEY_GAINS, st.gainsDb.joinToString(","))
            .putString(KEY_CUSTOM, customObj.toString())
            .apply()
    }
}
