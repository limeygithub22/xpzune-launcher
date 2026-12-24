package com.xpzune.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.tukaani.xz.XZInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object SetupManager {
    const val ROOTFS_URL = "https://github.com/Ilya114/Box64Droid/releases/download/stable/box64droid-rootfs.tar.xz"

    fun rootfsDir(ctx: Context): File = File(ctx.filesDir, "rootfs")

    fun isInstalled(ctx: Context): Boolean {
        val root = rootfsDir(ctx)
        return root.exists() && (root.listFiles()?.isNotEmpty() == true)
    }

    fun downloadRootfs(ctx: Context, url: String, onProgress: (String) -> Unit): File? {
        return try {
            onProgress("Downloading rootfs...")
            val file = File(ctx.cacheDir, "rootfs_download.txz")
            val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 30000
            conn.readTimeout = 60000
            conn.connect()
            val input = conn.inputStream
            val output = FileOutputStream(file)
            val buffer = ByteArray(8192)
            var total = 0
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                output.write(buffer, 0, read)
                total += read
                onProgress("Downloading... ${total / 1024} KB")
            }
            output.close()
            input.close()
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun extractTarXz(ctx: Context, input: java.io.InputStream, onProgress: (String) -> Unit): Boolean {
        return try {
            onProgress("Extracting rootfs...")
            val xz = XZInputStream(input)
            val tar = TarArchiveInputStream(xz)
            val root = rootfsDir(ctx)
            root.mkdirs()
            var entry = tar.nextEntry
            while (entry != null) {
                val out = File(root, entry.name)
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    FileOutputStream(out).use { fos ->
                        tar.copyTo(fos)
                    }
                    if (entry.mode and 0b001000000 != 0) out.setExecutable(true)
                }
                entry = tar.nextEntry
            }
            tar.close()
            onProgress("Configuring Wine theme...")
            injectZuneTheme(ctx)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun installFromUri(ctx: Context, uri: Uri, onProgress: (String) -> Unit): Boolean {
        return try {
            val input = ctx.contentResolver.openInputStream(uri) ?: return false
            extractTarXz(ctx, input, onProgress)
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun hasBundledRootfs(ctx: Context): Boolean {
        return try {
            ctx.assets.list("")?.contains("rootfs.tar.xz") == true ||
                ctx.assets.list("")?.contains("rootfs.txz") == true
        } catch (_: Exception) { false }
    }

    fun installFromAssets(ctx: Context, onProgress: (String) -> Unit): Boolean {
        return try {
            val name = if (ctx.assets.list("")?.contains("rootfs.tar.xz") == true) "rootfs.tar.xz" else "rootfs.txz"
            onProgress("Extracting bundled rootfs...")
            val input = ctx.assets.open(name)
            extractTarXz(ctx, input, onProgress)
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun injectZuneTheme(ctx: Context) {
        val root = rootfsDir(ctx)
        val themeDir = File(root, "root/.wine/drive_c/Windows/Resources/Themes/Zune")
        themeDir.mkdirs()
        // Copy from assets
        try {
            val am = ctx.assets
            val files = am.list("zune_theme") ?: emptyArray()
            for (f in files) {
                val out = File(themeDir, f)
                am.open("zune_theme/$f").use { inp ->
                    FileOutputStream(out).use { outp -> inp.copyTo(outp) }
                }
            }
        } catch (_: Exception) { }
        // append user.reg keys
        val userReg = File(root, "root/.wine/user.reg")
        userReg.parentFile?.mkdirs()
        val keys = """
[Software\\Microsoft\\Windows\\CurrentVersion\\ThemeManager]
"DllName"=str(2):"C:\\Windows\\Resources\\Themes\\Zune\\Zune.msstyles"
"ColorName"="NormalColor"
"SizeName"="NormalSize"
"ThemeActive"="1"
""".trimIndent()
        val existing = if (userReg.exists()) userReg.readText() else ""
        if (!existing.contains("ThemeManager")) {
            userReg.appendText("\n$keys\n")
        }
    }
}
