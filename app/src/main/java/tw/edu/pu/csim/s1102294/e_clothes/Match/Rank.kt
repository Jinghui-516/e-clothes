package tw.edu.pu.csim.s1120336.e_fit.Match

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

import tw.edu.pu.csim.s1120336.e_fit.Community.Personal_Page
import tw.edu.pu.csim.s1120336.e_fit.R
import tw.edu.pu.csim.s1120336.e_fit.clothes.Wardrobe
import tw.edu.pu.csim.s1120336.e_fit.home

class Rank : AppCompatActivity() {

    lateinit var bottomNavigationView: BottomNavigationView
    lateinit var rankRecyclerView: RecyclerView
    private lateinit var tabOutfitRank: TextView
    private lateinit var tabRealRank: TextView

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    // 記錄目前顯示的榜單類型："outfit" = 搭配貼文排行, "real" = 實體穿搭排行
    private var currentRankType = "outfit"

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

        tabOutfitRank = findViewById(R.id.tab_outfit_rank)
        tabRealRank = findViewById(R.id.tab_real_rank)

        tabOutfitRank.setOnClickListener {
            if (currentRankType != "outfit") {
                currentRankType = "outfit"
                updateTabUI()
                loadWeeklyRankData()
            }
        }

        tabRealRank.setOnClickListener {
            if (currentRankType != "real") {
                currentRankType = "real"
                updateTabUI()
                loadWeeklyRankData()
            }
        }

        updateTabUI()
        loadWeeklyRankData()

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

    private fun updateTabUI() {
        val density = resources.displayMetrics.density
        val brandBlue = ContextCompat.getColor(this, R.color.brand_primary)

        val selectedBg = GradientDrawable().apply {
            cornerRadius = 20f * density
            setColor(brandBlue)
        }

        val unselectedBg = GradientDrawable().apply {
            cornerRadius = 20f * density
            setColor(Color.parseColor("#F5F5F5"))
        }

        tabOutfitRank.backgroundTintList = null
        tabRealRank.backgroundTintList = null

        if (currentRankType == "outfit") {
            tabOutfitRank.background = selectedBg
            tabOutfitRank.setTextColor(Color.WHITE)
            tabOutfitRank.setTypeface(null, Typeface.BOLD)

            tabRealRank.background = unselectedBg
            tabRealRank.setTextColor(Color.parseColor("#666666"))
            tabRealRank.setTypeface(null, Typeface.NORMAL)
        } else {
            tabRealRank.background = selectedBg
            tabRealRank.setTextColor(Color.WHITE)
            tabRealRank.setTypeface(null, Typeface.BOLD)

            tabOutfitRank.background = unselectedBg
            tabOutfitRank.setTextColor(Color.parseColor("#666666"))
            tabOutfitRank.setTypeface(null, Typeface.NORMAL)
        }
    }

    // 🌟 計算「本週一 00:00:00」的時間戳記
    private fun getCurrentWeekStartTimestamp(): Long {
        val calendar = Calendar.getInstance()
        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        if (dayOfWeek == Calendar.SUNDAY) {
            calendar.add(Calendar.DATE, -6)
        } else {
            calendar.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        }
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    // 🌟 核心邏輯：檢查是否已進入新的一週，同一週直接顯示快取名次，跨週才重新抓取並排序
    private fun loadWeeklyRankData() {
        val prefs = getSharedPreferences("WeeklyRankCache", Context.MODE_PRIVATE)
        val currentWeekStart = getCurrentWeekStartTimestamp()
        val lastUpdatedWeek = prefs.getLong("last_week_$currentRankType", -1L)
        val cachedJson = prefs.getString("cached_list_$currentRankType", null)

        // 如果是同一週且已有快取名單（且名單不為空），直接顯示本週固定的排序結果
        if (lastUpdatedWeek == currentWeekStart && !cachedJson.isNullOrEmpty()) {
            val cachedList = parseRankListFromJson(cachedJson)
            if (cachedList.isNotEmpty()) {
                rankRecyclerView.adapter = RankAdapter(cachedList)
                return
            }
        }

        // 若已跨入新的一週（或第一次開啟還沒有快取），從 Firestore 重新撈取所有貼文並重新排序
        fetchAndCacheRankData(currentWeekStart)
    }

    private fun fetchAndCacheRankData(currentWeekStart: Long) {
        val myEmail = auth.currentUser?.email ?: return

        db.collection(myEmail).document("friends").get().addOnSuccessListener { friendsDoc ->
            val myFriends = friendsDoc.get("list") as? List<*> ?: emptyList<Any>()

            db.collectionGroup("個人資料").get().addOnSuccessListener { profiles ->
                val privacyMap = mutableMapOf<String, Boolean>()
                for (doc in profiles) {
                    val email = doc.reference.parent.id
                    val isPrivate = doc.getBoolean("isPrivate") ?: false
                    privacyMap[email] = isPrivate
                }

                // 🌟 撈取「所有貼文」（不刪掉舊貼文），重新依照總讚數排序
                db.collection("AllPosts")
                    .get()
                    .addOnSuccessListener { documents ->
                        val realRankList = mutableListOf<RankData>()

                        for (document in documents) {
                            val userEmail = document.getString("userEmail") ?: ""

                            val postType = document.getString("postType") ?: "outfit"
                            if (postType != currentRankType) continue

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

                                if (likesCount > 0) {
                                    realRankList.add(RankData(name, caption, likesCount, postImageUrl, userEmail, postId))
                                }
                            }
                        }

                        val sortedRankList = realRankList
                            .sortedByDescending { it.likesCount }
                            .take(10)

                        // 🌟 將本週重新排序後的結果存入快取，直到下週一才會再次刷新
                        saveRankListToCache(currentWeekStart, sortedRankList)

                        rankRecyclerView.adapter = RankAdapter(sortedRankList)
                    }
            }
        }
    }

    private fun saveRankListToCache(weekStart: Long, list: List<RankData>) {
        val jsonArray = JSONArray()
        for (item in list) {
            val obj = JSONObject().apply {
                put("name", item.name)
                put("caption", item.caption)
                put("likesCount", item.likesCount)
                put("postImageUrl", item.postImageUrl)
                put("userEmail", item.userEmail)
                put("postId", item.postId)
            }
            jsonArray.put(obj)
        }
        getSharedPreferences("WeeklyRankCache", Context.MODE_PRIVATE).edit()
            .putLong("last_week_$currentRankType", weekStart)
            .putString("cached_list_$currentRankType", jsonArray.toString())
            .apply()
    }

    private fun parseRankListFromJson(jsonString: String): List<RankData> {
        val list = mutableListOf<RankData>()
        try {
            val jsonArray = JSONArray(jsonString)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(
                    RankData(
                        name = obj.optString("name", "匿名使用者"),
                        caption = obj.optString("caption", ""),
                        likesCount = obj.optInt("likesCount", 0),
                        postImageUrl = obj.optString("postImageUrl", ""),
                        userEmail = obj.optString("userEmail", ""),
                        postId = obj.optString("postId", "")
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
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