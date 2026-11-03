package tw.edu.pu.csim.s1120336.e_fit.Match

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.bumptech.glide.Glide
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import tw.edu.pu.csim.s1120336.e_fit.R

class PostDetailActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()
    private val currentUserEmail = FirebaseAuth.getInstance().currentUser?.email ?: ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_post_detail)

        val btnBack = findViewById<ImageView>(R.id.btn_back)
        btnBack.setOnClickListener { finish() }

        val postId = intent.getStringExtra("POST_ID") ?: return

        val tvName = findViewById<TextView>(R.id.tv_post_name)
        val ivAvatar = findViewById<ImageView>(R.id.iv_post_avatar)
        val viewPager = findViewById<ViewPager2>(R.id.viewPager_post_images)
        val tvCaption = findViewById<TextView>(R.id.tv_post_caption)

        // 互動按鈕綁定
        val btnLike = findViewById<ImageView>(R.id.btn_post_like)
        val tvLikesCount = findViewById<TextView>(R.id.tv_post_likes_count)
        val tvLikes = findViewById<TextView>(R.id.tv_post_likes)
        val btnComment = findViewById<ImageView>(R.id.btn_post_comment)
        val tvCommentsCount = findViewById<TextView>(R.id.tv_post_comments_count)
        val btnBookmark = findViewById<ImageView>(R.id.btn_post_bookmark)
        val rvTags = findViewById<RecyclerView>(R.id.rv_post_detail_tags)

        db.collection("AllPosts").document(postId).get().addOnSuccessListener { doc ->
            if (doc.exists()) {
                tvName.text = doc.getString("userName") ?: ""
                tvCaption.text = doc.getString("caption") ?: ""

                val avatarUrl = doc.getString("userAvatar") ?: ""
                Glide.with(this).load(avatarUrl).placeholder(R.drawable.user).into(ivAvatar)

                val imageUrls = doc.get("imageUrls") as? List<String> ?: emptyList()
                if (imageUrls.isNotEmpty()) {
                    viewPager.adapter = ImageSliderAdapter(imageUrls)
                }

                // 🌟 風格標籤處理
                val styleTags = doc.get("styleTags") as? List<String> ?: emptyList()
                if (styleTags.isNotEmpty()) {
                    rvTags.visibility = View.VISIBLE
                    rvTags.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(
                        this, androidx.recyclerview.widget.LinearLayoutManager.HORIZONTAL, false
                    )
                    rvTags.adapter = DetailTagAdapter(styleTags)
                } else {
                    rvTags.visibility = View.GONE
                }

                // 🌟 留言數量與點擊跳轉
                val commentCount = doc.getLong("commentCount")?.toInt() ?: 0
                tvCommentsCount.text = commentCount.toString()
                btnComment.setOnClickListener {
                    val intent = Intent(this, CommentActivity::class.java)
                    intent.putExtra("POST_ID", postId)
                    startActivity(intent)
                }

                // 🌟 按讚邏輯
                var likedBy = doc.get("likedBy") as? MutableList<String> ?: mutableListOf()
                var isLiked = likedBy.contains(currentUserEmail)

                btnLike.setImageResource(if (isLiked) R.drawable.ic_clothes else R.drawable.ic_hanger)
                tvLikesCount.text = likedBy.size.toString()
                tvLikes.text = "${likedBy.size} 個讚"

                btnLike.setOnClickListener {
                    btnLike.isEnabled = false
                    val postRef = db.collection("AllPosts").document(postId)
                    if (isLiked) {
                        postRef.update("likedBy", FieldValue.arrayRemove(currentUserEmail)).addOnSuccessListener {
                            isLiked = false
                            likedBy.remove(currentUserEmail)
                            btnLike.setImageResource(R.drawable.ic_hanger)
                            tvLikesCount.text = likedBy.size.toString()
                            tvLikes.text = "${likedBy.size} 個讚"
                            btnLike.isEnabled = true
                        }
                    } else {
                        postRef.update("likedBy", FieldValue.arrayUnion(currentUserEmail)).addOnSuccessListener {
                            isLiked = true
                            likedBy.add(currentUserEmail)
                            btnLike.setImageResource(R.drawable.ic_clothes)
                            tvLikesCount.text = likedBy.size.toString()
                            tvLikes.text = "${likedBy.size} 個讚"
                            btnLike.isEnabled = true
                        }
                    }
                }

                // 🌟 珍藏邏輯
                val postImageUrl = imageUrls.firstOrNull()
                if (postImageUrl != null && currentUserEmail.isNotEmpty()) {
                    val collectionRef = db.collection(currentUserEmail).document("我的珍藏").collection("items")

                    collectionRef.whereEqualTo("imageUrl", postImageUrl).get().addOnSuccessListener { snapshot ->
                        var isBookmarked = !snapshot.isEmpty
                        var savedDocId = if (isBookmarked) snapshot.documents.first().id else null

                        btnBookmark.setImageResource(if (isBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark)

                        btnBookmark.setOnClickListener {
                            btnBookmark.isEnabled = false
                            if (isBookmarked && savedDocId != null) {
                                collectionRef.document(savedDocId!!).delete().addOnSuccessListener {
                                    isBookmarked = false
                                    savedDocId = null
                                    btnBookmark.setImageResource(R.drawable.ic_bookmark)
                                    btnBookmark.isEnabled = true
                                    Toast.makeText(this, "已取消珍藏", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                val savedData = hashMapOf(
                                    "imageUrl" to postImageUrl,
                                    "timestamp" to com.google.firebase.Timestamp.now()
                                )
                                collectionRef.add(savedData).addOnSuccessListener { docRef ->
                                    isBookmarked = true
                                    savedDocId = docRef.id
                                    btnBookmark.setImageResource(R.drawable.ic_bookmark_filled)
                                    btnBookmark.isEnabled = true
                                    Toast.makeText(this, "已成功加入珍藏！✨", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    inner class ImageSliderAdapter(private val images: List<String>) : RecyclerView.Adapter<ImageSliderAdapter.ImgViewHolder>() {
        inner class ImgViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val img: ImageView = v.findViewById(R.id.iv_single_post_img)
        }
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = ImgViewHolder(
            LayoutInflater.from(parent.context).inflate(R.layout.item_post_image_single, parent, false)
        )
        override fun onBindViewHolder(holder: ImgViewHolder, pos: Int) {
            Glide.with(holder.itemView.context).load(images[pos]).into(holder.img)
        }
        override fun getItemCount() = images.size
    }

    inner class DetailTagAdapter(private val tags: List<String>) : RecyclerView.Adapter<DetailTagAdapter.TagViewHolder>() {
        inner class TagViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val tvTag: TextView = view.findViewById(android.R.id.text1)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TagViewHolder {
            val tv = TextView(parent.context).apply {
                id = android.R.id.text1
                setPadding(32, 12, 32, 12)
                textSize = 13f
                setTextColor(android.graphics.Color.parseColor("#755746"))

                val bg = android.graphics.drawable.GradientDrawable()
                bg.cornerRadius = 40f
                bg.setColor(android.graphics.Color.parseColor("#F5F5F5"))
                background = bg

                val params = ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                params.setMargins(0, 0, 16, 0)
                layoutParams = params
            }
            return TagViewHolder(tv)
        }

        override fun onBindViewHolder(holder: TagViewHolder, position: Int) {
            holder.tvTag.text = "#${tags[position]}"
        }

        override fun getItemCount() = tags.size
    }
}