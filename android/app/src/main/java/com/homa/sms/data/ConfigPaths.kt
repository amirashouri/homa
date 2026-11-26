package com.homa.sms.data

import android.content.Context
import java.io.File

object ConfigPaths {
    private const val FILE_NAME = "homa_rules.json"

    fun configFile(context: Context): File = File(context.filesDir, FILE_NAME)

    fun configPath(context: Context): String = configFile(context).absolutePath
}
