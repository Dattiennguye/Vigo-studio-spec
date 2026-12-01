package com.vigo.photostudio.core.utils

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi

/**
 * Luồng xử lý ảnh tách khỏi UI Thread. Giới hạn song song để không cùng lúc
 * giữ nhiều Bitmap độ phân giải lớn trong bộ nhớ.
 */
@OptIn(ExperimentalCoroutinesApi::class)
object ImageDispatchers {
    val compute = Dispatchers.Default.limitedParallelism(2)
    val io = Dispatchers.IO.limitedParallelism(4)
}
