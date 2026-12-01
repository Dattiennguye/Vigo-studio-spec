package com.vigo.photostudio.core.permissions

/**
 * Chính sách quyền của ứng dụng (minSdk 29):
 *  - Chọn ảnh: Android Photo Picker (ActivityResultContracts.PickVisualMedia) → không cần quyền đọc bộ nhớ.
 *  - Lưu ảnh: MediaStore với RELATIVE_PATH + IS_PENDING → Android 10+ không cần WRITE_EXTERNAL_STORAGE.
 *  - Lưu vào thư mục tùy chọn: Storage Access Framework (CreateDocument) → người dùng chọn nơi lưu.
 *  - Chia sẻ: FileProvider tạm trong cache.
 *  - Không dùng Internet, không cần tài khoản.
 */
object PermissionPolicy {
    const val GALLERY_RELATIVE_PATH = "Pictures/VIGO Photo Studio"
    const val REQUIRES_RUNTIME_PERMISSIONS = false
}
