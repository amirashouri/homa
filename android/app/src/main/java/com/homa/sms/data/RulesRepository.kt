package com.homa.sms.data

import android.content.Context
import java.io.File
import uniffi.homa_core.FilterConfig
import uniffi.homa_core.exportRulesJson
import uniffi.homa_core.importRulesJson
import uniffi.homa_core.loadConfig
import uniffi.homa_core.mergeConfigs
import uniffi.homa_core.saveConfig

/** Thin wrapper over the UniFFI-generated config API. */
class RulesRepository(context: Context) {
    private val path = ConfigPaths.configPath(context)
    private val context = context.applicationContext

    fun load(): FilterConfig = loadConfig(path)

    fun save(config: FilterConfig) {
        saveConfig(path, config)
    }

    /**
     * Shipped defaults from the Rust core: a path that never exists makes
     * `load_config` return `FilterConfig::default()` without touching disk.
     * This keeps Android's "reset to defaults" in sync with the core (and iOS)
     * instead of duplicating the Persian rule list.
     */
    fun defaults(): FilterConfig = loadConfig(defaultsPath)

    fun exportJson(config: FilterConfig): String = exportRulesJson(config)

    fun importJson(json: String): FilterConfig = importRulesJson(json)

    fun merge(base: FilterConfig, incoming: FilterConfig): FilterConfig =
        mergeConfigs(base, incoming)

    private val defaultsPath: String
        get() = File(context.filesDir, "homa_rules.defaults.json").absolutePath
}
