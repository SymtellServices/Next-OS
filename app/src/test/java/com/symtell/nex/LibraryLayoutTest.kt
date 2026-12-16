package com.symtell.nex

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Insets
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.WindowInsets
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import java.time.Duration
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LibraryLayoutTest {
    // Keep the Compose window frame clock in a single Robolectric sandbox.
    @Test
    fun responsiveLayoutNavigationAndTouch() {
        RuntimeEnvironment.setQualifiers("w393dp-h850dp-mdpi")
        surroundingTouchLeavesCoreClosed()
        menuInteraction()
        render(1f, "Comfortable", 5)
        RuntimeEnvironment.setQualifiers("w320dp-h640dp-mdpi")
        render(1.4f, "Compact", 350)
        RuntimeEnvironment.setQualifiers("w720dp-h360dp-land-mdpi")
        render(1f, "List", 85)
    }

    private fun render(scale: Float, layout: String, count: Int) {
        RuntimeEnvironment.setFontScale(scale)
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val act = controller.get()
        val store = LibraryStore(act)
        store.index.edit().putString("layout", layout).apply()
        val apps =
            List(count) { LibraryApp("synthetic.$it/.Activity", "Long application label " + it) }
        store.pins = listOf(apps.last().id)
        var query by mutableStateOf("")
        var onIndex by mutableStateOf(true)
        var loading by mutableStateOf(false)
        lateinit var grid: LazyGridState
        act.setContent {
            NexTheme {
                grid = rememberLazyGridState()
                Surface(color = Ink, modifier = Modifier.imePadding()) {
                    if (onIndex)
                        CommandLibrary(
                            store,
                            if (loading) null else apps,
                            query,
                            { query = it },
                            false,
                            {},
                            {},
                            {},
                            false,
                            grid,
                        )
                }
            }
        }
        fun draw() {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(350))
            val root = act.window.decorView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
        }
        draw()
        assertEquals(count + 3, grid.layoutInfo.totalItemsCount)
        assertTrue(grid.layoutInfo.visibleItemsInfo.isNotEmpty())
        if (count > 50) {
            assertTrue(grid.layoutInfo.visibleItemsInfo.size < count)
            grid.requestScrollToItem(35, 9)
            draw()
            assertTrue(grid.firstVisibleItemIndex > 20)
            val anchor = grid.firstVisibleItemIndex to grid.firstVisibleItemScrollOffset
            query = "label 7"
            draw()
            val root = act.window.decorView
            val height = root.height
            root.dispatchApplyWindowInsets(
                WindowInsets.Builder()
                    .setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, height / 3))
                    .setVisible(WindowInsets.Type.ime(), true)
                    .build()
            )
            draw()
            root.dispatchApplyWindowInsets(
                WindowInsets.Builder()
                    .setInsets(WindowInsets.Type.ime(), Insets.NONE)
                    .setVisible(WindowInsets.Type.ime(), false)
                    .build()
            )
            draw()
            query = ""
            draw()
            assertEquals(anchor, grid.firstVisibleItemIndex to grid.firstVisibleItemScrollOffset)
            onIndex = false
            draw()
            loading = true
            onIndex = true
            draw()
            loading = false
            draw()
            assertEquals(anchor, grid.firstVisibleItemIndex to grid.firstVisibleItemScrollOffset)
        }
        controller.pause().stop().destroy()
    }

    private fun surroundingTouchLeavesCoreClosed() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val act = controller.get()
        val field = HomeField()
        var opened = 0
        val d = Device()
        act.setContent {
            NexTheme {
                androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier.homeField(field, true, Cyan)
                ) {
                    Immersion(
                        d,
                        field,
                        Cyan,
                        true,
                        false,
                        false,
                        androidx.compose.ui.Modifier.fillMaxSize(),
                    ) {
                        opened++
                    }
                }
            }
        }
        val root = act.window.decorView
        fun tap(x: Float, y: Float) {
            val t = SystemClock.uptimeMillis()
            for (action in listOf(0, 1)) {
                val event = MotionEvent.obtain(t, t + action * 32L, action, x, y, 0)
                act.dispatchTouchEvent(event)
                event.recycle()
            }
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(350))
        tap(12f, root.height * .5f)
        assertEquals(0, opened)
        assertEquals(12f, field.contact.x, 1f)
        tap(root.width * .5f, root.height * .5f)
        assertEquals(1, opened)
        controller.pause().stop().destroy()
    }
}
