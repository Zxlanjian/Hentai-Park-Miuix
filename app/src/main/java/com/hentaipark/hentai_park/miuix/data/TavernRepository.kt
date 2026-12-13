package com.hentaipark.hentai_park.miuix.data

import com.hentaipark.hentai_park.miuix.model.TavernCharacter
import com.hentaipark.hentai_park.miuix.model.TavernDocument
import com.hentaipark.hentai_park.miuix.model.TavernMessage
import com.hentaipark.hentai_park.miuix.model.TavernSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.UUID

/** 酒馆仓储：角色卡与按角色归档的会话消息，落盘 `park_data/tavern.json`。 */
class TavernRepository(dataDir: File) {
    private val store = JsonStore(
        File(dataDir, "tavern.json"),
        { TavernDocument() },
        TavernDocument.serializer(),
    )
    private val _document = MutableStateFlow(TavernDocument())
    val document: StateFlow<TavernDocument> = _document.asStateFlow()

    suspend fun load() {
        _document.value = store.load()
    }

    suspend fun createCharacter(
        name: String,
        persona: String,
        greeting: String,
        worldBook: String = "",
    ): TavernCharacter {
        val character = TavernCharacter(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            persona = persona.trim(),
            greeting = greeting.trim(),
            worldBook = worldBook.trim(),
        )
        persist(_document.value.copy(characters = _document.value.characters + character))
        return character
    }

    suspend fun updateCharacter(character: TavernCharacter) {
        val next = _document.value.characters.map { if (it.id == character.id) character else it }
        persist(_document.value.copy(characters = next))
    }

    suspend fun deleteCharacter(characterId: String) {
        val doc = _document.value
        persist(
            doc.copy(
                characters = doc.characters.filterNot { it.id == characterId },
                sessions = doc.sessions.filterNot { it.characterId == characterId },
            ),
        )
    }

    suspend fun appendMessage(characterId: String, role: String, text: String): TavernMessage {
        val message = TavernMessage(role = role, text = text)
        val doc = _document.value
        val sessions = doc.sessions.toMutableList()
        val index = sessions.indexOfFirst { it.characterId == characterId }
        if (index >= 0) {
            sessions[index] = sessions[index].copy(messages = sessions[index].messages + message)
        } else {
            sessions.add(TavernSession(characterId, listOf(message)))
        }
        persist(doc.copy(sessions = sessions))
        return message
    }

    suspend fun clearSession(characterId: String) {
        val doc = _document.value
        persist(doc.copy(sessions = doc.sessions.filterNot { it.characterId == characterId }))
    }

    /** 导出为 JSON 文本（角色卡 + 会话）。 */
    fun exportJson(): String = json.encodeToString(TavernDocument.serializer(), _document.value)

    /**
     * 合并导入 JSON：同名或同 id 角色替换设定并追加会话消息，新角色追加。
     * 返回导入的角色数量；JSON 非法时抛出异常。
     */
    suspend fun importJson(text: String): Int {
        val incoming = json.decodeFromString(TavernDocument.serializer(), text.trim())
        val doc = _document.value
        val characters = doc.characters.toMutableList()
        val sessions = doc.sessions.toMutableList()
        var imported = 0
        incoming.characters.forEach { remote ->
            val localIndex = characters.indexOfFirst { it.id == remote.id || it.name == remote.name }
            val merged = if (localIndex >= 0) {
                remote.copy(
                    id = characters[localIndex].id,
                    worldBook = remote.worldBook.ifBlank { characters[localIndex].worldBook },
                )
            } else {
                remote.copy(id = UUID.randomUUID().toString())
            }
            if (localIndex >= 0) characters[localIndex] = merged else characters.add(merged)
            incoming.sessions.firstOrNull { it.characterId == remote.id }?.let { remoteSession ->
                val index = sessions.indexOfFirst { it.characterId == merged.id }
                val mergedMessages = (if (index >= 0) sessions[index].messages else emptyList()) +
                    remoteSession.messages
                if (index >= 0) {
                    sessions[index] = TavernSession(merged.id, mergedMessages)
                } else {
                    sessions.add(TavernSession(merged.id, remoteSession.messages))
                }
            }
            imported++
        }
        persist(doc.copy(characters = characters, sessions = sessions))
        return imported
    }

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    private suspend fun persist(document: TavernDocument) {
        _document.value = document
        store.save(document)
    }
}
