package com.phoneuse.app

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** A reusable custom Skill (system prompt template / workflow) managed by the user. */
@Serializable
data class CustomSkill(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val promptTemplate: String,
    val enabled: Boolean = true,
)

/**
 * JSON-backed CRUD store for custom reusable Skills.
 */
class SkillStore(private val file: File) {
    constructor(context: Context) : this(File(context.filesDir, "custom_skills.json"))

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val _skills = MutableStateFlow(load())
    val skills: StateFlow<List<CustomSkill>> = _skills.asStateFlow()

    private fun load(): List<CustomSkill> {
        if (!file.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<CustomSkill>>(file.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    private fun persist(list: List<CustomSkill>) {
        file.parentFile?.mkdirs()
        file.writeText(json.encodeToString(list), Charsets.UTF_8)
        _skills.value = list
    }

    fun add(name: String, description: String, promptTemplate: String, enabled: Boolean = true): CustomSkill {
        val skill = CustomSkill(
            name = name.trim(),
            description = description.trim(),
            promptTemplate = promptTemplate.trim(),
            enabled = enabled,
        )
        persist(_skills.value + skill)
        return skill
    }

    fun update(id: String, name: String, description: String, promptTemplate: String) {
        persist(
            _skills.value.map {
                if (it.id == id) {
                    it.copy(
                        name = name.trim(),
                        description = description.trim(),
                        promptTemplate = promptTemplate.trim(),
                    )
                } else {
                    it
                }
            },
        )
    }

    fun toggle(id: String, enabled: Boolean) {
        persist(_skills.value.map { if (it.id == id) it.copy(enabled = enabled) else it })
    }

    fun delete(id: String) {
        persist(_skills.value.filterNot { it.id == id })
    }

    /** Formats all enabled skills into a single system-prompt addendum block. */
    fun activePromptBlock(): String {
        val active = _skills.value.filter { it.enabled && it.promptTemplate.isNotBlank() }
        if (active.isEmpty()) return ""
        return buildString {
            appendLine("## Active Custom Skills")
            for (skill in active) {
                appendLine("### ${skill.name}")
                if (skill.description.isNotBlank()) appendLine(skill.description)
                appendLine(skill.promptTemplate)
                appendLine()
            }
        }.trim()
    }
}
