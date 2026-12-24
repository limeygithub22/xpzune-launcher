package com.xpzune.launcher

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.*
import java.io.File

class SetupActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var pickBtn: Button
    private lateinit var downloadBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setup)

        status = findViewById(R.id.statusText)
        progressBar = findViewById(R.id.progressBar)
        pickBtn = findViewById(R.id.pickButton)
        downloadBtn = findViewById(R.id.downloadButton)
        findViewById<Button>(R.id.bundledButton).setOnClickListener {
            if (!SetupManager.hasBundledRootfs(this)) {
                status.text = "No bundled rootfs in assets."
                return@setOnClickListener
            }
            status.text = "Installing bundled rootfs..."
            Thread {
                val ok = SetupManager.installFromAssets(this) { msg ->
                    runOnUiThread { status.text = msg }
                }
                runOnUiThread {
                    if (ok) { status.text = "Done. Returning to desktop."; finish() }
                    else { status.text = "Install failed." }
                }
            }.start()
        }

        // Auto-install bundled rootfs on first boot if present and not installed.
        if (!SetupManager.isInstalled(this) && SetupManager.hasBundledRootfs(this)) {
            status.text = "Installing bundled rootfs..."
            Thread {
                val ok = SetupManager.installFromAssets(this) { msg ->
                    runOnUiThread { status.text = msg }
                }
                runOnUiThread {
                    if (ok) { status.text = "Done. Returning to desktop."; finish() }
                    else { status.text = "Install failed." }
                }
            }.start()
        }

        pickBtn.setOnClickListener {
            val i = Intent(Intent.ACTION_GET_CONTENT)
            i.type = "*/*"
            startActivityForResult(i, 100)
        }
        downloadBtn.setOnClickListener {
            status.text = "Downloading rootfs..."
            Thread {
                val file = SetupManager.downloadRootfs(this, SetupManager.ROOTFS_URL) { msg ->
                    runOnUiThread { status.text = msg }
                }
                if (file != null && file.exists()) {
                    runOnUiThread { status.text = "Installing..." }
                    val ok = SetupManager.installFromUri(this, android.net.Uri.fromFile(file)) { msg ->
                        runOnUiThread { status.text = msg }
                    }
                    runOnUiThread {
                        if (ok) {
                            status.text = "Done. Returning to desktop."
                            finish()
                        } else {
                            status.text = "Install failed."
                        }
                    }
                } else {
                    runOnUiThread { status.text = "Download failed. Use file picker." }
                }
            }.start()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 100 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            status.text = "Installing..."
            Thread {
                val ok = SetupManager.installFromUri(this, uri) { msg ->
                    runOnUiThread { status.text = msg }
                }
                runOnUiThread {
                    if (ok) {
                        status.text = "Done. Returning to desktop."
                        finish()
                    } else {
                        status.text = "Install failed."
                    }
                }
            }.start()
        }
    }
}
