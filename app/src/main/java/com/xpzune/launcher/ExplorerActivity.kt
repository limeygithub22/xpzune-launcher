package com.xpzune.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.*
import java.io.File

class ExplorerActivity : Activity() {
    private lateinit var titleBar: LinearLayout
    private lateinit var titleText: TextView
    private lateinit var addressBar: TextView
    private lateinit var list: ListView
    private lateinit var statusBar: TextView
    private var currentDir: File? = null
    private var inMyComputer: Boolean = false
    private val locations = mutableListOf<Location>()

    data class Location(val name: String, val path: String?, val icon: Int, val action: (() -> Unit)? = null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_explorer)

        titleBar = findViewById(R.id.titleBar)
        val tbBg = ZuneAssetLoader.loadBitmap(this, "bg_titlebar_active")
        if (tbBg != null) titleBar.background = tbBg

        titleText = findViewById(R.id.titleText)
        addressBar = findViewById(R.id.addressBar)
        list = findViewById(R.id.fileList)
        statusBar = findViewById(R.id.statusText)

        val upBtn = findViewById<Button>(R.id.upButton)
        upBtn.setOnClickListener { navigateUp() }

        val closeBtn = findViewById<ImageButton>(R.id.closeButton)
        closeBtn.background = ZuneAssetLoader.closeButtonStates(this)
        closeBtn.setOnClickListener { finish() }

        val pathArg = intent.getStringExtra("path")
        when {
            pathArg == null || pathArg == "mycomputer" || pathArg == "root" -> showMyComputer()
            pathArg == "wine" -> {
                val wineRoot = File(filesDir, "rootfs/root/.wine/drive_c")
                openDir(if (wineRoot.exists()) wineRoot else File("/storage/emulated/0"))
            }
            else -> {
                val f = File(pathArg)
                openDir(if (f.exists()) f else File("/storage/emulated/0"))
            }
        }

        list.setOnItemClickListener { _, _, pos, _ ->
            val item = list.adapter.getItem(pos)
            when (item) {
                is File -> {
                    if (item.isDirectory) openDir(item)
                    else if (item.name.endsWith(".exe", true)) WineRunner.run(this, item.absolutePath)
                }
                is Location -> {
                    if (item.action != null) item.action.invoke()
                    else if (item.path != null) openDir(File(item.path))
                }
            }
        }
        list.setOnItemLongClickListener { _, _, pos, _ ->
            val item = list.adapter.getItem(pos)
            if (item is File && item.name.endsWith(".exe", true)) {
                val menu = PopupMenu(this, list)
                menu.menu.add("Pin to Desktop")
                menu.menu.add("Pin to Start Menu")
                menu.setOnMenuItemClickListener { m ->
                    when (m.title) {
                        "Pin to Desktop", "Pin to Start Menu" -> pinExe(item)
                    }
                    true
                }
                menu.show()
            }
            true
        }
    }

    private fun showMyComputer() {
        inMyComputer = true
        currentDir = null
        titleText.text = "My Computer"
        addressBar.text = "My Computer"
        locations.clear()
        // Internal storage
        val internal = File("/storage/emulated/0")
        if (internal.exists()) locations.add(Location("Local Disk (C:)", internal.absolutePath, R.drawable.ic_my_computer))
        // Removable storage
        val storageRoot = File("/storage")
        storageRoot.listFiles()?.forEach { f ->
            if (f.isDirectory && f.name != "emulated" && f.name != "self" && f.exists()) {
                locations.add(Location("Removable Disk (${f.name})", f.absolutePath, R.drawable.ic_my_computer))
            }
        }
        // Wine drive
        val wineRoot = File(filesDir, "rootfs/root/.wine/drive_c")
        if (wineRoot.exists()) locations.add(Location("Wine Drive (Z:)", wineRoot.absolutePath, R.drawable.ic_folder))
        // Control Panel
        locations.add(Location("Control Panel", null, R.drawable.ic_control_panel) {
            startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
        })
        val adapter = LocationAdapter(this, locations)
        list.adapter = adapter
        statusBar.text = "${locations.size} objects"
    }

    private fun openDir(dir: File) {
        inMyComputer = false
        currentDir = dir
        titleText.text = dir.name.ifEmpty { dir.absolutePath }
        browse(dir)
    }

    private fun browse(dir: File) {
        addressBar.text = dir.absolutePath
        val files = dir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: emptyList()
        list.adapter = FileAdapter(this, files)
        statusBar.text = "${files.size} objects"
    }

    private fun navigateUp() {
        if (inMyComputer) return
        val parent = currentDir?.parentFile
        if (parent != null && parent.exists() && parent != currentDir) {
            if (parent.absolutePath == "/storage" || parent.absolutePath == "/") {
                showMyComputer()
            } else {
                currentDir = parent
                browse(parent)
            }
        } else {
            showMyComputer()
        }
    }

    override fun onBackPressed() {
        if (!inMyComputer) navigateUp() else super.onBackPressed()
    }

    private fun pinExe(f: File) {
        val prefs = getSharedPreferences("desktop", Context.MODE_PRIVATE)
        val json = prefs.getString("icons", "[]")
        val arr = org.json.JSONArray(json)
        val o = org.json.JSONObject()
        o.put("label", f.nameWithoutExtension)
        o.put("type", "exe")
        o.put("value", f.absolutePath)
        arr.put(o)
        prefs.edit().putString("icons", arr.toString()).apply()
        Toast.makeText(this, "Pinned ${f.name}", Toast.LENGTH_SHORT).show()
    }

    class LocationAdapter(ctx: Context, private val items: List<Location>) : ArrayAdapter<Location>(ctx, 0, items) {
        override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
            val v = convertView ?: View.inflate(context, android.R.layout.simple_list_item_1, null) as? TextView ?: TextView(context)
            val tv = v as TextView
            val loc = getItem(position)!!
            tv.text = loc.name
            tv.setCompoundDrawablesWithIntrinsicBounds(loc.icon, 0, 0, 0)
            tv.compoundDrawablePadding = 8
            return tv
        }
        override fun getCount(): Int = items.size
        override fun getItem(position: Int): Location = items[position]
    }

    class FileAdapter(ctx: Context, private val files: List<File>) : ArrayAdapter<File>(ctx, android.R.layout.simple_list_item_1, files) {
        override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
            val v = super.getView(position, convertView, parent) as TextView
            val f = getItem(position)!!
            v.text = f.name
            val icon = if (f.isDirectory) R.drawable.ic_folder else if (f.name.endsWith(".exe", true)) R.drawable.ic_exe else R.drawable.ic_folder
            v.setCompoundDrawablesWithIntrinsicBounds(icon, 0, 0, 0)
            v.compoundDrawablePadding = 8
            return v
        }
    }
}
