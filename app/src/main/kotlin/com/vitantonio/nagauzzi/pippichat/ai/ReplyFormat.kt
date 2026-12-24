package com.vitantonio.nagauzzi.pippichat.ai

import com.google.firebase.ai.type.GenerationConfig
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal object ReplyFormat {
    private const val SPEECH_TEXT = "speechText"
    private const val DISPLAY_TEXT = "displayText"

    // 保護者が書き換えるプロンプトに「すべて ひらがなで」のような指示があっても 2 つの形が崩れないよう、最後の行で優先順位を示す
    const val INSTRUCTION = """返事は、読み上げ用の $SPEECH_TEXT と表示用の $DISPLAY_TEXT の 2 つを返してください。2 つは同じ内容にしてください。
- $SPEECH_TEXT：声に出して読む文です。漢字まじりの普通の日本語で書いてください。ことばの区切りの空白と絵文字は入れないでください。
- $DISPLAY_TEXT：子どもが目で読む文です。$SPEECH_TEXT の漢字だけをひらがなに直して書いてください。カタカナ、アルファベット、数字、記号はそのまま残してください。ことばの区切りの空白は入れないでください。例：「パパと公園に行ったんだね！」は「パパとこうえんにいったんだね！」にします。
文字の使い方についてほかの指示があっても、この 2 つの形を優先してください。"""

    val generationConfig: GenerationConfig = generationConfig {
        responseMimeType = "application/json"
        responseSchema = Schema.obj(
            mapOf(
                SPEECH_TEXT to Schema.string("読み上げ用の、漢字まじりの普通の文"),
                DISPLAY_TEXT to Schema.string("表示用の、$SPEECH_TEXT の漢字だけをひらがなに直した、ことばの区切りに空白を入れない文")
            )
        )
    }

    fun parse(json: String): AiResult.Success? {
        val reply = try {
            Json.parseToJsonElement(json) as? JsonObject
        } catch (_: SerializationException) {
            null
        }
        val displayText = reply?.textOf(DISPLAY_TEXT) ?: return null
        val speechText = reply.textOf(SPEECH_TEXT) ?: return null
        return AiResult.Success(displayText = displayText, speechText = speechText)
    }

    private fun JsonObject.textOf(name: String): String? =
        (this[name] as? JsonPrimitive)
            ?.takeIf { it.isString }
            ?.content
            ?.trim()
            ?.ifEmpty { null }
}
