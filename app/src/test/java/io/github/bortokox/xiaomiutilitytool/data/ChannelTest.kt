package io.github.bortokox.xiaomiutilitytool.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelTest {
    private fun ch(id: String, name: String, desc: String = "") = Channel(id, name, desc, 3, null)

    @Test
    fun detectsPromotionalChannels() {
        assertTrue(ch("recommend", "精选推荐").promotional)
        assertTrue(ch("channel_7", "活动通知").promotional)
        assertTrue(ch("op_push", "Push", "运营消息").promotional)
        assertTrue(ch("marketing_channel", "Offers").promotional)
    }

    @Test
    fun keepsRegularChannels() {
        assertFalse(ch("download", "下载").promotional)
        assertFalse(ch("alarm", "闹钟").promotional)
        assertFalse(ch("messages", "Messages").promotional)
    }

    @Test
    fun chineseDetection() {
        assertTrue(ch("x", "系统通知").chinese)
        assertFalse(ch("x", "System").chinese)
    }
}
