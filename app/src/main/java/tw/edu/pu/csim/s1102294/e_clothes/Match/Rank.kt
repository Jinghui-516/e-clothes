package tw.edu.pu.csim.s1120336.e_fit.Match

import android.content.Intent
import android.graphics.Color
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

import tw.edu.pu.csim.s1120336.e_fit.Community.Personal_Page
import tw.edu.pu.csim.s1120336.e_fit.R
import tw.edu.pu.csim.s1120336.e_fit.clothes.Wardrobe
import tw.edu.pu.csim.s1120336.e_fit.home

class Rank : AppCompatActivity() {

    lateinit var bottomNavigationView: BottomNavigationView
    lateinit var rankRecyclerView: RecyclerView

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance() // 🌟 新增 Auth 來獲取自己的信箱

    data class RankData(
        val name: String = "",
        val caption: String = "",
        val likesCount: Int = 0,
        val postImageUrl: String = "",
        val userEmail: String = "",
        val postId: String = ""
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_rank)

        rankRecyclerView = findViewById(R.id.rank_recycler_view)
        rankRecyclerView.layoutManager = LinearLayoutManager(this)

        fetchRealRankData()

        bottomNavigationView = findViewById(R.id.bottom_navigation)
        bottomNavigationView.selectedItemId = R.id.nav_rank
        bottomNavigationView.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_weather -> {
                    startActivity(Intent(this, home::class.java))
                    finish()
                    true
                }
                R.id.nav_wardrobe -> {
                    startActivity(Intent(this, Wardrobe::class.java))
                    finish()
                    true
                }
                R.id.nav_community -> {
                    startActivity(Intent(this, Match_home::class.java))
                    finish()
                    true
                }
                R.id.nav_profile -> {
                    startActivity(Intent(this, Personal_Page::class.java))
                    finish()
                    true
                }
                else -> true
            }
        }
    }

    // 🌟 全新的隱私過濾排行榜邏輯
    private fun fetchRealRankData() {
        val myEmail = auth.currentUser?.email ?: return

        // 步驟 1：先取得「我的好友名單」
        db.collection(myEmail).document("friends").get().addOnSuccessListener { friendsDoc ->
            val myFriends = friendsDoc.get("list") as? List<*> ?: emptyList<Any>()

            // 步驟 2：取得全站所有人的「個人資料」，建立隱私對照表
            db.collectionGroup("個人資料").get().addOnSuccessListener { profiles ->
                val privacyMap = mutableMapOf<String, Boolean>()
                for (doc in profiles) {
                    val email = doc.reference.parent.id // 信箱就是上一層資料夾名稱
                    val isPrivate = doc.getBoolean("isPrivate") ?: false
                    privacyMap[email] = isPrivate
                }

                // 步驟 3：撈取所有貼文並進行隱私過濾
                db.collection("AllPosts").get().addOnSuccessListener { documents ->
                    val realRankList = mutableListOf<RankData>()

                    for (document in documents) {
                        val userEmail = document.getString("userEmail") ?: ""

                        // 判斷狀態
                        val isPrivate = privacyMap[userEmail] ?: false
                        val isMyFriend = myFriends.contains(userEmail)
                        val isMe = (userEmail == myEmail)

                        // 🛡️ 隱私過濾核心邏輯：
                        // 如果是自己的貼文 -> 放行
                        // 如果對方是公開帳號 -> 放行
                        // 如果對方是私人帳號，但是是我的好友 -> 放行
                        if (isMe || !isPrivate || isMyFriend) {
                            val postId = document.id
                            val name = document.getString("userName") ?: "匿名使用者"
                            val caption = document.getString("caption") ?: ""

                            val imageUrls = document.get("imageUrls") as? List<*>
                            val postImageUrl = imageUrls?.firstOrNull()?.toString() ?: ""

                            val likedBy = document.get("likedBy") as? List<*>
                            val likesCount = likedBy?.size ?: 0

                            realRankList.add(RankData(name, caption, likesCount, postImageUrl, userEmail, postId))
                        }
                    }

                    // 排序並取前 10 名
                    val sortedRankList = realRankList
                        .sortedByDescending { it.likesCount }
                        .take(10)

                    rankRecyclerView.adapter = RankAdapter(sortedRankList)
                }
            }
        }
    }

    inner class RankAdapter(private val list: List<RankData>) : RecyclerView.Adapter<RankAdapter.ViewHolder>() {
        inner class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val tvRankNumber = v.findViewById<TextView>(R.id.tv_rank_number)
            val ivCrown = v.findViewById<ImageView>(R.id.iv_crown)
            val ivPostImage = v.findViewById<ImageView>(R.id.iv_post_image)
            val tvUsername = v.findViewById<TextView>(R.id.tv_username)
            val tvCaption = v.findViewById<TextView>(R.id.tv_caption)
            val tvLikesCount = v.findViewById<TextView>(R.id.tv_likes_count)
            val btnViewOutfit = v.findViewById<TextView>(R.id.btn_view_outfit)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_rank, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val data = list[position]
            val rank = position + 1

            holder.tvRankNumber.text = rank.toString()
            holder.tvUsername.text = data.name
            holder.tvCaption.text = data.caption
            holder.tvLikesCount.text = data.likesCount.toString()

            if (rank <= 3) {
                holder.ivCrown.visibility = View.VISIBLE
            } else {
                holder.ivCrown.visibility = View.GONE
            }

            Glide.with(holder.itemView.context)
                .load(data.postImageUrl)
                .placeholder(R.drawable.user)
                .into(holder.ivPostImage)

            holder.btnViewOutfit.setOnClickListener {
                val intent = Intent(holder.itemView.context, PostDetailActivity::class.java)
                intent.putExtra("POST_ID", data.postId)
                holder.itemView.context.startActivity(intent)
            }
        }

        override fun getItemCount() = list.size
    }
}