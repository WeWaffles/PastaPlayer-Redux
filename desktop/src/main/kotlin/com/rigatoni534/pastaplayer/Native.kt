package com.rigatoni534.pastaplayer

import java.io.File

/** The app as it's released: compiled to machine code, with no Java next to it. */
object Native {
    /** Whether this is that one, and not the app on Java that's used while working on it. */
    val isIt: Boolean = System.getProperty("org.graalvm.nativeimage.imagecode") == "runtime"

    /**
     * Java's window code and Skia look for their files where Java is installed. Here those are next to the app.
     * Has to come before anything opens a window or draws.
     */
    fun settle() {
        if (!isIt) return
        val folder = ProcessHandle.current().info().command().map { File(it).absoluteFile.parent }.orElse(null) ?: return
        fun set(key: String, value: String) { if (System.getProperty(key) == null) System.setProperty(key, value) }
        set("java.home", folder)
        set("skiko.library.path", folder)
        set("compose.application.configure.swing.globals", "true")
        // On a desktop with GTK, Java would dress its own dialogs (the folder picker) in GTK's theme. That code looks up
        // too much by name to be in here, and the app wouldn't open. Java's own look has all it needs.
        if (!PcFiles.windows && !PcFiles.mac) set("swing.systemlaf", "javax.swing.plaf.metal.MetalLookAndFeel")
    }
}
