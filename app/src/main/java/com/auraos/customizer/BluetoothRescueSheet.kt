package com.auraos.customizer

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

data class ScannedBtEntry(
    val device: BluetoothDevice,
    val address: String,
    val name: String,
    val hasName: Boolean,
    val isAudio: Boolean,
    val codHex: String,
    val rssi: Int,
    val source: String,
    val bondState: Int
)

object BluetoothRescueSheet {

    const val REQ_BT_PERMISSIONS = 4410
    private const val PREF_NAME = "aura_bt_rescue"
    private const val KEY_SAVED_MAC = "saved_mac"
    const val DEFAULT_MAC = "41:42:49:8D:27:C9"

    private fun normalizeMac(raw: String): String {
        val hex = raw.uppercase().replace(Regex("[^0-9A-F]"), "")
        if (hex.length != 12) return raw.trim().uppercase()
        return hex.chunked(2).joinToString(":")
    }

    fun missingPermissions(context: Context): Array<String> {
        val list = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (context.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                list.add(Manifest.permission.BLUETOOTH_SCAN)
            }
            if (context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                list.add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }
        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            list.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        return list.toTypedArray()
    }

    @SuppressLint("MissingPermission")
    fun show(
        activity: Activity,
        rootFrame: FrameLayout,
        dp: (Int) -> Int,
        makeChip: (String, () -> Unit) -> TextView
    ) {
        val missing = missingPermissions(activity)
        if (missing.isNotEmpty()) {
            Toast.makeText(activity, "Разреши доступ к Bluetooth и Геолокации для сканера", Toast.LENGTH_LONG).show()
            activity.requestPermissions(missing, REQ_BT_PERMISSIONS)
            return
        }

        val btManager = activity.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter
        if (adapter == null) {
            Toast.makeText(activity, "Bluetooth-адаптер не найден", Toast.LENGTH_SHORT).show()
            return
        }

        val ui = Handler(Looper.getMainLooper())
        val entries = LinkedHashMap<String, ScannedBtEntry>()
        var isClosed = false
        var leCallback: ScanCallback? = null
        var receiverRegistered = false

        fun isAudioDevice(btClass: BluetoothClass?): Boolean {
            if (btClass == null) return false
            if (btClass.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO) return true
            return btClass.hasService(BluetoothClass.Service.AUDIO) || btClass.hasService(BluetoothClass.Service.RENDER)
        }

        fun recordDevice(
            dev: BluetoothDevice,
            rawName: String?,
            btClass: BluetoothClass?,
            rssi: Int,
            srcTag: String
        ) {
            val addr = dev.address ?: return
            val existing = entries[addr]
            val cleanName = rawName?.trim().takeUnless { it.isNullOrEmpty() }
            val resolvedHasName = cleanName != null || (existing?.hasName == true)
            val resolvedName = cleanName ?: existing?.name ?: "Без имени (скрытое устройство)"
            val resolvedClass = btClass ?: try { dev.bluetoothClass } catch (_: Exception) { null }
            val audio = isAudioDevice(resolvedClass) || (existing?.isAudio == true)
            val cod = if (resolvedClass != null) {
                "0x" + Integer.toHexString(resolvedClass.deviceClass).uppercase()
            } else {
                existing?.codHex ?: ""
            }
            val mergedSrc = when {
                existing == null -> srcTag
                existing.source.contains(srcTag) -> existing.source
                else -> "${existing.source}+$srcTag"
            }
            val bestRssi = if (rssi > -120) rssi else (existing?.rssi ?: -999)
            val bond = try { dev.bondState } catch (_: Exception) { BluetoothDevice.BOND_NONE }
            entries[addr] = ScannedBtEntry(
                device = dev,
                address = addr,
                name = resolvedName,
                hasName = resolvedHasName,
                isAudio = audio,
                codHex = cod,
                rssi = bestRssi,
                source = mergedSrc,
                bondState = bond
            )
        }

        val backdrop = FrameLayout(activity).apply {
            setBackgroundColor(Color.parseColor("#BF07080D"))
            isClickable = true
            alpha = 0f
        }

        val statusTv = TextView(activity).apply {
            text = "Инициализация Classic + BLE поиска…"
            setTextColor(Color.parseColor("#FFD60A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, 0, 0, dp(8))
        }
        val listContainer = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

        fun connectAudioProfiles(dev: BluetoothDevice) {
            try {
                adapter.getProfileProxy(activity.applicationContext, object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                        try {
                            val m = proxy.javaClass.getMethod("connect", BluetoothDevice::class.java)
                            m.invoke(proxy, dev)
                        } catch (_: Exception) {
                        } finally {
                            adapter.closeProfileProxy(profile, proxy)
                        }
                    }
                    override fun onServiceDisconnected(profile: Int) {}
                }, BluetoothProfile.A2DP)

                adapter.getProfileProxy(activity.applicationContext, object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                        try {
                            val m = proxy.javaClass.getMethod("connect", BluetoothDevice::class.java)
                            m.invoke(proxy, dev)
                        } catch (_: Exception) {
                        } finally {
                            adapter.closeProfileProxy(profile, proxy)
                        }
                    }
                    override fun onServiceDisconnected(profile: Int) {}
                }, BluetoothProfile.HEADSET)
            } catch (_: Exception) {
            }
        }

        lateinit var renderList: () -> Unit

        val btReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (isClosed || intent == null) return
                when (intent.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val dev = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        } ?: return
                        val btClass = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_CLASS, BluetoothClass::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_CLASS)
                        }
                        val extraName = intent.getStringExtra(BluetoothDevice.EXTRA_NAME)
                        val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                        val safeName = extraName ?: try { dev.name } catch (_: Exception) { null }
                        recordDevice(dev, safeName, btClass, if (rssi == Short.MIN_VALUE.toInt()) -999 else rssi, "Classic")
                        renderList()
                    }
                    BluetoothDevice.ACTION_NAME_CHANGED -> {
                        val dev = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        } ?: return
                        val n = intent.getStringExtra(BluetoothDevice.EXTRA_NAME) ?: try { dev.name } catch (_: Exception) { null }
                        recordDevice(dev, n, null, -999, "Classic")
                        renderList()
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        statusTv.text = "Поиск завершён • Найдено: ${entries.size} (нажми на устройство для пары)"
                    }
                    BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                        val dev = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        } ?: return
                        val state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)
                        recordDevice(dev, try { dev.name } catch (_: Exception) { null }, null, -999, "Classic")
                        when (state) {
                            BluetoothDevice.BOND_BONDING -> {
                                statusTv.text = "⏳ Идёт сопряжение с ${dev.address}…"
                            }
                            BluetoothDevice.BOND_BONDED -> {
                                statusTv.text = "✅ Пара создана с ${dev.address}! Подключаю аудио…"
                                connectAudioProfiles(dev)
                                ui.postDelayed({ if (!isClosed) connectAudioProfiles(dev) }, 1100L)
                                Toast.makeText(activity, "✅ Пара создана! Подключаю звук…", Toast.LENGTH_LONG).show()
                            }
                            BluetoothDevice.BOND_NONE -> {
                                statusTv.text = "❌ Сопряжение не удалось с ${dev.address} — зажми сенсоры TWS на 10с и попробуй снова"
                            }
                        }
                        renderList()
                    }
                }
            }
        }

        val scanTimeoutRunnable = Runnable {
            if (!isClosed) {
                try { if (adapter.isDiscovering) adapter.cancelDiscovery() } catch (_: Exception) {}
                try { leCallback?.let { adapter.bluetoothLeScanner?.stopScan(it) } } catch (_: Exception) {}
                leCallback = null
                statusTv.text = "Поиск завершён • Найдено: ${entries.size} (↻ чтобы повторить)"
            }
        }

        fun stopScans() {
            ui.removeCallbacks(scanTimeoutRunnable)
            try { if (adapter.isDiscovering) adapter.cancelDiscovery() } catch (_: Exception) {}
            try {
                leCallback?.let { adapter.bluetoothLeScanner?.stopScan(it) }
            } catch (_: Exception) {}
            leCallback = null
        }

        val dismiss: () -> Unit = {
            if (!isClosed) {
                isClosed = true
                stopScans()
                if (receiverRegistered) {
                    try { activity.unregisterReceiver(btReceiver) } catch (_: Exception) {}
                    receiverRegistered = false
                }
                backdrop.animate().alpha(0f).setDuration(150).withEndAction {
                    rootFrame.removeView(backdrop)
                }.start()
            }
        }
        backdrop.setOnClickListener { dismiss() }

        fun startScan() {
            stopScans()
            entries.clear()
            try {
                for (b in adapter.bondedDevices.orEmpty()) {
                    recordDevice(b, b.name, b.bluetoothClass, -999, "Пара")
                }
            } catch (_: Exception) {}

            if (!adapter.isEnabled) {
                statusTv.text = "⚠ Bluetooth выключен! Включи Bluetooth и нажми ↻"
                renderList()
                return
            }

            val lm = activity.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            val gpsOn = try { lm?.isLocationEnabled == true } catch (_: Exception) { true }
            statusTv.text = if (gpsOn) {
                "🔍 Ищу Classic + BLE (в т.ч. скрытые/без имени)…"
            } else {
                "⚠ GPS выключен — включи Геолокацию, если наушники не появляются!"
            }

            try {
                adapter.startDiscovery()
            } catch (e: Exception) {
                statusTv.text = "Ошибка startDiscovery: ${e.message}"
            }

            try {
                val cb = object : ScanCallback() {
                    override fun onScanResult(callbackType: Int, result: ScanResult) {
                        if (isClosed) return
                        val dev = result.device ?: return
                        val n = result.scanRecord?.deviceName ?: try { dev.name } catch (_: Exception) { null }
                        recordDevice(dev, n, null, result.rssi, "BLE")
                        ui.post { if (!isClosed) renderList() }
                    }
                    override fun onScanFailed(errorCode: Int) {
                        // Classic discovery keeps running even if MediaTek BLE filter errors out
                    }
                }
                leCallback = cb
                val settings = ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
                    .build()
                adapter.bluetoothLeScanner?.startScan(null, settings, cb)
            } catch (_: Exception) {
            }

            ui.postDelayed(scanTimeoutRunnable, 20_000L)
            renderList()
        }

        renderList = {
            listContainer.removeAllViews()
            val sorted = entries.values.sortedWith(
                compareByDescending<ScannedBtEntry> { it.isAudio && it.bondState != BluetoothDevice.BOND_BONDED }
                    .thenByDescending { it.isAudio }
                    .thenByDescending { it.bondState == BluetoothDevice.BOND_NONE }
                    .thenByDescending { it.rssi }
            )
            if (sorted.isEmpty()) {
                listContainer.addView(TextView(activity).apply {
                    text = "Пока никого нет рядом. Достань наушники из кейса и нажми «↻ Скан»."
                    setTextColor(Color.parseColor("#B3FFFFFF"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setPadding(dp(4), dp(12), dp(4), dp(12))
                })
            } else {
                for (item in sorted) {
                    val highlight = item.isAudio || !item.hasName
                    val row = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(12), dp(10), dp(12), dp(10))
                        background = GradientDrawable().apply {
                            cornerRadius = dp(14).toFloat()
                            setColor(Color.parseColor(when {
                                item.isAudio -> "#330A84FF"
                                !item.hasName -> "#26FF9F0A"
                                else -> "#14FFFFFF"
                            }))
                            if (highlight) {
                                setStroke(dp(1), Color.parseColor(if (item.isAudio) "#5AC8FA" else "#55FF9F0A"))
                            }
                        }
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dp(7) }
                        setOnClickListener {
                            stopScans()
                            if (item.bondState == BluetoothDevice.BOND_BONDED) {
                                statusTv.text = "🎧 Подключаю аудио к ${item.name} (${item.address})…"
                                connectAudioProfiles(item.device)
                                Toast.makeText(activity, "Подключаю ${item.address}…", Toast.LENGTH_SHORT).show()
                            } else {
                                statusTv.text = "⏳ Запрашиваю пару (createBond) с ${item.address}…"
                                val ok = try { item.device.createBond() } catch (_: Exception) { false }
                                if (!ok) {
                                    Toast.makeText(activity, "Система отклонила createBond — пробую открыть Настройки BT", Toast.LENGTH_SHORT).show()
                                    try { activity.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) } catch (_: Exception) {}
                                }
                            }
                        }
                        setOnLongClickListener {
                            val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("BT MAC", item.address))
                            Toast.makeText(activity, "MAC скопирован: ${item.address}", Toast.LENGTH_SHORT).show()
                            true
                        }
                    }

                    val left = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginEnd = dp(8)
                        }
                    }
                    val badgePrefix = when {
                        item.isAudio -> "🎧 "
                        !item.hasName -> "👻 "
                        else -> "📶 "
                    }
                    left.addView(TextView(activity).apply {
                        text = "$badgePrefix${item.name}"
                        setTextColor(Color.WHITE)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                        typeface = if (item.isAudio || !item.hasName) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    })
                    val rssiText = if (item.rssi > -120) "${item.rssi} dBm" else ""
                    val codText = if (item.codHex.isNotEmpty()) "CoD ${item.codHex}" else ""
                    val meta = listOf(item.address, item.source, codText, rssiText)
                        .filter { it.isNotEmpty() }
                        .joinToString(" • ")
                    left.addView(TextView(activity).apply {
                        text = meta
                        setTextColor(Color.parseColor("#B3FFFFFF"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    })

                    val actionText = when (item.bondState) {
                        BluetoothDevice.BOND_BONDED -> "Подкл."
                        BluetoothDevice.BOND_BONDING -> "Пара…"
                        else -> "Связать"
                    }
                    val btnBadge = TextView(activity).apply {
                        text = actionText
                        setTextColor(Color.WHITE)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                        typeface = Typeface.DEFAULT_BOLD
                        setPadding(dp(10), dp(6), dp(10), dp(6))
                        background = GradientDrawable().apply {
                            cornerRadius = dp(10).toFloat()
                            setColor(Color.parseColor(if (item.bondState == BluetoothDevice.BOND_BONDED) "#30D158" else "#0A84FF"))
                        }
                    }

                    row.addView(left)
                    row.addView(btnBadge)
                    listContainer.addView(row)
                }
            }
        }

        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_widget_dark)
            setPadding(dp(16), dp(16), dp(16), dp(14))
            isClickable = true
            setOnClickListener { /* consume */ }
        }

        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(6))
        }
        header.addView(TextView(activity).apply {
            text = "🎧 Сканер BT (обход фильтра)"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(makeChip("↻ Скан") { startScan() })
        val closeChip = makeChip("✕") { dismiss() }
        (closeChip.layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart = dp(6)
        header.addView(closeChip)
        card.addView(header)

        card.addView(TextView(activity).apply {
            text = "Ловит скрытые TWS и умеет подключаться напрямую по MAC, даже если поиск их не показывает."
            setTextColor(Color.parseColor("#B3FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(0, 0, 0, dp(8))
        })

        val prefs = activity.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val savedMac = prefs.getString(KEY_SAVED_MAC, DEFAULT_MAC) ?: DEFAULT_MAC

        val directBox = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#2430D158"))
                setStroke(dp(1), Color.parseColor("#6630D158"))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }

        val macInput = EditText(activity).apply {
            setText(savedMac)
            hint = "XX:XX:XX:XX:XX:XX"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#66FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.MONOSPACE
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            isSingleLine = true
            background = null
            setPadding(dp(4), dp(4), dp(8), dp(4))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        fun directConnectByMac(rawMac: String) {
            val mac = normalizeMac(rawMac)
            if (!BluetoothAdapter.checkBluetoothAddress(mac)) {
                statusTv.text = "❌ Неверный MAC-адрес: $mac"
                Toast.makeText(activity, "Проверь формат MAC (например 41:42:49:8D:27:C9)", Toast.LENGTH_SHORT).show()
                return
            }
            if (!adapter.isEnabled) {
                statusTv.text = "⚠ Сначала включи Bluetooth!"
                Toast.makeText(activity, "Включи Bluetooth", Toast.LENGTH_SHORT).show()
                return
            }

            prefs.edit().putString(KEY_SAVED_MAC, mac).apply()
            macInput.setText(mac)
            stopScans()

            val dev = try {
                adapter.getRemoteDevice(mac)
            } catch (e: Exception) {
                statusTv.text = "❌ Ошибка getRemoteDevice: ${e.message}"
                return
            }

            val rawName = try { dev.name } catch (_: Exception) { null }
            recordDevice(dev, rawName ?: "Наушники (Прямой MAC)", try { dev.bluetoothClass } catch (_: Exception) { null }, -999, "Direct")
            renderList()

            val bond = try { dev.bondState } catch (_: Exception) { BluetoothDevice.BOND_NONE }
            if (bond == BluetoothDevice.BOND_BONDED) {
                statusTv.text = "🎧 Уже в паре — подключаю звук к $mac…"
                connectAudioProfiles(dev)
                ui.postDelayed({ if (!isClosed) connectAudioProfiles(dev) }, 1100L)
                Toast.makeText(activity, "Подключаю аудио к $mac…", Toast.LENGTH_SHORT).show()
            } else {
                statusTv.text = "⚡ Прямой коннект (BR/EDR) к $mac…"
                val started = try {
                    // TRANSPORT_BREDR = 1 forces Classic Audio pairing even when inquiry hasn't seen the device
                    val m = dev.javaClass.getMethod("createBond", Int::class.javaPrimitiveType)
                    m.invoke(dev, 1) as? Boolean ?: false
                } catch (_: Exception) {
                    try { dev.createBond() } catch (_: Exception) { false }
                }
                if (!started) {
                    statusTv.text = "❌ Система отклонила прямой createBond($mac). Переведи наушники в режим сопряжения и попробуй ещё раз."
                    Toast.makeText(activity, "Включи режим сопряжения на наушниках и нажми снова", Toast.LENGTH_LONG).show()
                }
            }
        }

        val directBtn = TextView(activity).apply {
            text = "⚡ Коннект"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor("#30D158"))
            }
            setOnClickListener { directConnectByMac(macInput.text.toString()) }
        }
        directBox.addView(macInput)
        directBox.addView(directBtn)
        card.addView(directBox)

        card.addView(statusTv)

        val scroll = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(280))
            isVerticalScrollBarEnabled = false
        }
        scroll.addView(listContainer)
        card.addView(scroll)

        val footer = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(10), 0, 0)
        }
        val gpsBtn = makeChip("📍 Настройки GPS") {
            try { activity.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } catch (_: Exception) {}
        }
        val btSettingsBtn = makeChip("⚙ Обычный BT") {
            try { activity.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) } catch (_: Exception) {}
        }
        (gpsBtn.layoutParams as? ViewGroup.MarginLayoutParams)?.marginEnd = dp(8)
        footer.addView(gpsBtn)
        footer.addView(btSettingsBtn)
        card.addView(footer)

        backdrop.addView(
            card,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            ).apply {
                marginStart = dp(14)
                marginEnd = dp(14)
            }
        )
        backdrop.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) {
                if (!isClosed) {
                    isClosed = true
                    stopScans()
                    if (receiverRegistered) {
                        try { activity.unregisterReceiver(btReceiver) } catch (_: Exception) {}
                        receiverRegistered = false
                    }
                }
            }
        })
        rootFrame.addView(backdrop, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        backdrop.animate().alpha(1f).setDuration(180).start()

        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_NAME_CHANGED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.registerReceiver(btReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            activity.registerReceiver(btReceiver, filter)
        }
        receiverRegistered = true
        startScan()
    }
}
