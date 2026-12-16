package com.symtell.nex

import android.graphics.Insets
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.WindowInsets
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.unit.IntRect
import java.time.Duration
import org.junit.Assert.*
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog

// Called in LibraryLayoutTest's native graphics sandbox on the same Compose frame clock.
internal fun menuInteraction() {
    val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
    val activity = controller.get()
    val apps = List(3) { LibraryApp("fixture.$it/.Activity", "App $it") }
    val selected = apps[1]
    var pins by mutableStateOf(apps)
    var page by mutableIntStateOf(1)
    val store = LibraryStore(activity)
    var confirmed = false
    var moves = 0
    activity.setContent {
        NexTheme {
            when (page) {
                1 ->
                    NexContextMenu(selected, IntRect(305, 540, 355, 600), { page = 0 }) {
                        NexReorderControl("QUICKLINK", pins, selected.id) { delta ->
                            moves++
                            val ids = pins.map { it.id }
                            pins =
                                reorderedPins(ids, ids.toSet(), selected.id, delta).map { id ->
                                    apps.first { it.id == id }
                                }
                        }
                        MenuDivider()
                        NexMenuAction(
                            "Remove shortcut",
                            Glyph.Remove,
                            detail = "Keeps the application installed",
                        ) {
                            fail("Unexpected removal")
                        }
                    }
                3 ->
                    ManageApp(
                        selected,
                        store,
                        emptyList(),
                        { fail("Unexpected launch") },
                        {},
                        { page = 0 },
                    )
                2 ->
                    NexConfirmationDialog(
                        "Clear local history?",
                        "All samples and device events will be removed.",
                        "Clear",
                        { page = 0 },
                    ) {
                        confirmed = true
                        page = 0
                    }
            }
        }
    }
    fun idle() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(350))
    }
    fun touch(x: Float, y: Float, dx: Float = 0f) {
        val dialog = ShadowDialog.getLatestDialog()
        val start = SystemClock.uptimeMillis()
        val count = if (dx == 0f) 1 else 8
        for (i in 0..count) {
            val action =
                when (i) {
                    0 -> MotionEvent.ACTION_DOWN
                    count -> MotionEvent.ACTION_UP
                    else -> MotionEvent.ACTION_MOVE
                }
            val event = MotionEvent.obtain(start, start + i * 15L, action, x + dx * i / count, y, 0)
            dialog.dispatchTouchEvent(event)
            event.recycle()
        }
        idle()
    }
    idle()
    assertTrue(ShadowDialog.getLatestDialog().isShowing)
    touch(345f, 424f)
    assertEquals(2, pins.indexOf(selected))
    touch(345f, 424f)
    assertEquals(1, moves)
    touch(242f, 424f, -72f)
    assertEquals(1, pins.indexOf(selected))
    touch(52f, 424f)
    assertEquals(0, pins.indexOf(selected))
    touch(52f, 424f)
    assertEquals(3, moves)
    touch(8f, 130f)
    assertEquals(0, page)
    page = 2
    idle()
    val dialog = ShadowDialog.getLatestDialog()
    (dialog as androidx.activity.ComponentDialog).onBackPressedDispatcher.onBackPressed()
    idle()
    assertFalse(confirmed)
    assertEquals(0, page)
    page = 2
    idle()
    touch(332f, 480f)
    assertTrue(confirmed)
    assertEquals(0, page)
    // Exercise the real INDEX sheet, including the Advanced input and a keyboard-sized inset.
    page = 3
    idle()
    touch(135f, 804f)
    val sheet = ShadowDialog.getLatestDialog() as androidx.activity.ComponentDialog
    sheet.window!!
        .decorView
        .dispatchApplyWindowInsets(
            WindowInsets.Builder()
                .setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, 300))
                .setVisible(WindowInsets.Type.ime(), true)
                .build()
        )
    idle()
    sheet.window!!
        .decorView
        .dispatchApplyWindowInsets(
            WindowInsets.Builder()
                .setInsets(WindowInsets.Type.ime(), Insets.NONE)
                .setVisible(WindowInsets.Type.ime(), false)
                .build()
        )
    idle()
    sheet.onBackPressedDispatcher.onBackPressed()
    idle()
    assertEquals(3, page)
    touch(125f, 601f)
    assertEquals(listOf(selected.id), store.pins)
    assertEquals(0, page)
    store.pins = emptyList()
    controller.pause().stop().destroy()
}
