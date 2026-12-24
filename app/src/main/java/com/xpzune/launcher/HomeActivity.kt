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
    private var allProgramsOpen: Boolean = false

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
        desktopGrid.setOnClickListener {
            if (startMenu.visibility == View.VISIBLE) toggleStartMenu()
        }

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

        // Header user name
        findViewById<TextView>(R.id.startMenuUser).text = "User"

        val pm = packageManager
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
            .sortedBy { pm.getApplicationLabel(it).toString() }

        if (allProgramsOpen) {
            buildAllProgramsPane(leftCol, apps, pm)
        } else {
            buildNormalLeftPane(leftCol, apps, pm)
        }

        // Right column items
        addRightItem(rightCol, "My Documents", R.drawable.ic_folder) { toggleStartMenu() }
        addRightItem(rightCol, "My Recent Documents", R.drawable.ic_folder) { toggleStartMenu() }
        addRightItem(rightCol, "My Pictures", R.drawable.ic_folder) { toggleStartMenu() }
        addRightItem(rightCol, "My Music", R.drawable.ic_folder) { toggleStartMenu() }
        addRightItem(rightCol, "My Computer", R.drawable.ic_my_computer) { startActivity(Intent(this, ExplorerActivity::class.java)); toggleStartMenu() }
        addRightItem(rightCol, "My Network Places", R.drawable.xp_shell_18) { toggleStartMenu() }
        addDivider(rightCol, true)
        addRightItem(rightCol, "Control Panel", R.drawable.ic_control_panel) { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)); toggleStartMenu() }
        addRightItem(rightCol, "Printers and Faxes", R.drawable.ic_control_panel) { toggleStartMenu() }
        addDivider(rightCol, true)
        addRightItem(rightCol, "Help and Support", R.drawable.ic_folder) { toggleStartMenu() }
        addRightItem(rightCol, "Search", R.drawable.xp_shell_25) { toggleStartMenu() }
        addRightItem(rightCol, "Run...", R.drawable.xp_shell_26) { toggleStartMenu() }

        // Footer buttons
        findViewById<Button>(R.id.btnLogOff).setOnClickListener { /* log off */ }
        findViewById<Button>(R.id.btnTurnOff).setOnClickListener { finishAffinity() }
    }

    private fun buildNormalLeftPane(leftCol: LinearLayout, apps: List<android.content.pm.ApplicationInfo>, pm: PackageManager) {
        // Real pinned apps: a browser and an email client if installed.
        val browser = apps.firstOrNull { ai ->
            val p = ai.packageName.lowercase()
            p.contains("chrome") || p.contains("firefox") || p.contains("browser") || p.contains("edge") || p.contains("opera") || p.contains("samsung")
        }
        val email = apps.firstOrNull { ai ->
            val p = ai.packageName.lowercase()
            p.contains("mail") || p.contains("gmail") || p.contains("outlook") || p.contains("email")
        }
        val pinned = listOfNotNull(browser, email).distinct()
        val fallbackPinned = if (pinned.isEmpty()) apps.take(2) else pinned
        for (ai in fallbackPinned) {
            addLeftPinnedApp(leftCol, ai, pm)
        }

        addDivider(leftCol, false)

        // Recent / frequent apps
        val recent = apps.filter { it !in fallbackPinned }.take(6)
        for (app in recent) {
            addLeftItem(leftCol, pm.getApplicationLabel(app).toString(), R.drawable.xp_shell_12) {
                val i = pm.getLaunchIntentForPackage(app.packageName)
                if (i != null) startActivity(i)
                toggleStartMenu()
            }
        }

        // Pinned exe shortcuts
        for (ic in desktopIcons.filter { it.type == "exe" }) {
            addLeftItem(leftCol, ic.label, R.drawable.ic_exe) { WineRunner.run(this@HomeActivity, ic.value); toggleStartMenu() }
        }

        // All Programs at bottom
        val allProgRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 6, 4, 6)
            setBackgroundResource(R.drawable.start_item_selector)
            addView(ImageView(this@HomeActivity).apply {
                setImageResource(R.drawable.xp_shell_12)
                layoutParams = LinearLayout.LayoutParams(32, 32)
            })
            val tv = TextView(this@HomeActivity).apply {
                text = "All Programs  \u25B6"
                setTextColor(resources.getColorStateList(R.color.start_item_text_left, theme))
                textSize = 11f
                setPadding(6, 0, 0, 0)
                setTypeface(null, android.graphics.Typeface.BOLD)
            }
            addView(tv)
            setOnClickListener {
                allProgramsOpen = true
                populateStartMenu()
            }
        }
        leftCol.addView(allProgRow)
    }

    private fun buildAllProgramsPane(leftCol: LinearLayout, apps: List<android.content.pm.ApplicationInfo>, pm: PackageManager) {
        // Back button
        val backRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 6, 4, 6)
            setBackgroundResource(R.drawable.start_item_selector)
            addView(ImageView(this@HomeActivity).apply {
                setImageResource(R.drawable.xp_shell_12)
                layoutParams = LinearLayout.LayoutParams(32, 32)
            })
            val tv = TextView(this@HomeActivity).apply {
                text = "\u25C0  Back"
                setTextColor(resources.getColorStateList(R.color.start_item_text_left, theme))
                textSize = 11f
                setPadding(6, 0, 0, 0)
                setTypeface(null, android.graphics.Typeface.BOLD)
            }
            addView(tv)
            setOnClickListener {
                allProgramsOpen = false
                populateStartMenu()
            }
        }
        leftCol.addView(backRow)
        addDivider(leftCol, false)

        for (app in apps) {
            addLeftItem(leftCol, pm.getApplicationLabel(app).toString(), R.drawable.xp_shell_12) {
                val i = pm.getLaunchIntentForPackage(app.packageName)
                if (i != null) startActivity(i)
                toggleStartMenu()
            }
        }
    }

    private fun addLeftPinnedApp(parent: LinearLayout, ai: android.content.pm.ApplicationInfo, pm: PackageManager) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 6, 4, 6)
            setBackgroundResource(R.drawable.start_item_selector)
        }
        val iv = ImageView(this).apply {
            setImageDrawable(pm.getApplicationIcon(ai))
            layoutParams = LinearLayout.LayoutParams(32, 32)
        }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(6, 0, 0, 0) }
        val intentTv = TextView(this).apply {
            text = pm.getApplicationLabel(ai).toString()
            textSize = 11f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(resources.getColorStateList(R.color.start_item_text_left, theme))
        }
        val progTv = TextView(this).apply {
            text = if (ai.packageName.contains("mail", true)) "E-mail" else "Internet"
            textSize = 10f
            setTextColor(Color.parseColor("#808080"))
        }
        col.addView(intentTv); col.addView(progTv)
        row.addView(iv); row.addView(col)
        row.setOnClickListener {
            val i = pm.getLaunchIntentForPackage(ai.packageName)
            if (i != null) startActivity(i)
            toggleStartMenu()
        }
        parent.addView(row)
    }

    private fun addLeftItem(parent: LinearLayout, label: String, iconRes: Int, action: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 4, 4, 4)
            setBackgroundResource(R.drawable.start_item_selector)
        }
        val iv = ImageView(this).apply {
            setImageResource(iconRes)
            layoutParams = LinearLayout.LayoutParams(32, 32)
        }
        val tv = TextView(this).apply {
            text = label
            textSize = 11f
            setTextColor(resources.getColorStateList(R.color.start_item_text_left, theme))
            setPadding(6, 0, 0, 0)
        }
        row.addView(iv); row.addView(tv)
        row.setOnClickListener { action() }
        parent.addView(row)
    }

    private fun addRightItem(parent: LinearLayout, label: String, iconRes: Int, action: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 4, 4, 4)
            setBackgroundResource(R.drawable.start_item_selector)
        }
        val iv = ImageView(this).apply {
            setImageResource(iconRes)
            layoutParams = LinearLayout.LayoutParams(24, 24)
        }
        val tv = TextView(this).apply {
            text = label
            textSize = 10f
            setTextColor(resources.getColorStateList(R.color.start_item_text_right, theme))
            setTypeface(null, if (label.startsWith("My ")) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
            setPadding(6, 0, 0, 0)
        }
        row.addView(iv); row.addView(tv)
        row.setOnClickListener { action() }
        parent.addView(row)
    }

    private fun addDivider(parent: LinearLayout, light: Boolean) {
        val d = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
            setBackgroundColor(if (light) Color.parseColor("#AEBAD6") else Color.parseColor("#D0D0D0"))
        }
        parent.addView(d)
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
