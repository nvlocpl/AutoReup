package com.locstudio.autoreup

import com.locstudio.autoreup.data.model.CaptionConfig
import com.locstudio.autoreup.publish.CaptionProcessor
import org.junit.Assert.assertEquals
import org.junit.Test

class CaptionProcessorTest {

    @Test
    fun `strips old hashtags and appends default hashtags`() {
        val config = CaptionConfig(
            stripOldHashtags = true,
            stripMentions = false,
            defaultHashtags = "#shorts #xuhuong viral"
        )
        val result = CaptionProcessor.buildFinalCaption(
            rawTitle = "Mẹo hay mỗi ngày #fyp #tiktokvietnam #xuhuong @oldchannel",
            config = config
        )
        assertEquals("Mẹo hay mỗi ngày @oldchannel\n\n#shorts #xuhuong #viral", result)
    }

    @Test
    fun `strips mentions when enabled and deduplicates hashtags`() {
        val config = CaptionConfig(
            stripOldHashtags = true,
            stripMentions = true,
            defaultHashtags = "#Shorts #shorts #Loc"
        )
        val result = CaptionProcessor.buildFinalCaption(
            rawTitle = "Video cực cuốn @ban.be #foryou",
            config = config
        )
        assertEquals("Video cực cuốn\n\n#Shorts #Loc", result)
    }
}
