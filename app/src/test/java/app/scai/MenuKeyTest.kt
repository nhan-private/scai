package app.scai

import android.view.Window
import android.widget.PopupMenu
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Menu key of a keyboard. On Android 10 it froze the app: an empty menu window took every tap. The tests run Android 15,
 * which has its own check, so this only makes sure that SCAI says "no menu"; the key itself is pressed in the emulator check.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class MenuKeyTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun scaiSaysThatItHasNoOptionsMenu() = compose.runOnUiThread {
        val activity = compose.activity
        assertFalse(activity.onCreatePanelMenu(Window.FEATURE_OPTIONS_PANEL, PopupMenu(activity, activity.window.decorView).menu))
    }
}
