package tw.edu.pu.csim.s1120336.e_fit.Match

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import tw.edu.pu.csim.s1120336.e_fit.R
import java.util.*

class share_Match : AppCompatActivity() {

    private val imageUris = mutableListOf<Uri>()
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private lateinit var progressBar: ProgressBar
    private lateinit var btnShare: TextView

    // 🌟 新增：記錄貼文類型 ("outfit" = 搭配貼文, "real" = 實體穿搭)
    private var postType: String = "outfit"

    // 宣告風格標籤的 Adapter
    private lateinit var tagAdapter: StyleTagAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_share_match)

        val rvPreviews: RecyclerView = findViewById(R.id.rv_image_previews)
        val etCaption: EditText = findViewById(R.id.et_caption)
        btnShare = findViewById(R.id.btn_share)
        val btnCancel: TextView = findViewById(R.id.btn_cancel)
        progressBar = findViewById(R.id.upload_progress)

        // 綁定風格標籤的 RecyclerView
        val rvStyleTags: RecyclerView = findViewById(R.id.rv_style_tags)

        // 🌟 接收貼文類型，若未傳遞則預設為 "outfit"
        postType = intent.getStringExtra("post_type") ?: "outfit"

        // 1. 接收多張圖片的 Uri 列表
        val uriStrings = intent.getStringArrayListExtra("selected_images_uris")
        uriStrings?.forEach { imageUris.add(Uri.parse(it)) }

        // 2. 設定 RecyclerView 展示預覽圖片
        rvPreviews.adapter = ImagePreviewAdapter(imageUris)

        // 3. 設定 14 種風格標籤
        val styleList = listOf(
            "帥氣", "可愛", "日常", "休閒",
            "韓系", "日系", "街頭", "運動",
            "復古", "甜美", "簡約", "氣質",
            "Y2K", "正式"
        )

        // 4. 設定兩欄式網格並綁定 TagAdapter
        rvStyleTags.layoutManager = GridLayoutManager(this, 2)
        tagAdapter = StyleTagAdapter(styleList)
        rvStyleTags.adapter = tagAdapter

        btnCancel.setOnClickListener { finish() }

        // 5. 分享按鈕邏輯
        btnShare.setOnClickListener {
            val caption = etCaption.text.toString().trim()
            val selectedTags = tagAdapter.selectedTags.toList()

            if (imageUris.isEmpty()) {
                Toast.makeText(this, "請至少選擇一張照片", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (selectedTags.isEmpty()) {
                Toast.makeText(this, "請至少選擇一種風格標籤喔！", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            btnShare.isEnabled = false
            startMultiUpload(caption, selectedTags)
        }
    }

    // 處理多張圖片上傳
    private fun startMultiUpload(caption: String, selectedTags: List<String>) {
        progressBar.visibility = View.VISIBLE
        val uploadedUrls = mutableListOf<String>()
        var uploadCount = 0

        for (uri in imageUris) {
            val uriString = uri.toString()

            if (uriString.startsWith("http://") || uriString.startsWith("https://")) {
                uploadedUrls.add(uriString)
                uploadCount++

                if (uploadCount == imageUris.size) {
                    saveToFirestore(caption, uploadedUrls, selectedTags)
                }
            } else {
                val ref = FirebaseStorage.getInstance().reference.child("posts/${UUID.randomUUID()}.jpg")
                ref.putFile(uri).addOnSuccessListener {
                    ref.downloadUrl.addOnSuccessListener { downloadUrl ->
                        uploadedUrls.add(downloadUrl.toString())
                        uploadCount++

                        if (uploadCount == imageUris.size) {
                            saveToFirestore(caption, uploadedUrls, selectedTags)
                        }
                    }
                }.addOnFailureListener {
                    progressBar.visibility = View.GONE
                    btnShare.isEnabled = true
                    Toast.makeText(this, "上傳失敗，請重試", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // 發文時寫入 AllPosts
    private fun saveToFirestore(caption: String, imageUrls: List<String>, selectedTags: List<String>) {
        val email = auth.currentUser?.email
        if (email == null) {
            progressBar.visibility = View.GONE
            btnShare.isEnabled = true
            Toast.makeText(this, "登入逾期，請重新登入", Toast.LENGTH_SHORT).show()
            return
        }

        db.collection(email).document("個人資料").get().addOnSuccessListener { doc ->
            var realName = "匿名使用者"
            var realAvatar = ""

            if (doc.exists()) {
                realName = doc.getString("使用者名稱") ?: "匿名使用者"
                realAvatar = doc.getString("頭貼圖片") ?: ""
            }

            val postData = hashMapOf(
                "userName" to realName,
                "userAvatar" to realAvatar,
                "userEmail" to email,
                "imageUrls" to imageUrls,
                "caption" to caption,
                "timestamp" to System.currentTimeMillis(),
                "likedBy" to listOf<String>(),
                "commentCount" to 0,
                "previewComments" to listOf<String>(),
                "styleTags" to selectedTags,
                "postType" to postType // 🌟 寫入貼文類型 ("outfit" 或 "real")，供排行榜分類篩選
            )

            db.collection("AllPosts").add(postData).addOnSuccessListener {
                Toast.makeText(this, "發布成功！", Toast.LENGTH_SHORT).show()
                finish()
            }.addOnFailureListener {
                progressBar.visibility = View.GONE
                btnShare.isEnabled = true
                Toast.makeText(this, "發布失敗，請重試", Toast.LENGTH_SHORT).show()
            }
        }.addOnFailureListener {
            progressBar.visibility = View.GONE
            btnShare.isEnabled = true
            Toast.makeText(this, "讀取個人資料失敗", Toast.LENGTH_SHORT).show()
        }
    }

    // 內部 Adapter 用於顯示圖片預覽
    inner class ImagePreviewAdapter(private val uris: List<Uri>) :
        RecyclerView.Adapter<ImagePreviewAdapter.ViewHolder>() {

        inner class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val img: ImageView = v.findViewById(R.id.iv_item_preview)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_image_preview, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            Glide.with(holder.itemView.context).load(uris[position]).into(holder.img)
        }

        override fun getItemCount() = uris.size
    }

    // 處理風格標籤點擊、變色、限制最多 5 個的 Adapter
    inner class StyleTagAdapter(
        private val tags: List<String>,
        private val maxSelect: Int = 5
    ) : RecyclerView.Adapter<StyleTagAdapter.TagViewHolder>() {

        val selectedTags = mutableSetOf<String>()

        inner class TagViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val tvTagName: TextView = view.findViewById(R.id.tv_tag_name)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TagViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_style_tag, parent, false)
            return TagViewHolder(view)
        }

        override fun onBindViewHolder(holder: TagViewHolder, position: Int) {
            val tag = tags[position]
            holder.tvTagName.text = "#$tag"

            val isSelected = selectedTags.contains(tag)
            updateButtonStyle(holder.tvTagName, isSelected)

            holder.itemView.setOnClickListener {
                if (isSelected) {
                    selectedTags.remove(tag)
                    notifyItemChanged(position)
                } else {
                    if (selectedTags.size >= maxSelect) {
                        Toast.makeText(holder.itemView.context, "最多只能選 $maxSelect 個喔！", Toast.LENGTH_SHORT).show()
                    } else {
                        selectedTags.add(tag)
                        notifyItemChanged(position)
                    }
                }
            }
        }

        override fun getItemCount() = tags.size

        private fun updateButtonStyle(tv: TextView, isSelected: Boolean) {
            val bg = android.graphics.drawable.GradientDrawable()
            bg.cornerRadius = 24f * tv.resources.displayMetrics.density

            if (isSelected) {
                bg.setColor(android.graphics.Color.parseColor("#755746"))
                tv.setTextColor(android.graphics.Color.WHITE)
            } else {
                bg.setColor(android.graphics.Color.parseColor("#F5F5F5"))
                tv.setTextColor(android.graphics.Color.parseColor("#666666"))
            }
            tv.background = bg
        }
    }
}