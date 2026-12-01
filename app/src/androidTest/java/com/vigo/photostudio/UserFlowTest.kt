package com.vigo.photostudio

import androidx.compose.ui.semantics.SemanticsActions
import android.util.Log
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vigo.photostudio.domain.models.BackgroundColors
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Kiểm thử trải nghiệm người dùng end-to-end trên thiết bị: mở từng module với một ảnh,
 * thao tác như người dùng, lưu ảnh thật vào thư viện, chụp màn hình từng bước.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class UserFlowTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setUp() {
        rule.runOnUiThread {
            app.workspace().setSource(TestImages.jpegUri(targetContext, "flow_portrait.jpg"), "chan_dung_test")
        }
        waitText("Photo Studio")
    }

    private fun exists(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun waitText(text: String, timeoutMs: Long = 30_000) {
        rule.waitUntil(timeoutMs) { exists(text) }
    }

    private fun waitNotBusy(timeoutMs: Long = 60_000) {
        rule.waitForIdle()   // để lớp "đang xử lý" kịp xuất hiện trước khi chờ nó biến mất
        rule.waitUntil(timeoutMs) { rule.onAllNodesWithTag("busy").fetchSemanticsNodes().isEmpty() }
        rule.waitForIdle()
    }

    /** Chờ ảnh xem trước (render nền) cập nhật rồi mới chụp màn hình. */
    private fun shot(name: String) {
        rule.waitForIdle()
        Thread.sleep(900)
        rule.waitForIdle()
        Shots.take(name)
    }

    /**
     * Đưa nút vào vùng nhìn thấy: cuộn trang dọc (tag "scroll") tới đúng vị trí,
     * rồi cuộn hàng chip ngang chứa nó.
     */
    private fun bringIntoView(text: String) {
        val scroller = rule.onNodeWithTag("scroll")
        repeat(4) { i ->
            // boundsInRoot bị cắt về 0 khi nằm ngoài vùng nhìn thấy → dùng vị trí thật (chưa cắt)
            val n = rule.onNodeWithText(text).fetchSemanticsNode()
            val top = n.positionInRoot.y
            val bottom = top + n.size.height
            val c = scroller.fetchSemanticsNode().boundsInRoot
            Log.i("VigoTest", "bringIntoView[$i] '$text' top=$top bottom=$bottom container=$c")
            if (top >= c.top && bottom <= c.bottom) return@repeat
            scroller.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, (top + bottom) / 2f - c.center.y) }
            rule.waitForIdle()
        }
        rule.onNodeWithText(text).performScrollTo()
    }

    private fun tapInScroll(text: String) {
        bringIntoView(text)
        shot("dbg_before_${text.filter { it.isLetterOrDigit() }}")
        rule.onNodeWithText(text).performClick()
        waitNotBusy(90_000)   // ví dụ: chọn nền ở Photo ID cần tách nền xong mới áp dụng
        failIfError()
        rule.onNodeWithText(text).assertIsSelected()
    }

    /** Chờ ảnh xem trước của Background Studio dựng xong cho lựa chọn hiện tại. */
    private fun waitBackgroundPreview() {
        rule.waitUntil(30_000) {
            rule.onAllNodes(hasTestTag("bgPreview") and hasStateDescription("ready")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun failIfError() {
        for (title in listOf("Không thực hiện được", "Lỗi", "Không xuất được")) {
            if (exists(title)) throw AssertionError("Hiện hộp thoại lỗi: $title")
        }
    }

    private fun openFeature(title: String) {
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(title))
        rule.onNodeWithText(title).performClick()
    }

    /** Từ màn hình Export: lưu vào thư viện và kiểm tra hộp thoại thành công. */
    private fun saveFromExport(shotPrefix: String) {
        waitText("Lưu vào thư viện ảnh")
        waitNotBusy()
        failIfError()
        shot("${shotPrefix}_export")
        rule.onNodeWithText("Lưu vào thư viện ảnh").performClick()
        waitText("Đã xuất ảnh", 60_000)
        rule.waitForIdle()
        shot("${shotPrefix}_saved")
    }

    @Test
    fun a_home() {
        rule.waitForIdle()
        shot("00_home")
    }

    @Test
    fun b_photoId_toExport_andHistory() {
        openFeature("Photo ID")
        rule.waitUntil(30_000) { rule.onAllNodesWithTag("idFrame").fetchSemanticsNodes().isNotEmpty() }
        waitNotBusy()
        failIfError()
        shot("10_photo_id")
        tapInScroll("Xanh dương")   // tách nền + nền xanh
        waitNotBusy(90_000)
        failIfError()
        shot("11_photo_id_blue")
        rule.onNodeWithText("Lưu").performClick()
        waitText("Lưu vào thư viện ảnh", 60_000)
        // Ảnh thẻ kết quả phải có nền xanh dương thật (góc ảnh là nền, không phải người)
        val result = app.workspace().current.value?.bitmap ?: throw AssertionError("Không có ảnh kết quả")
        val corner = result.getPixel(3, 3)
        val blue = BackgroundColors.BLUE
        val diff = listOf(16, 8, 0).sumOf { sh -> kotlin.math.abs(((corner shr sh) and 0xFF) - ((blue shr sh) and 0xFF)) }
        if (diff > 30) throw AssertionError("Nền ảnh thẻ không phải xanh dương: #%06X".format(corner and 0xFFFFFF))
        saveFromExport("12_photo_id")
        rule.onNodeWithText("Xem lịch sử").performClick()
        waitText("Lịch sử xuất ảnh")
        rule.waitForIdle()
        shot("13_history")
    }

    @Test
    fun c_photoId_toPrintStudio() {
        openFeature("Photo ID")
        rule.waitUntil(30_000) { rule.onAllNodesWithTag("idFrame").fetchSemanticsNodes().isNotEmpty() }
        waitNotBusy()
        rule.onNodeWithText("Ghép in").performClick()
        waitText("Xuất trang in", 60_000)
        waitNotBusy()
        failIfError()
        shot("20_print_10x15")
        tapInScroll("A4")
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("A4:", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        shot("21_print_a4")
        rule.onNodeWithText("Xuất trang in").performClick()
        saveFromExport("22_print")
    }

    @Test
    fun d_editor() {
        openFeature("Photo Editor")
        waitText("Xong · Xuất ảnh")
        waitNotBusy()
        failIfError()
        rule.onNodeWithText("Tương phản").performScrollTo().performClick()
        rule.waitForIdle()
        shot("30_editor")
        rule.onNodeWithText("Xong · Xuất ảnh").performClick()
        saveFromExport("31_editor")
    }

    @Test
    fun e_background() {
        openFeature("Background")
        waitText("Xong · Xuất ảnh")
        waitNotBusy(90_000)
        failIfError()
        if (exists("Thông báo")) throw AssertionError("Tách nền báo lỗi trên thiết bị")
        rule.onNodeWithText("Xong · Xuất ảnh").assertIsEnabled()
        waitBackgroundPreview()
        rule.onNodeWithText("Đỏ").performScrollTo().performClick()
        waitBackgroundPreview()
        shot("40_background_red")
        rule.onNodeWithText("Trong suốt").performScrollTo().performClick()
        waitBackgroundPreview()
        shot("41_background_transparent")
        rule.onNodeWithText("Xong · Xuất ảnh").performClick()
        waitText("Lưu vào thư viện ảnh")
        waitNotBusy()
        // Ảnh trong suốt → Export tự chọn PNG
        saveFromExport("42_background")
    }

    @Test
    fun f_freeEdit() {
        openFeature("Free Edit")
        waitText("Lưu thành bản chỉnh sửa mới")
        waitNotBusy()
        failIfError()
        rule.onNodeWithText("1:1").performScrollTo().performClick()
        rule.waitForIdle()
        shot("50_free_crop")
        rule.onNodeWithText("Xoay & lật").performScrollTo().performClick()
        rule.onNodeWithContentDescription("+90°").performClick()
        // Vùng cắt 1:1 (1200×1200) phải được giữ khi xoay 90°
        waitText("Đầu ra: 1200 × 1200 px", 10_000)
        // Ảnh xem trước phải được dựng lại theo góc xoay mới
        rule.waitUntil(20_000) {
            rule.onAllNodes(hasTestTag("freePreview") and hasStateDescription("ready")).fetchSemanticsNodes().isNotEmpty()
        }
        shot("51_free_rotate")
        rule.onNodeWithText("Lưu thành bản chỉnh sửa mới").performClick()
        saveFromExport("52_free")
    }

    @Test
    fun g_exportDirect_webp() {
        openFeature("Export Center")
        waitText("Lưu vào thư viện ảnh")
        waitNotBusy()
        tapInScroll("WebP")
        rule.waitForIdle()
        saveFromExport("60_webp")
    }
}
