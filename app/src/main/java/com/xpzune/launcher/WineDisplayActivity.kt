package com.xpzune.launcher

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.util.Log
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.Button
import android.widget.LinearLayout
import dalvik.system.PathClassLoader
import java.io.File
import java.lang.reflect.Method

class WineDisplayActivity : Activity() {
    private lateinit var surfaceView: SurfaceView
    private var x11Surface: Surface? = null
    private var cmdEntryPoint: Any? = null  // com.termux.x11.CmdEntryPoint instance (in-process)
    private var xConnectionFd: Int = -1

    // Broadcast receiver kept as a fallback for externally started X servers.
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val bundle = intent.getBundleExtra(null) ?: intent.extras
            val binder = bundle?.getBinder(null)
            if (binder != null) connectBinder(binder)
        }
    }

    private val surfaceCallback = object : SurfaceHolder.Callback {
        override fun surfaceCreated(h: SurfaceHolder) { x11Surface = h.surface; pushSurface() }
        override fun surfaceChanged(h: SurfaceHolder, format: Int, w: Int, height: Int) { x11Surface = h.surface; pushSurface() }
        override fun surfaceDestroyed(h: SurfaceHolder) { x11Surface = null }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_wine_display)

        val bar = findViewById<LinearLayout>(R.id.floatingBar)
        val tbBg = ZuneAssetLoader.loadBitmap(this, "bg_taskbar_zune")
        if (tbBg != null) bar.background = tbBg

        surfaceView = findViewById(R.id.x11Surface)
        surfaceView.holder.addCallback(surfaceCallback)

        val kbBtn = findViewById<Button>(R.id.btnKeyboard)
        val mouseBtn = findViewById<Button>(R.id.btnMouse)
        val exitBtn = findViewById<Button>(R.id.btnExit)
        kbBtn.setOnClickListener { try { sendBroadcast(Intent("com.termux.x11.KEYBOARD_TOGGLE")) } catch (_: Exception) { } }
        mouseBtn.setOnClickListener { try { sendBroadcast(Intent("com.termux.x11.MOUSE_TOGGLE")) } catch (_: Exception) { } }
        exitBtn.setOnClickListener { finish() }

        val filter = IntentFilter("com.termux.x11.CmdEntryPoint.ACTION_START")
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            else registerReceiver(receiver, filter)
        } catch (_: Exception) { }

        // Start the X server in-process so the binder reaches us directly.
        startInProcessXServer()
    }

    private fun startInProcessXServer() {
        Thread {
            try {
                val pm = packageManager
                val info = try { pm.getApplicationInfo("com.termux.x11", 0) } catch (_: PackageManager.NameNotFoundException) { null }
                if (info == null) {
                    Log.w("WineDisplay", "Termux:X11 not installed; cannot start X server in-process")
                    return@Thread
                }
                val apkPath = info.sourceDir
                // Set XKB_CONFIG_ROOT before native start() (native checks getenv).
                setEnv("XKB_CONFIG_ROOT", findXkbRoot())
                val cl = PathClassLoader(apkPath, null, ClassLoader.getSystemClassLoader())
                val cls = cl.loadClass("com.termux.x11.CmdEntryPoint")
                // initEntryPoint() loads libXlorie.so from the APK classloader.
                val init = cls.getDeclaredMethod("initEntryPoint")
                init.isAccessible = true
                init.invoke(null)
                // Instantiate: constructor calls native start() which spawns the server thread and returns.
                val ctor = cls.getDeclaredConstructor(Array<String>::class.java)
                ctor.isAccessible = true
                val instance = ctor.newInstance(arrayOf(":0"))
                cmdEntryPoint = instance
                // Now call windowChanged with our surface (in-process, no IPC).
                pushSurfaceInstance(instance)
                // Obtain X connection fd.
                val getXConn = cls.getMethod("getXConnection")
                val pfd = getXConn.invoke(instance) as? ParcelFileDescriptor
                if (pfd != null) xConnectionFd = pfd.detachFd()
            } catch (e: Exception) {
                Log.e("WineDisplay", "in-process X server start failed", e)
            }
        }.start()
    }

    private fun findXkbRoot(): String {
        // Prefer Termux's xkb dir.
        val termuxXkb = "/data/data/com.termux/files/usr/share/X11/xkb"
        if (File(termuxXkb).exists()) return termuxXkb
        // Fallback to rootfs xkb.
        val rootfsXkb = File(filesDir, "rootfs/usr/share/X11/xkb")
        if (rootfsXkb.exists()) return rootfsXkb.absolutePath
        return termuxXkb
    }

    private fun setEnv(name: String, value: String) {
        try {
            android.system.Os.setenv(name, value, true)
        } catch (_: Exception) {
            try {
                val env = System.getenv()
                val clazz = env.javaClass
                val field = clazz.getDeclaredField("m")
                field.isAccessible = true
                @Suppress("UNCHECKED_CAST")
                val map = field.get(env) as MutableMap<String, String>
                map[name] = value
            } catch (_: Exception) { }
        }
    }

    private fun pushSurface() {
        val surf = x11Surface ?: return
        val inst = cmdEntryPoint ?: return
        pushSurfaceInstance(inst, surf)
    }

    private fun pushSurfaceInstance(instance: Any, surf: Surface? = x11Surface) {
        val s = surf ?: return
        try {
            val m = instance.javaClass.getMethod("windowChanged", Surface::class.java)
            m.invoke(instance, s)
        } catch (e: Exception) {
            Log.e("WineDisplay", "windowChanged failed", e)
        }
    }

    private fun connectBinder(binder: IBinder) {
        // Fallback path for externally started X servers (Termux:X11 app).
        try {
            // Use the AIDL interface.
            val cls = Class.forName("com.termux.x11.ICmdEntryInterface\$Stub")
            val asInterface = cls.getMethod("asInterface", IBinder::class.java)
            val svc = asInterface.invoke(null, binder)
            // store; hand over surface
            cmdEntryPoint = svc
            pushSurface()
        } catch (e: Exception) {
            Log.e("WineDisplay", "connectBinder failed", e)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try { unregisterReceiver(receiver) } catch (_: Exception) { }
        cmdEntryPoint = null
    }
}
