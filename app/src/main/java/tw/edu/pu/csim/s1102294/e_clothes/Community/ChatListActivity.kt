package tw.edu.pu.csim.s1120336.e_fit.Match

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import tw.edu.pu.csim.s1120336.e_fit.R

class ChatListActivity : AppCompatActivity() {
    private val db = FirebaseFirestore.getInstance()
    private val myEmail = FirebaseAuth.getInstance().currentUser?.email ?: ""
    private lateinit var rvChatList: RecyclerView

    data class ChatRoom(val friendEmail: String, var friendName: String, var friendAvatar: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat_list)
        findViewById<ImageView>(R.id.btn_back_to_match).setOnClickListener { finish() }
        rvChatList = findViewById(R.id.rv_chat_list)
        rvChatList.layoutManager = LinearLayoutManager(this)

        db.collection(myEmail).document("RecentChats").collection("Rooms")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, _ ->
                val rawRooms = snapshot?.map { doc ->
                    ChatRoom(
                        friendEmail = doc.getString("friendEmail") ?: "",
                        friendName = doc.getString("friendName") ?: "使用者",
                        friendAvatar = doc.getString("friendAvatar") ?: ""
                    )
                } ?: emptyList()

                val chatRooms = rawRooms
                    .filter { it.friendEmail.isNotEmpty() && it.friendEmail != myEmail }
                    .distinctBy { it.friendEmail }

                if (chatRooms.isEmpty()) {
                    rvChatList.adapter = ChatListAdapter(emptyList())
                    return@addSnapshotListener
                }

                val validRooms = mutableListOf<ChatRoom>()
                var count = 0

                for (room in chatRooms) {
                    // 🌟 檢查該用戶是否還存在於資料庫中
                    db.collection(room.friendEmail).document("個人資料").get()
                        .addOnSuccessListener { fDoc ->
                            if (fDoc.exists()) {
                                // 帳號存在，更新最新資料並保留
                                val realName = fDoc.getString("使用者名稱")
                                if (!realName.isNullOrEmpty()) room.friendName = realName
                                val realAvatar = fDoc.getString("頭貼圖片")
                                if (!realAvatar.isNullOrEmpty()) room.friendAvatar = realAvatar

                                validRooms.add(room)
                            } else {
                                // 💀 帳號已經被刪除了！自動把這個幽靈聊天室從我的 RecentChats 拔除
                                db.collection(myEmail).document("RecentChats").collection("Rooms").document(room.friendEmail).delete()
                            }

                            count++
                            if (count == chatRooms.size) {
                                rvChatList.adapter = ChatListAdapter(validRooms)
                            }
                        }
                        .addOnFailureListener {
                            count++
                            if (count == chatRooms.size) {
                                rvChatList.adapter = ChatListAdapter(validRooms)
                            }
                        }
                }
            }
    }

    inner class ChatListAdapter(private val list: List<ChatRoom>) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            object : RecyclerView.ViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.item_friend, parent, false)) {}

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val room = list[position]
            holder.itemView.findViewById<TextView>(R.id.tv_friend_name).text = room.friendName

            Glide.with(holder.itemView.context)
                .load(room.friendAvatar)
                .placeholder(R.drawable.user)
                .into(holder.itemView.findViewById(R.id.iv_friend_avatar))

            holder.itemView.setOnClickListener {
                startActivity(Intent(this@ChatListActivity, ChatRoomActivity::class.java).apply {
                    putExtra("FRIEND_EMAIL", room.friendEmail)
                    putExtra("FRIEND_NAME", room.friendName)
                    putExtra("FRIEND_AVATAR", room.friendAvatar)
                })
            }
        }
        override fun getItemCount() = list.size
    }
}