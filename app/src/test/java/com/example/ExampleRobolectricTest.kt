package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.ConversationTurn
import com.example.ai.GojoActionType
import com.example.ai.GojoAiBrain
import com.example.ai.GojoJsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun appName_matchesGojoAi() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("GOJO AI", appName)
    }

    @Test
    fun gojoJsonParser_parsesHinglishCommandAndPlanSteps() {
        val json = """
            ```json
            {
              "spokenReply": "Sure sir, WhatsApp draft ready kar raha hoon.",
              "mood": "CONFIDENT",
              "planSteps": ["Find contact Dost", "Prepare message draft", "Ask confirmation"],
              "toolCall": {
                "actionType": "WHATSAPP_MESSAGE",
                "contactQuery": "Dost",
                "messageBody": "Main aaj school nahi aaunga."
              }
            }
            ```
        """.trimIndent()

        val parsed = GojoJsonParser.parse(
            rawJson = json,
            providerLabel = "Grok (grok-3-mini)",
            stripFences = true,
        )
        assertEquals("Sure sir, WhatsApp draft ready kar raha hoon.", parsed.spokenReply)
        assertEquals(3, parsed.planSteps.size)
        assertNotNull(parsed.toolCall)
        assertEquals(GojoActionType.WHATSAPP_MESSAGE, parsed.toolCall?.actionType)
        assertEquals("Dost", parsed.toolCall?.contactQuery)
        assertEquals("Main aaj school nahi aaunga.", parsed.toolCall?.messageBody)
    }

    @Test
    fun gojoJsonParser_parsesYouTubeSearchAndAlarm() {
        val ytJson = """
            {
              "spokenReply": "Opening YouTube and searching MrBeast, sir.",
              "mood": "PLAYFUL",
              "planSteps": ["Query YouTube results", "Display selectable videos"],
              "toolCall": {
                "actionType": "YOUTUBE_SEARCH",
                "searchQuery": "MrBeast"
              }
            }
        """.trimIndent()

        val ytParsed = GojoJsonParser.parse(ytJson, providerLabel = "Cloud AI")
        assertEquals(GojoActionType.YOUTUBE_SEARCH, ytParsed.toolCall?.actionType)
        assertEquals("MrBeast", ytParsed.toolCall?.searchQuery)

        val alarmJson = """
            {
              "spokenReply": "Setting alarm for 7:30 AM, sir.",
              "mood": "FOCUSED",
              "toolCall": {
                "actionType": "SET_ALARM",
                "alarmHour": 7,
                "alarmMinute": 30,
                "alarmLabel": "Morning Wakeup"
              }
            }
        """.trimIndent()

        val alarmParsed = GojoJsonParser.parse(alarmJson, providerLabel = "Cloud AI")
        assertEquals(GojoActionType.SET_ALARM, alarmParsed.toolCall?.actionType)
        assertEquals(7, alarmParsed.toolCall?.alarmHour)
        assertEquals(30, alarmParsed.toolCall?.alarmMinute)
        assertTrue(alarmParsed.toolCall?.alarmLabel == "Morning Wakeup")
    }

    @Test
    fun normalizeAlternatingHistory_enforcesUserModelAlternation() {
        val brain = GojoAiBrain()
        val raw = listOf(
            ConversationTurn(isUser = false, text = "Yes sir! Gojo is online."),
            ConversationTurn(isUser = true, text = "Good morning"),
            ConversationTurn(isUser = false, text = "Good morning sir!"),
            ConversationTurn(isUser = false, text = "Battery is 85%."),
            ConversationTurn(isUser = true, text = "Thanks"),
        )
        val normalized = brain.normalizeAlternatingHistory(raw)
        assertEquals(2, normalized.size)
        assertTrue(normalized[0].isUser)
        assertFalse(normalized[1].isUser)
        assertTrue(normalized[1].text.contains("Battery is 85%."))
    }
}
