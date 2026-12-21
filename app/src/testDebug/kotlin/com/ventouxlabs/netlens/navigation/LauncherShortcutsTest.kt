package com.ventouxlabs.netlens.navigation

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.MainActivity
import com.ventouxlabs.netlens.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LauncherShortcutsTest {
    @Test
    fun allFourShortcutsOpenThisVariantWithoutAQuery() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val routes = mutableListOf<String?>()
        context.resources.getXml(R.xml.shortcuts).use { parser ->
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType != XmlPullParser.START_TAG || parser.name != "intent") continue
                // System-server shortcut parsing can keep a resource reference as a literal @number.
                assertEquals(
                    context.packageName,
                    parser.getAttributeValue("http://schemas.android.com/apk/res/android", "targetPackage"),
                )
                val intent = Intent.parseIntent(context.resources, parser, parser)
                assertEquals(context.packageName, intent.component?.packageName)
                assertEquals(MainActivity::class.java.name, intent.component?.className)
                assertEquals(Intent.ACTION_VIEW, intent.action)
                routes += intent.resolveDeepLinkRoute()
            }
        }
        assertEquals(listOf("diagnosis", "ping", "lanscan", "speedtest"), routes)
    }
}
