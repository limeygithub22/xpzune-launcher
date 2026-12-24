package com.xpzune.launcher

import android.content.Context
import android.content.Intent
import java.io.File

object WineRunner {
    fun run(ctx: Context, exePath: String) {
        val nativeDir = ctx.applicationInfo.nativeLibraryDir
        val proot = File(nativeDir, "libproot.so")
        val rootfs = File(ctx.filesDir, "rootfs")
        // Ensure X11 socket directory exists so Wine (DISPLAY=:0) can connect.
        File(rootfs, "tmp/.X11-unix").mkdirs()
        val wineExePathInRoot = if (exePath.startsWith("/storage/emulated/0")) exePath.replace("/storage/emulated/0", "/sdcard") else exePath
        val cmd = listOf(
            proot.absolutePath,
            "-r", rootfs.absolutePath,
            "-b", "/dev",
            "-b", "/proc",
            "-b", "/sdcard",
            "-b", "/tmp",
            "/usr/bin/env",
            "DISPLAY=:0",
            "BOX64_NOBANNER=1",
            "box64",
            "wine",
            wineExePathInRoot
        )
        Thread {
            try {
                val pb = ProcessBuilder(cmd)
                pb.environment()["LD_LIBRARY_PATH"] = nativeDir
                pb.redirectErrorStream(true)
                val p = pb.start()
                // Launch display activity
                val i = Intent(ctx, WineDisplayActivity::class.java)
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(i)
                p.waitFor()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }.start()
    }
}
