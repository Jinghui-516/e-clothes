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
import java.util.Calendar

import tw.edu.pu.csim.s1120336.e_fit.Community.Personal_Page
import tw.edu.pu.csim.s1120336.e_fit.R
import tw.edu.pu.csim.s1120336.e_fit.clothes.Wardrobe
import tw.edu.pu.csim.s1120336.e_fit.home

class Rank : AppCompatActivity() {

    lateinit var bottomNavigationView: BottomNavigationView
    lateinit var rankRecyclerView: RecyclerView

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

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

    private fun fetchRealRankData() {
        val myEmail = auth.currentUser?.email ?: return

        // 🌟 自動計算「本週一凌晨 00:00:00」的時間戳記
        val calendar = Calendar.getInstance()
        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        // 台灣/美國地區預設週日是一週的第一天，若是週日則往前退6天，否則直接設定為本週一
        if (dayOfWeek == Calendar.SUNDAY) {
            calendar.add(Calendar.DATE, -6)
        } else {
            calendar.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        }
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)

        val startOfWeekTimestamp = calendar.timeInMillis

        db.collection(myEmail).document("friends").get().addOnSuccessListener { friendsDoc ->
            val myFriends = friendsDoc.get("list") as? List<*> ?: emptyList<Any>()

            db.collectionGroup("個人資料").get().addOnSuccessListener { profiles ->
                val privacyMap = mutableMapOf<String, Boolean>()
                for (doc in profiles) {
                    val email = doc.reference.parent.id
                    val isPrivate = doc.getBoolean("isPrivate") ?: false
                    privacyMap[email] = isPrivate
                }

                // 🌟 只抓取大於等於「本週一時間戳記」的貼文，實現每週自動歸零
                db.collection("AllPosts")
                    .whereGreaterThanOrEqualTo("timestamp", startOfWeekTimestamp)
                    .get()
                    .addOnSuccessListener { documents ->
                        val realRankList = mutableListOf<RankData>()

                        for (document in documents) {
                            val userEmail = document.getString("userEmail") ?: ""

                            val isPrivate = privacyMap[userEmail] ?: false
                            val isMyFriend = myFriends.contains(userEmail)
                            val isMe = (userEmail == myEmail)

                            if (isMe || !isPrivate || isMyFriend) {
                                val postId = document.id
                                val name = document.getString("userName") ?: "匿名使用者"
                                val caption = document.getString("caption") ?: ""

                                val imageUrls = document.get("imageUrls") as? List<*>
                                val postImageUrl = imageUrls?.firstOrNull()?.toString() ?: ""

                                val likedBy = document.get("likedBy") as? List<*>
                                val likesCount = likedBy?.size ?: 0

                                // 只有讚數大於 0 的貼文才允許加入排行榜
                                if (likesCount > 0) {
                                    realRankList.add(RankData(name, caption, likesCount, postImageUrl, userEmail, postId))
                                }
                            }
                        }

                        // 🌟 排序並只取前 10 名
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
                // 確保跳轉至最新的 PostDetailActivity (包含按讚、留言、珍藏功能)
                val intent = Intent(holder.itemView.context, PostDetailActivity::class.java)
                intent.putExtra("POST_ID", data.postId)
                holder.itemView.context.startActivity(intent)
            }
        }

        override fun getItemCount() = list.size
    }
}