package com.hentaipark.hentai_park.miuix.model

import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * 酒馆（AI 角色扮演）数据模型。
 *
 * 与上游 `TavernLibrary` 的角色/会话结构对齐，但只保留本地可落盘的字段：
 * 角色卡（名称、设定、开场白）与按角色归档的消息列表。
 */
@Serializable
data class TavernCharacter(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val persona: String = "",
    val greeting: String = "",
    val worldBook: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class TavernMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: String, // user / assistant
    val text: String,
    val at: Long = System.currentTimeMillis(),
)

@Serializable
data class TavernSession(
    val characterId: String,
    val messages: List<TavernMessage> = emptyList(),
)

@Serializable
data class TavernDocument(
    val version: Int = 1,
    val characters: List<TavernCharacter> = emptyList(),
    val sessions: List<TavernSession> = emptyList(),
) {
    fun sessionOf(characterId: String): TavernSession =
        sessions.firstOrNull { it.characterId == characterId } ?: TavernSession(characterId)
}
