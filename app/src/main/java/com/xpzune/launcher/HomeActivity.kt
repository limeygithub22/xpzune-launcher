package com.xpzune.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.ContextMenu
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class HomeActivity : Activity() {

    private lateinit var desktopGrid: GridLayout
    private lateinit var taskbar: LinearLayout
    private lateinit var startButton: ImageButton
    private lateinit var startMenu: LinearLayout
    private lateinit var clockText: TextView
    private val desktopIcons = mutableListOf<DesktopIcon>()

    data class DesktopIcon(val label: String, val type: String, val value: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        desktopGrid = findViewById(R.id.desktopGrid)
        taskbar = findViewById(R.id.taskbar)
        startButton = findViewById(R.id.startButton)
        startMenu = findViewById(R.id.startMenu)
        val smBg = ZuneAssetLoader.loadBitmap(this, "bg_start_menu_body")
        if (smBg != null) startMenu.background = smBg
        clockText = findViewById(R.id.clockText)

        val tbBg = ZuneAssetLoader.loadBitmap(this, "bg_taskbar_zune")
        if (tbBg != null) taskbar.background = tbBg

        startButton.background = ZuneAssetLoader.startButtonStates(this)
        startButton.setOnClickListener { toggleStartMenu() }

        updateClock()
        clockText.postDelayed({ updateClock() }, 1000)

        loadDesktopIcons()
        renderDesktop()
        registerForContextMenu(desktopGrid)

        requestStoragePermission()

        if (!File(filesDir, "rootfs").exists()) {
            startActivity(Intent(this, SetupActivity::class.java))
        }

        val wifi = findViewById<ImageView>(R.id.iconWifi)
        val battery = findViewById<TextView>(R.id.textBattery)
        wifi.setImageResource(R.drawable.ic_windows_logo)
        battery.text = "100%"
    }

    private fun updateClock() {
        val now = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault()).format(java.util.Date())
        clockText.text = now
        clockText.postDelayed({ updateClock() }, 30000)
    }

    private fun toggleStartMenu() {
        startMenu.visibility = if (startMenu.visibility == View.VISIBLE) View.GONE else View.VISIBLE
    }

    private fun loadDesktopIcons() {
        desktopIcons.clear()
        val prefs = getSharedPreferences("desktop", Context.MODE_PRIVATE)
        val json = prefs.getString("icons", null)
        if (json != null) {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                desktopIcons.add(DesktopIcon(o.getString("label"), o.getString("type"), o.getString("value")))
            }
        } else {
            desktopIcons.add(DesktopIcon("My Computer", "app", "com.xpzune.launcher/.ExplorerActivity?path=root"))
            desktopIcons.add(DesktopIcon("Control Panel", "app", "android.settings.SETTINGS"))
        }
    }

    private fun saveDesktopIcons() {
        val arr = JSONArray()
        for (ic in desktopIcons) {
            val o = JSONObject()
            o.put("label", ic.label)
            o.put("type", ic.type)
            o.put("value", ic.value)
            arr.put(o)
        }
        getSharedPreferences("desktop", Context.MODE_PRIVATE).edit().putString("icons", arr.toString()).apply()
    }

    private fun renderDesktop() {
        desktopGrid.removeAllViews()
        for (ic in desktopIcons) {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(8, 8, 8, 8)
            }
            val img = ImageView(this).apply {
                val d = when {
                    ic.type == "exe" -> ZuneAssetLoader.loadBitmap(context, "ic_exe")
                    ic.label == "My Computer" -> ZuneAssetLoader.loadBitmap(context, "ic_my_computer")
                    ic.label == "Control Panel" -> ZuneAssetLoader.loadBitmap(context, "ic_control_panel")
                    else -> ZuneAssetLoader.loadBitmap(context, "ic_folder")
                } ?: ZuneAssetLoader.loadBitmap(context, "ic_folder")
                setImageDrawable(d)
                layoutParams = LinearLayout.LayoutParams(48, 48)
            }
            val label = TextView(this).apply {
                text = ic.label
                setTextColor(Color.parseColor("#F5F5F5"))
                textSize = 11f
                gravity = Gravity.CENTER
                setShadowLayer(2f, 1f, 1f, Color.BLACK)
            }
            cell.addView(img)
            cell.addView(label)

            registerForContextMenu(cell)

            cell.setOnClickListener { openIcon(ic) }

            // Long-press (no movement) -> context menu; drag if moved
            cell.isLongClickable = false
            var downX = 0f
            var downY = 0f
            var moved = false
            val longPressRunnable = Runnable {
                if (!moved) {
                    selectedIcon = ic
                    cell.showContextMenu()
                }
            }
            cell.setOnTouchListener { v, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.x
                        downY = event.y
                        moved = false
                        v.postDelayed(longPressRunnable, 500)
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!moved && (Math.abs(event.x - downX) > 20 || Math.abs(event.y - downY) > 20)) {
                            moved = true
                            v.removeCallbacks(longPressRunnable)
                            val idx = desktopIcons.indexOf(ic)
                            val data = ClipData.newPlainText("icon", ic.label)
                            v.startDragAndDrop(data, View.DragShadowBuilder(v), idx, 0)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        v.removeCallbacks(longPressRunnable)
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        v.removeCallbacks(longPressRunnable)
                        true
                    }
                    else -> false
                }
            }

            cell.setOnDragListener { _, event ->
                when (event.action) {
                    android.view.DragEvent.ACTION_DRAG_STARTED -> true
                    android.view.DragEvent.ACTION_DROP -> {
                        val from = event.localState as? Int ?: return@setOnDragListener true
                        val to = desktopIcons.indexOf(ic)
                        if (from in desktopIcons.indices && to in desktopIcons.indices && from != to) {
                            val movedIcon = desktopIcons.removeAt(from)
                            desktopIcons.add(to, movedIcon)
                            saveDesktopIcons()
                            renderDesktop()
                        }
                        true
                    }
                    else -> true
                }
            }

            desktopGrid.addView(cell)
        }
        populateStartMenu()
    }

    private fun requestStoragePermission() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            if (!android.os.Environment.isExternalStorageManager()) {
                try {
                    val intent = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                    intent.data = android.net.Uri.parse("package:$packageName")
                    startActivity(intent)
                } catch (_: Exception) {
                    val intent = Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                    startActivity(intent)
                }
            }
        } else {
            if (checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE, android.Manifest.permission.WRITE_EXTERNAL_STORAGE), 200)
            }
        }
    }

    private var selectedIcon: DesktopIcon? = null

    private fun openIcon(ic: DesktopIcon) {
        when (ic.type) {
            "exe" -> WineRunner.run(this, ic.value)
            "app" -> {
                if (ic.value.contains("ExplorerActivity")) {
                    startActivity(Intent(this, ExplorerActivity::class.java))
                } else if (ic.value == "android.settings.SETTINGS") {
                    startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
                } else {
                    try {
                        val cmp = ComponentName.unflattenFromString(ic.value)
                        if (cmp != null) startActivity(Intent().setComponent(cmp))
                    } catch (_: Exception) { }
                }
            }
        }
    }

    private fun populateStartMenu() {
        val leftCol = findViewById<LinearLayout>(R.id.startMenuLeft)
        val rightCol = findViewById<LinearLayout>(R.id.startMenuRight)
        leftCol.removeAllViews()
        rightCol.removeAllViews()

        val pm = packageManager
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
            .sortedBy { pm.getApplicationLabel(it).toString() }

        for (app in apps.take(12)) {
            val btn = Button(this).apply {
                text = pm.getApplicationLabel(app).toString()
                setOnClickListener {
                    val i = pm.getLaunchIntentForPackage(app.packageName)
                    if (i != null) startActivity(i)
                }
            }
            leftCol.addView(btn)
        }

        for (ic in desktopIcons.filter { it.type == "exe" }) {
            val btn = Button(this).apply {
                text = ic.label
                setOnClickListener { WineRunner.run(this@HomeActivity, ic.value) }
            }
            leftCol.addView(btn)
        }

        val allProg = Button(this).apply {
            text = "All Programs \u25B6"
            setOnClickListener { /* expand */ }
        }
        leftCol.addView(allProg)

        val items = listOf(
            "My Computer" to { startActivity(Intent(this, ExplorerActivity::class.java)) },
            "Control Panel" to { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) },
            "Wine Setup" to { startActivity(Intent(this, SetupActivity::class.java)) },
            "Turn Off Computer" to { finishAffinity() }
        )
        for ((label, action) in items) {
            val iconRes = when (label) {
                "My Computer" -> R.drawable.ic_my_computer
                "Control Panel" -> R.drawable.ic_control_panel
                else -> R.drawable.ic_folder
            }
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val iv = ImageView(this).apply {
                setImageResource(iconRes)
                layoutParams = LinearLayout.LayoutParams(32, 32)
            }
            val tv = TextView(this).apply { text = label; setPadding(8, 0, 0, 0) }
            row.addView(iv); row.addView(tv)
            row.setOnClickListener { action() }
            rightCol.addView(row)
        }
    }

    override fun onCreateContextMenu(menu: ContextMenu?, v: View?, menuInfo: ContextMenu.ContextMenuInfo?) {
        super.onCreateContextMenu(menu, v, menuInfo)
        menu?.add(0, 1, 0, "Open")
        menu?.add(0, 2, 0, "Remove Shortcut")
        menu?.add(0, 3, 0, "Properties")
    }

    override fun onContextItemSelected(item: android.view.MenuItem): Boolean {
        val ic = selectedIcon ?: return super.onContextItemSelected(item)
        when (item.itemId) {
            1 -> openIcon(ic)
            2 -> {
                desktopIcons.remove(ic)
                saveDesktopIcons()
                renderDesktop()
            }
            3 -> {
                AlertDialog.Builder(this)
                    .setTitle("Properties")
                    .setMessage("${ic.label}\nType: ${ic.type}\nValue: ${ic.value}")
                    .setPositiveButton("OK", null)
                    .show()
            }
        }
        return true
    }
}
