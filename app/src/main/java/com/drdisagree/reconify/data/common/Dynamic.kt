package com.drdisagree.reconify.data.common

import com.drdisagree.reconify.app.Reconify.Companion.appContext
import java.io.File

object Dynamic {

    // Overlay compiler tools
    val DATA_DIR: String = appContext.filesDir.absolutePath
    val BIN_DIR = appContext.dataDir.toString() + "/bin"
    val AAPT2 = File(BIN_DIR, "libaapt2.so")
    val ZIPALIGN = File(BIN_DIR, "libzipalign.so")
}
