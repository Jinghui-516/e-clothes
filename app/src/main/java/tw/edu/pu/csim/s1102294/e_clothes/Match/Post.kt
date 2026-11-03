package tw.edu.pu.csim.s1120336.e_fit.Match

data class Post(
    var postId: String = "",
    val userName: String = "匿名使用者",
    val userAvatar: String = "",
    val imageUrls: List<String> = listOf(),
    val caption: String = "",
    val likedBy: List<String> = listOf(),
    val timestamp: Long = 0,

    val commentCount: Int = 0,
    val previewComments: List<String> = listOf(),

    // 🌟 這裡新增一個欄位，用來儲存這篇貼文的風格標籤 (例如：["日系", "街頭"])
    val styleTags: List<String> = listOf()
)