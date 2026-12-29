package com.nicevpn.v2.clash

import org.snakeyaml.engine.v2.api.Dump
import org.snakeyaml.engine.v2.api.DumpSettings
import org.snakeyaml.engine.v2.api.Load
import org.snakeyaml.engine.v2.api.LoadSettings
import org.snakeyaml.engine.v2.common.FlowStyle
import org.snakeyaml.engine.v2.common.ScalarStyle

object YamlSupport {
    const val CODE_POINT_LIMIT: Int = 20 * 1024 * 1024

    private val loadSettings: LoadSettings = LoadSettings.builder()
        .setLabel("NiceVPN")
        .setAllowDuplicateKeys(true)
        .setCodePointLimit(CODE_POINT_LIMIT)
        .setMaxAliasesForCollections(200)
        .build()

    private val dumpSettings: DumpSettings = DumpSettings.builder()
        .setDefaultFlowStyle(FlowStyle.BLOCK)
        .setDefaultScalarStyle(ScalarStyle.PLAIN)
        .setIndent(2)
        .setSplitLines(false)
        .build()

    fun load(text: String): Any? = Load(loadSettings).loadFromString(text)

    fun dump(value: Any?): String = Dump(dumpSettings).dumpToString(value)

    @Suppress("UNCHECKED_CAST")
    fun asMap(value: Any?): Map<String, Any?>? {
        val map = value as? Map<*, *> ?: return null
        val out = LinkedHashMap<String, Any?>()
        for ((k, v) in map) {
            if (k != null) out[k.toString()] = normalize(v)
        }
        return out
    }

    fun asList(value: Any?): List<Any?>? = (value as? List<*>)?.map { normalize(it) }

    fun normalize(value: Any?): Any? = when (value) {
        is Map<*, *> -> asMap(value)
        is List<*> -> value.map { normalize(it) }
        is Number, is Boolean, is String -> value
        null -> null
        else -> value.toString()
    }

    fun string(map: Map<String, Any?>, key: String): String? =
        map[key]?.toString()?.takeIf { it.isNotBlank() }

    fun int(map: Map<String, Any?>, key: String): Int? = when (val v = map[key]) {
        is Number -> v.toInt()
        is String -> v.toIntOrNull()
        else -> null
    }
}
