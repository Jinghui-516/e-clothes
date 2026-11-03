package tw.edu.pu.csim.s1120336.e_fit.Match

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import tw.edu.pu.csim.s1120336.e_fit.R
import java.text.SimpleDateFormat
import java.util.*

data class ChatMessage(
    val sender: String = "",
    val text: String = "",
    val imageUrl: String = "",
    val stickerResName: String = "",
    val timestamp: Long = 0
)

class ChatRoomActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()
    private val myEmail = FirebaseAuth.getInstance().currentUser?.email ?: ""
    private var friendEmail = ""
    private var friendName = ""
    private var friendAvatar = ""
    private var roomId = ""

    lateinit var rvMessages: RecyclerView
    lateinit var etMessage: EditText
    lateinit var btnSend: ImageView
    lateinit var tvChatTitle: TextView
    lateinit var btnOpenWardrobe: ImageView
    lateinit var btnSticker: ImageView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat_room)

        friendEmail = intent.getStringExtra("FRIEND_EMAIL") ?: ""
        friendName = intent.getStringExtra("FRIEND_NAME") ?: "聊天室"
        friendAvatar = intent.getStringExtra("FRIEND_AVATAR") ?: ""
        roomId = if (myEmail < friendEmail) "${myEmail}_${friendEmail}" else "${friendEmail}_${myEmail}"

        tvChatTitle = findViewById(R.id.tv_chat_title)
        tvChatTitle.text = friendName
        etMessage = findViewById(R.id.et_message)
        btnSend = findViewById(R.id.btn_send)
        btnOpenWardrobe = findViewById(R.id.btn_open_wardrobe)
        btnSticker = findViewById(R.id.btn_sticker)
        rvMessages = findViewById(R.id.rv_messages)
        rvMessages.layoutManager = LinearLayoutManager(this).apply { stackFromEnd = true }

        findViewById<ImageView>(R.id.btn_back).setOnClickListener { finish() }

        btnSend.setOnClickListener {
            val text = etMessage.text.toString().trim()
            if (text.isNotEmpty()) {
                sendMessage(text, "", "")
                etMessage.text.clear()
            }
        }

        btnOpenWardrobe.setOnClickListener {
            fetchAndShowUserOutfits()
        }

        btnSticker.setOnClickListener {
            showStickerPickerDialog()
        }

        listenForMessages()
    }

    private fun fetchAndShowUserOutfits() {
        db.collection(myEmail).document("我的搭配").collection("items")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .get()
            .addOnSuccessListener { snapshot ->
                val outfits = snapshot.documents.mapNotNull { it.getString("imageUrl") }

                if (outfits.isEmpty()) {
                    Toast.makeText(this, "您的搭配庫目前是空的唷！", Toast.LENGTH_SHORT).show()
                    return@addOnSuccessListener
                }

                showOutfitPickerDialog(outfits)
            }
    }

    private fun showOutfitPickerDialog(outfits: List<String>) {
        val recyclerView = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@ChatRoomActivity, 2)
            setPadding(16, 16, 16, 16)
            clipToPadding = false
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("傳送我的穿搭卡片 👕✨")
            .setView(recyclerView)
            .setNegativeButton("取消", null)
            .show()

        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.90).toInt(),
            (resources.displayMetrics.heightPixels * 0.75).toInt()
        )

        recyclerView.adapter = ChatOutfitAdapter(outfits) { selectedUrl ->
            dialog.dismiss()
            sendMessage("[分享了一套穿搭]", selectedUrl, "")
        }
    }

    private fun showStickerPickerDialog() {
        val stickerList = listOf(
            "sticker_1", "sticker_2", "sticker_3", "sticker_4",
            "sticker_5", "sticker_6", "sticker_7", "sticker_8",
            "sticker_9", "sticker_10", "sticker_11", "sticker_12"
        )

        val recyclerView = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@ChatRoomActivity, 3)
            setPadding(16, 16, 16, 16)
            clipToPadding = false
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("選擇貼圖")
            .setView(recyclerView)
            .setNegativeButton("取消", null)
            .show()

        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.90).toInt(),
            (resources.displayMetrics.heightPixels * 0.65).toInt()
        )

        recyclerView.adapter = StickerAdapter(stickerList) { stickerName ->
            dialog.dismiss()
            sendMessage("[傳送了一張貼圖]", "", stickerName)
        }
    }

    private fun sendMessage(text: String, imageUrl: String, stickerResName: String) {
        val timestamp = System.currentTimeMillis()
        val msg = ChatMessage(myEmail, text, imageUrl, stickerResName, timestamp)

        db.collection("Chats").document(roomId).collection("Messages").add(msg)

        db.collection("users").document(friendEmail).get().addOnSuccessListener { doc ->
            val isFriendNotificationsEnabled = if (doc.exists()) {
                doc.getBoolean("notificationsEnabled") ?: true
            } else {
                true
            }

            val previewText = when {
                imageUrl.isNotEmpty() -> "[分享了一套穿搭]"
                stickerResName.isNotEmpty() -> "[傳送了一張貼圖]"
                else -> text
            }

            val chatDataForMe = hashMapOf(
                "lastMessage" to previewText,
                "timestamp" to timestamp,
                "friendEmail" to friendEmail,
                "friendName" to friendName,
                "friendAvatar" to friendAvatar
            )
            db.collection(myEmail).document("RecentChats").collection("Rooms").document(friendEmail).set(chatDataForMe)

            if (isFriendNotificationsEnabled) {
                val chatDataForFriend = hashMapOf(
                    "lastMessage" to previewText,
                    "timestamp" to timestamp,
                    "friendEmail" to myEmail,
                    "friendName" to (FirebaseAuth.getInstance().currentUser?.displayName ?: "我"),
                    "friendAvatar" to ""
                )
                db.collection(friendEmail).document("RecentChats").collection("Rooms").document(myEmail).set(chatDataForFriend)
            }
        }
    }

    private fun listenForMessages() {
        db.collection("Chats").document(roomId).collection("Messages")
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, _ ->
                val list = snapshot?.toObjects(ChatMessage::class.java) ?: emptyList()
                rvMessages.adapter = ChatAdapter(list)
                if (list.isNotEmpty()) rvMessages.scrollToPosition(list.size - 1)
            }
    }

    private fun showImagePopup(imageUrl: String) {
        val dialog = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_image_preview, null)

        val ivPreview = view.findViewById<ImageView>(R.id.iv_preview_image)
        val btnClose = view.findViewById<ImageView>(R.id.btn_close_preview)

        Glide.with(this).load(imageUrl).into(ivPreview)

        btnClose.setOnClickListener {
            dialog.dismiss()
        }

        dialog.setContentView(view)
        dialog.show()
    }

    private fun isSameDay(date1: Date, date2: Date): Boolean {
        val cal1 = Calendar.getInstance().apply { time = date1 }
        val cal2 = Calendar.getInstance().apply { time = date2 }
        return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) &&
                cal1.get(Calendar.DAY_OF_YEAR) == cal2.get(Calendar.DAY_OF_YEAR)
    }

    inner class ChatAdapter(private val list: List<ChatMessage>) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            object : RecyclerView.ViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.item_chat_message, parent, false)) {}

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val msg = list[position]
            val layoutLeft = holder.itemView.findViewById<View>(R.id.layout_left)
            val layoutRight = holder.itemView.findViewById<View>(R.id.layout_right)

            val tvRightMessage = holder.itemView.findViewById<TextView>(R.id.tv_right_message)
            val cardRightImage = holder.itemView.findViewById<View>(R.id.card_right_image)
            val ivRightImage = holder.itemView.findViewById<ImageView>(R.id.iv_right_image)
            val ivRightSticker = holder.itemView.findViewById<ImageView>(R.id.iv_right_sticker)
            val tvRightTime = holder.itemView.findViewById<TextView>(R.id.tv_right_time)

            val tvLeftMessage = holder.itemView.findViewById<TextView>(R.id.tv_left_message)
            val cardLeftImage = holder.itemView.findViewById<View>(R.id.card_left_image)
            val ivLeftImage = holder.itemView.findViewById<ImageView>(R.id.iv_left_image)
            val ivLeftSticker = holder.itemView.findViewById<ImageView>(R.id.iv_left_sticker)
            val tvLeftTime = holder.itemView.findViewById<TextView>(R.id.tv_left_time)

            val timeString = try {
                val messageDate = Date(msg.timestamp)
                val currentDate = Date()

                val fmt = if (isSameDay(messageDate, currentDate)) {
                    SimpleDateFormat("HH:mm", Locale.getDefault())
                } else {
                    SimpleDateFormat("MM/dd HH:mm", Locale.getDefault())
                }
                fmt.format(messageDate)
            } catch (e: Exception) {
                ""
            }

            if (msg.sender == myEmail) {
                layoutRight.visibility = View.VISIBLE
                layoutLeft.visibility = View.GONE
                tvRightTime.text = timeString

                when {
                    msg.stickerResName.isNotEmpty() -> {
                        tvRightMessage.visibility = View.GONE
                        cardRightImage.visibility = View.GONE
                        ivRightSticker.visibility = View.VISIBLE
                        val resId = holder.itemView.context.resources.getIdentifier(msg.stickerResName, "drawable", holder.itemView.context.packageName)
                        ivRightSticker.setImageResource(resId)
                    }
                    msg.imageUrl.isNotEmpty() -> {
                        tvRightMessage.visibility = View.GONE
                        cardRightImage.visibility = View.VISIBLE
                        ivRightSticker.visibility = View.GONE
                        Glide.with(holder.itemView.context).load(msg.imageUrl).into(ivRightImage)

                        cardRightImage.setOnClickListener { showImagePopup(msg.imageUrl) }
                        ivRightImage.setOnClickListener { showImagePopup(msg.imageUrl) }
                    }
                    else -> {
                        tvRightMessage.visibility = View.VISIBLE
                        tvRightMessage.text = msg.text
                        cardRightImage.visibility = View.GONE
                        ivRightSticker.visibility = View.GONE
                    }
                }
            } else {
                layoutRight.visibility = View.GONE
                layoutLeft.visibility = View.VISIBLE
                tvLeftTime.text = timeString

                when {
                    msg.stickerResName.isNotEmpty() -> {
                        tvLeftMessage.visibility = View.GONE
                        cardLeftImage.visibility = View.GONE
                        ivLeftSticker.visibility = View.VISIBLE
                        val resId = holder.itemView.context.resources.getIdentifier(msg.stickerResName, "drawable", holder.itemView.context.packageName)
                        ivLeftSticker.setImageResource(resId)
                    }
                    msg.imageUrl.isNotEmpty() -> {
                        tvLeftMessage.visibility = View.GONE
                        cardLeftImage.visibility = View.VISIBLE
                        ivLeftSticker.visibility = View.GONE
                        Glide.with(holder.itemView.context).load(msg.imageUrl).into(ivLeftImage)

                        cardLeftImage.setOnClickListener { showImagePopup(msg.imageUrl) }
                        ivLeftImage.setOnClickListener { showImagePopup(msg.imageUrl) }
                    }
                    else -> {
                        tvLeftMessage.visibility = View.VISIBLE
                        tvLeftMessage.text = msg.text
                        cardLeftImage.visibility = View.GONE
                        ivLeftSticker.visibility = View.GONE
                    }
                }

                Glide.with(holder.itemView.context).load(friendAvatar).placeholder(R.drawable.user).into(holder.itemView.findViewById(R.id.iv_friend_avatar))
            }
        }
        override fun getItemCount() = list.size
    }

    inner class StickerAdapter(
        private val stickers: List<String>,
        private val onSelect: (String) -> Unit
    ) : RecyclerView.Adapter<StickerAdapter.ViewHolder>() {

        inner class ViewHolder(val imageView: ImageView) : RecyclerView.ViewHolder(imageView)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val imageView = ImageView(parent.context).apply {
                // 🌟 強制設定為固定大小的小正方形 (85dp x 85dp)
                layoutParams = RecyclerView.LayoutParams(
                    (85 * resources.displayMetrics.density).toInt(),
                    (85 * resources.displayMetrics.density).toInt()
                ).apply { setMargins(12, 12, 12, 12) }

                // 🌟 讓圖片置中縮放，且不設定任何背景顏色(無外框)
                scaleType = ImageView.ScaleType.FIT_CENTER
                background = null
            }
            return ViewHolder(imageView)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val stickerName = stickers[position]
            val resId = holder.imageView.context.resources.getIdentifier(stickerName, "drawable", holder.imageView.context.packageName)
            holder.imageView.setImageResource(resId)
            holder.imageView.setOnClickListener { onSelect(stickerName) }
        }

        override fun getItemCount() = stickers.size
    }

    inner class ChatOutfitAdapter(
        private val urls: List<String>,
        private val onSelect: (String) -> Unit
    ) : RecyclerView.Adapter<ChatOutfitAdapter.ViewHolder>() {

        inner class ViewHolder(val imageView: ImageView) : RecyclerView.ViewHolder(imageView)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val imageView = ImageView(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (180 * resources.displayMetrics.density).toInt()
                ).apply { setMargins(8, 8, 8, 8) }
                scaleType = ImageView.ScaleType.FIT_CENTER
                setBackgroundColor(android.graphics.Color.parseColor("#F5F5F5"))
            }
            return ViewHolder(imageView)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val url = urls[position]
            Glide.with(holder.imageView.context).load(url).into(holder.imageView)
            holder.imageView.setOnClickListener { onSelect(url) }
        }

        override fun getItemCount() = urls.size
    }
}