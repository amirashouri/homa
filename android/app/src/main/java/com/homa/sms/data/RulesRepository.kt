package com.homa.sms.data

import android.content.Context
import uniffi.homa_core.FilterConfig
import uniffi.homa_core.loadConfig
import uniffi.homa_core.saveConfig

/** Thin wrapper over the UniFFI-generated config API. */
class RulesRepository(context: Context) {
    private val path = ConfigPaths.configPath(context)

    fun load(): FilterConfig = loadConfig(path)

    fun save(config: FilterConfig) {
        saveConfig(path, config)
    }
}
