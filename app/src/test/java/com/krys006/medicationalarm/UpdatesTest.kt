package com.krys006.medicationalarm

import com.krys006.medicationalarm.data.UpdateState
import com.krys006.medicationalarm.data.Updates
import org.junit.Assert.assertEquals
import org.junit.Test

class UpdatesTest {
    private val body = """{"tag_name":"v1.1.0","assets":[
        {"name":"notes.txt","browser_download_url":"https://x/notes.txt"},
        {"name":"medication-alarm-1.1.0.apk","browser_download_url":"https://x/app.apk"}]}"""

    @Test fun findsTheAppFileOfANewerVersion() =
        assertEquals(UpdateState.Ready("1.1.0", "https://x/app.apk"), Updates.parse(body, "1.0.0"))

    @Test fun sameVersionIsUpToDate() = assertEquals(UpdateState.Latest, Updates.parse(body, "1.1.0"))

    @Test fun withoutAnAppFileItOpensTheDownloadPage() =
        assertEquals(UpdateState.Ready("2.0.0", Updates.PAGE), Updates.parse("""{"tag_name":"v2.0.0"}""", "1.0.0"))
}
