package com.xpzune.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.*
import java.io.File

class ExplorerActivity : Activity() {
    private lateinit var list: ListView
    private lateinit var addressBar: TextView
    private lateinit var titleBar: LinearLayout
    private var currentDir: File = File("/storage/emulated/0")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_explorer)

        titleBar = findViewById(R.id.titleBar)
        val tbBg = ZuneAssetLoader.loadBitmap(this, "bg_titlebar_active")
        if (tbBg != null) titleBar.background = tbBg

        val upBtn = findViewById<ImageButton>(R.id.upButton)
        upBtn.setOnClickListener { navigateUp() }

        val closeBtn = findViewById<ImageButton>(R.id.closeButton)
        val closeN = ZuneAssetLoader.loadBitmap(this, "btn_close_normal")
        val closeP = ZuneAssetLoader.loadBitmap(this, "btn_close_pressed")
        if (closeN != null) closeBtn.background = closeN
        closeBtn.setOnClickListener { finish() }
        closeBtn.setOnTouchListener { _, e ->
            if (e.action == android.view.MotionEvent.ACTION_DOWN) closeBtn.background = closeP ?: closeN
            if (e.action == android.view.MotionEvent.ACTION_UP) closeBtn.background = closeN
            false
        }

        addressBar = findViewById(R.id.addressBar)
        list = findViewById(R.id.fileList)
        val wineRoot = File(filesDir, "rootfs/root/.wine/drive_c")
        val pathArg = intent.getStringExtra("path")
        if (pathArg == "wine") currentDir = wineRoot
        if (!currentDir.exists()) currentDir = File("/storage/emulated/0")
        browse(currentDir)

        list.setOnItemClickListener { _, _, pos, _ ->
            val f = (list.adapter as FileAdapter).getItem(pos) as File
            if (f.isDirectory) {
                currentDir = f
                browse(f)
            } else if (f.name.endsWith(".exe", true)) {
                WineRunner.run(this, f.absolutePath)
            }
        }
        list.setOnItemLongClickListener { _, _, pos, _ ->
            val f = (list.adapter as FileAdapter).getItem(pos) as File
            if (f.name.endsWith(".exe", true)) {
                val menu = PopupMenu(this, list)
                menu.menu.add("Pin to Desktop")
                menu.menu.add("Pin to Start Menu")
                menu.setOnMenuItemClickListener { item ->
                    when (item.title) {
                        "Pin to Desktop" -> pinExe(f)
                        "Pin to Start Menu" -> pinExe(f)
                    }
                    true
                }
                menu.show()
            }
            true
        }
    }

    private fun browse(dir: File) {
        addressBar.text = dir.absolutePath
        val files = dir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: emptyList()
        list.adapter = FileAdapter(this, files)
    }

    private fun navigateUp() {
        currentDir.parentFile?.let { parent ->
            if (parent.exists()) {
                currentDir = parent
                browse(currentDir)
            }
        }
    }

    override fun onBackPressed() {
        if (currentDir.parentFile != null && currentDir != File("/storage/emulated/0") && currentDir != File(filesDir, "rootfs/root/.wine/drive_c")) {
            navigateUp()
        } else {
            super.onBackPressed()
        }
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

    class FileAdapter(ctx: Context, private val files: List<File>) : ArrayAdapter<File>(ctx, android.R.layout.simple_list_item_1, files) {
        override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
            val v = super.getView(position, convertView, parent) as TextView
            val f = getItem(position)!!
            v.text = f.name
            val icon = if (f.isDirectory) R.drawable.ic_folder else if (f.name.endsWith(".exe", true)) R.drawable.ic_exe else R.drawable.ic_folder
            v.setCompoundDrawablesWithIntrinsicBounds(icon, 0, 0, 0)
            return v
        }
    }
}
