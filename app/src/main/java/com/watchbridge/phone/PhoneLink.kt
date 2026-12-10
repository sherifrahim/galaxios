package com.watchbridge.phone

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.watchbridge.complication.Complications
import com.watchbridge.health.HealthGattServer
import com.watchbridge.service.WatchBridgeService
import com.watchbridge.tile.ActivityTileService
import com.watchbridge.tile.TodayTileService
import com.watchbridge.workout.WorkoutFormat
import com.watchbridge.workout.Units
import com.watchbridge.workout.WorkoutStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Talks with the Galaxios app on the iPhone, over [HealthGattServer]'s message channel.
 * A message is JSON with its kind in "t", or starts with a letter for something larger:
 * W for a workout, M for a workout's map, P for a camera picture. Must match Messages.swift.
 */
object PhoneLink {
    private const val TAG = "PhoneLink"
    private const val PREFS_NAME = "phone_link"
    private const val KEY_WEATHER = "weather"
    private const val KEY_AGENDA = "agenda"
    private const val KEY_MAX_HEART_RATE = "max_heart_rate"
    private const val DEFAULT_MAX_HEART_RATE = 190
    private const val KEY_UNITS = "units"
    private const val KEY_STEP_GOAL = "step_goal"
    private const val DEFAULT_STEP_GOAL = 8000
    private const val LARGEST_MESSAGE = 512 * 1024

    enum class Camera {
        OFF, WAITING,
        /** The app isn't on the iPhone's screen: there's a notification to tap. */
        TAP_PHONE,
        /** The iPhone app may not use the camera. */
        NOT_ALLOWED, ON
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val joiner = Framing.Joiner(LARGEST_MESSAGE)
    private val sendingWorkouts = Mutex()
    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _connected = MutableStateFlow(false)
    /** The iPhone app is listening. */
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _weather = MutableStateFlow<Weather?>(null)
    val weather: StateFlow<Weather?> = _weather.asStateFlow()

    private val _agenda = MutableStateFlow<Agenda?>(null)
    val agenda: StateFlow<Agenda?> = _agenda.asStateFlow()

    private val _maxHeartRate = MutableStateFlow(DEFAULT_MAX_HEART_RATE)
    val maxHeartRate: StateFlow<Int> = _maxHeartRate.asStateFlow()

    private val _units = MutableStateFlow(Units.KILOMETRES)
    /** As on the iPhone, or as the watch's region has it until that's known. */
    val units: StateFlow<Units> = _units.asStateFlow()

    private val _stepGoal = MutableStateFlow(DEFAULT_STEP_GOAL)
    /** Steps a day, as set on the iPhone. */
    val stepGoal: StateFlow<Int> = _stepGoal.asStateFlow()

    private val _phoneRinging = MutableStateFlow(false)
    val phoneRinging: StateFlow<Boolean> = _phoneRinging.asStateFlow()

    private val _camera = MutableStateFlow(Camera.OFF)
    val camera: StateFlow<Camera> = _camera.asStateFlow()

    private val _preview = MutableStateFlow<Bitmap?>(null)
    val preview: StateFlow<Bitmap?> = _preview.asStateFlow()

    /** Called once, when the app's process starts. */
    fun init(context: Context) {
        app = context.applicationContext
        _maxHeartRate.value = prefs.getInt(KEY_MAX_HEART_RATE, DEFAULT_MAX_HEART_RATE)
        _stepGoal.value = prefs.getInt(KEY_STEP_GOAL, DEFAULT_STEP_GOAL)
        _units.value = Units.of(prefs.getString(KEY_UNITS, null)) ?: Units.default(app)
        _weather.value = saved(KEY_WEATHER, Weather::parse)
        _agenda.value = saved(KEY_AGENDA, Agenda::parse)
        val quiet = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = sendState()
        }
        app.registerReceiver(
            quiet,
            IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED).apply {
                addAction(NotificationManager.ACTION_NOTIFICATION_POLICY_ACCESS_GRANTED_CHANGED)
            },
            Context.RECEIVER_NOT_EXPORTED
        )
    }

    private fun <T> saved(key: String, parse: (JSONObject) -> T): T? = prefs.getString(key, null)?.let {
        runCatching { parse(JSONObject(it)) }.getOrNull()
    }

    // --- Sending -------------------------------------------------------------------------------

    private fun send(kind: String, fill: JSONObject.() -> Unit = {}) {
        val message = JSONObject().put("t", kind).apply(fill).toString().toByteArray()
        scope.launch {
            if (HealthGattServer.instance?.sendMessage(message) != true) Log.i(TAG, "'$kind' not sent")
        }
    }

    fun findPhone(on: Boolean) {
        _phoneRinging.value = on && connected.value
        send("find") { put("on", on) }
    }

    fun refreshWeather() = send("weather")

    /** Is the iPhone charging? Answered at once, also when its app is closed. */
    fun askBattery() {
        if (connected.value) send("battery")
    }

    fun completeReminder(id: String) {
        _agenda.value = _agenda.value?.let { it.copy(reminders = it.reminders.filterNot { todo -> todo.id == id }) }
        send("done") { put("id", id) }
    }

    fun openCamera() {
        _preview.value = null
        _camera.value = Camera.WAITING
        send("cam") { put("do", "open") }
    }

    fun takePhoto() = send("cam") { put("do", "shot") }
    fun flipCamera() = send("cam") { put("do", "flip") }

    fun closeCamera() {
        if (_camera.value == Camera.OFF) return
        _camera.value = Camera.OFF
        _preview.value = null
        send("cam") { put("do", "close") }
    }

    /** What the iPhone's switches show. */
    fun sendState() {
        if (!connected.value) return
        val quiet = DoNotDisturb.isOn(app)
        val allowed = DoNotDisturb.isAllowed(app)
        send("state") {
            put("dnd", quiet)
            put("dndAllowed", allowed)
        }
    }

    /** Sends finished workouts the iPhone doesn't have yet. It confirms each one. */
    fun sendWorkouts() {
        scope.launch {
            if (!connected.value || !sendingWorkouts.tryLock()) return@launch
            try {
                val store = WorkoutStore.get(app)
                for (id in store.waiting()) {
                    val bytes = store.bytes(id) ?: continue
                    if (HealthGattServer.instance?.sendMessage(bytes) != true) break
                    Log.i(TAG, "Sent the workout $id, ${bytes.size} bytes")
                }
            } finally {
                sendingWorkouts.unlock()
            }
        }
    }

    // --- Receiving -----------------------------------------------------------------------------

    /** From the GATT server: the iPhone app started or stopped listening. */
    fun onConnected(on: Boolean) {
        if (_connected.value == on) return
        _connected.value = on
        Log.i(TAG, "iPhone app ${if (on) "listening" else "gone"}")
        if (!on) {
            joiner.reset()
            _phoneRinging.value = false
            if (_camera.value != Camera.OFF) _camera.value = Camera.WAITING
        } else if (_camera.value != Camera.OFF) {
            openCamera()
        }
    }

    /** One piece of a message; called on one thread, in order. */
    fun receive(piece: ByteArray) {
        val message = joiner.add(piece) ?: return
        runCatching {
            when (message.firstOrNull()) {
                '{'.code.toByte() -> handle(JSONObject(String(message)))
                'M'.code.toByte() -> {
                    val id = ByteBuffer.wrap(message, 1, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                    WorkoutStore.get(app).saveMap(id, message.copyOfRange(5, message.size))
                }
                'P'.code.toByte() -> if (_camera.value != Camera.OFF) {
                    _camera.value = Camera.ON
                    BitmapFactory.decodeByteArray(message, 1, message.size - 1)?.let { _preview.value = it }
                }
                else -> Log.w(TAG, "Unknown message")
            }
        }.onFailure { Log.w(TAG, "Couldn't read a message", it) }
    }

    private fun handle(json: JSONObject) {
        val kind = json.getString("t")
        if (kind != "cam") Log.i(TAG, "Received '$kind'")
        when (kind) {
            "hello" -> {
                json.optInt("maxHR").takeIf { it in 100..230 }?.let {
                    _maxHeartRate.value = it
                    prefs.edit().putInt(KEY_MAX_HEART_RATE, it).apply()
                }
                Units.of(json.optString("units"))?.let {
                    _units.value = it
                    prefs.edit().putString(KEY_UNITS, it.code).apply()
                }
                json.optInt("goal").takeIf { it in 500..100_000 }?.let {
                    _stepGoal.value = it
                    prefs.edit().putInt(KEY_STEP_GOAL, it).apply()
                    ActivityTileService.requestUpdate(app)
                    Complications.updateHealth(app)
                }
                // A newly installed iPhone app has none of them: send them all again
                if (json.optBoolean("fresh")) WorkoutStore.get(app).forgetSynced()
                sendState()
                sendWorkouts()
            }
            "ack" -> WorkoutStore.get(app).markSynced(json.getLong("id"))
            "find" -> if (json.getBoolean("on")) WatchRinger.start(app) else WatchRinger.stop(app)
            "ringing" -> _phoneRinging.value = json.getBoolean("on")
            "battery" -> WatchBridgeService.connectionManager?.setPhoneCharging(json.getBoolean("charging"))
            "dnd" -> {
                DoNotDisturb.set(app, json.getBoolean("on"))
                sendState()
            }
            "weather" -> {
                _weather.value = Weather.parse(json)
                prefs.edit().putString(KEY_WEATHER, json.toString()).apply()
                updateGlances()
            }
            "agenda" -> {
                _agenda.value = Agenda.parse(json)
                prefs.edit().putString(KEY_AGENDA, json.toString()).apply()
                updateGlances()
            }
            // Turned off on the iPhone: don't keep showing what it was
            "forget" -> {
                val what = json.getString("what")
                prefs.edit().remove(what).apply()
                if (what == KEY_WEATHER) _weather.value = null
                if (what == KEY_AGENDA) _agenda.value = null
                updateGlances()
            }
            "cam" -> if (_camera.value != Camera.OFF) {
                _camera.value = when (json.getString("s")) {
                    "on" -> Camera.ON
                    "tap" -> Camera.TAP_PHONE
                    "denied" -> Camera.NOT_ALLOWED
                    else -> Camera.WAITING
                }
            }
        }
    }

    /** The tile and the watch face. */
    private fun updateGlances() {
        TodayTileService.requestUpdate(app)
        Complications.update(app)
    }
}
