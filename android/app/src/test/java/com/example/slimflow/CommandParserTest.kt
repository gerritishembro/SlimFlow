package com.example.slimflow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {

    private fun rewrite(style: RewriteStyle) = VoiceCommand.EnterMode(DictationMode.Rewrite(style))

    @Test
    fun inlineGroceryList() {
        val cmd = CommandParser.parse("grocery list butter milk eggs")
        assertTrue(cmd is VoiceCommand.InlineList)
        assertEquals("butter milk eggs", (cmd as VoiceCommand.InlineList).itemsText)
    }

    @Test
    fun inlineMakeAListWithColon() {
        val cmd = CommandParser.parse("Make a list: butter, milk, eggs.")
        assertTrue(cmd is VoiceCommand.InlineList)
        assertEquals("butter, milk, eggs.", (cmd as VoiceCommand.InlineList).itemsText)
    }

    @Test
    fun inlineDutchList() {
        val cmd = CommandParser.parse("boodschappenlijstje boter melk eieren")
        assertTrue(cmd is VoiceCommand.InlineList)
        assertEquals("boter melk eieren", (cmd as VoiceCommand.InlineList).itemsText)
    }

    @Test
    fun bareListCommandsEnterListMode() {
        assertEquals(VoiceCommand.EnterMode(DictationMode.BulletList), CommandParser.parse("maak een lijst"))
        assertEquals(VoiceCommand.EnterMode(DictationMode.BulletList), CommandParser.parse("Boodschappenlijstje."))
        assertEquals(VoiceCommand.EnterMode(DictationMode.BulletList), CommandParser.parse("make a list"))
    }

    @Test
    fun translateEnglish() {
        assertEquals(
            VoiceCommand.EnterMode(DictationMode.Translate("Chinese")),
            CommandParser.parse("translate this to Chinese")
        )
        assertEquals(
            VoiceCommand.EnterMode(DictationMode.Translate("Spanish")),
            CommandParser.parse("Translate to Spanish, please.")
        )
    }

    @Test
    fun translateDutch() {
        assertEquals(
            VoiceCommand.EnterMode(DictationMode.Translate("Chinese")),
            CommandParser.parse("vertaal dit naar Chinees")
        )
        assertEquals(
            VoiceCommand.EnterMode(DictationMode.Translate("German")),
            CommandParser.parse("Vertaal dit naar het Duits.")
        )
    }

    @Test
    fun unknownLanguageNameIsAccepted() {
        assertEquals(
            VoiceCommand.EnterMode(DictationMode.Translate("Klingon")),
            CommandParser.parse("translate this to Klingon")
        )
    }

    @Test
    fun rewriteCommandsEnglish() {
        assertEquals(rewrite(RewriteStyle.FORMAL), CommandParser.parse("make this formal"))
        assertEquals(rewrite(RewriteStyle.FORMAL), CommandParser.parse("Make it more formal, please."))
        assertEquals(rewrite(RewriteStyle.CASUAL), CommandParser.parse("make this casual"))
        assertEquals(rewrite(RewriteStyle.SHORTER), CommandParser.parse("make it shorter"))
        assertEquals(rewrite(RewriteStyle.PROFESSIONAL), CommandParser.parse("make this professional"))
    }

    @Test
    fun rewriteCommandsDutch() {
        assertEquals(rewrite(RewriteStyle.FORMAL), CommandParser.parse("maak dit formeel"))
        assertEquals(rewrite(RewriteStyle.FORMAL), CommandParser.parse("maak het wat formeler"))
        assertEquals(rewrite(RewriteStyle.CASUAL), CommandParser.parse("maak het casual"))
        assertEquals(rewrite(RewriteStyle.SHORTER), CommandParser.parse("maak dit korter"))
        assertEquals(rewrite(RewriteStyle.PROFESSIONAL), CommandParser.parse("maak dit professioneel"))
    }

    @Test
    fun cancelCommands() {
        assertEquals(VoiceCommand.Cancel, CommandParser.parse("cancel"))
        assertEquals(VoiceCommand.Cancel, CommandParser.parse("Never mind."))
        assertEquals(VoiceCommand.Cancel, CommandParser.parse("laat maar"))
        assertEquals(VoiceCommand.Cancel, CommandParser.parse("Annuleer dat."))
    }

    @Test
    fun normalSpeechIsNotACommand() {
        assertNull(CommandParser.parse("I like butter milk eggs"))
        assertNull(CommandParser.parse("We should make this formal tomorrow at the meeting"))
        assertNull(CommandParser.parse("translate this to Chinese tomorrow morning"))
        assertNull(CommandParser.parse("Please send the report to John"))
        assertNull(CommandParser.parse(""))
    }
}
