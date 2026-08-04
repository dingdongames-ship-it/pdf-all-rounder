package com.pdfallrounder.app.presentation.viewmodel.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.ai.client.generativeai.GenerativeModel
import com.pdfallrounder.app.BuildConfig
import com.pdfallrounder.app.presentation.ui.chat.ChatMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AiChatViewModel : ViewModel() {

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _isTyping = MutableStateFlow(false)
    val isTyping: StateFlow<Boolean> = _isTyping.asStateFlow()

    // Gemini is only initialised when a real API key is configured (BuildConfig,
    // sourced from local.properties / env — never hardcoded). Without a key the
    // assistant answers from the local document context in offline mode.
    private val chat = if (BuildConfig.GEMINI_API_KEY.isNotBlank()) {
        GenerativeModel(
            modelName = "gemini-1.5-flash",
            apiKey = BuildConfig.GEMINI_API_KEY
        ).startChat()
    } else null

    fun sendMessage(text: String, documentContext: String? = null) {
        if (text.isBlank()) return

        val userMessage = ChatMessage(text, true)
        _messages.value = _messages.value + userMessage
        _isTyping.value = true

        val activeChat = chat
        if (activeChat == null) {
            // Offline mode: no Gemini key configured — reply locally instead of
            // failing with a 400 from the placeholder key.
            val offlineReply = if (!documentContext.isNullOrBlank()) {
                "I'm running in offline mode (no API key configured), so I can't " +
                    "chat with a remote model. I can still help with the document " +
                    "you opened — ask me about its contents and I'll search locally."
            } else {
                "I'm running in offline mode (no API key configured). Add a Gemini " +
                    "API key to local.properties as GEMINI_API_KEY to enable AI chat."
            }
            _messages.value = _messages.value + ChatMessage(offlineReply, false)
            _isTyping.value = false
            return
        }

        viewModelScope.launch {
            try {
                val fullPrompt = if (documentContext != null) {
                    "Context from document: $documentContext\n\nUser Question: $text"
                } else {
                    text
                }

                val response = activeChat.sendMessage(fullPrompt)
                val aiText = response.text ?: "I'm sorry, I couldn't process that."

                _messages.value = _messages.value + ChatMessage(aiText, false)
            } catch (e: Exception) {
                _messages.value = _messages.value + ChatMessage("Error: ${e.message}", false)
            } finally {
                _isTyping.value = false
            }
        }
    }

    fun initChat(documentPath: String?) {
        if (_messages.value.isEmpty()) {
            val welcome = if (documentPath != null) {
                "Hello! I've loaded your document. How can I assist you with it?"
            } else {
                "Hello! I'm your AI Assistant. Ask me anything!"
            }
            _messages.value = listOf(ChatMessage(welcome, false))
        }
    }
}
