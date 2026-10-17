package tw.edu.pu.csim.s1120336.e_fit.Community

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.card.MaterialCardView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import tw.edu.pu.csim.s1120336.e_fit.R

class Friends : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private var searchedEmail: String = ""

    lateinit var btnViewRequests: Button
    lateinit var etSearch: EditText
    lateinit var btnSearch: Button
    lateinit var cardResult: MaterialCardView
    lateinit var tvResultName: TextView
    lateinit var ivResultAvatar: ImageView
    lateinit var btnAddFriend: Button
    lateinit var rvFriendsList: RecyclerView

    private val friendsList = mutableListOf<FriendData>()
    private lateinit var friendsAdapter: FriendsAdapter

    data class FriendData(val email: String, val name: String, val avatar: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_friends)

        val btnBack = findViewById<ImageView>(R.id.btn_back)
        btnBack.setOnClickListener { finish() }

        btnViewRequests = findViewById(R.id.btn_view_requests)
        etSearch = findViewById(R.id.et_search_username)
        etSearch.hint = "請輸入對方的使用者名稱..."

        btnSearch = findViewById(R.id.btn_search)
        cardResult = findViewById(R.id.card_search_result)
        tvResultName = findViewById(R.id.tv_result_name)
        ivResultAvatar = findViewById(R.id.iv_result_avatar)
        btnAddFriend = findViewById(R.id.btn_add_friend)

        rvFriendsList = findViewById(R.id.rv_friends_list)
        rvFriendsList.layoutManager = LinearLayoutManager(this)

        friendsAdapter = FriendsAdapter(friendsList)
        rvFriendsList.adapter = friendsAdapter
        setupSwipeToDelete()

        btnSearch.setOnClickListener {
            var nameToSearch = etSearch.text.toString().trim()

            if (nameToSearch.startsWith("@")) {
                nameToSearch = nameToSearch.substring(1)
            }

            if (nameToSearch.isNotEmpty()) {
                searchUserInFirestore(nameToSearch)
            } else {
                Toast.makeText(this, "請輸入要搜尋的使用者名稱", Toast.LENGTH_SHORT).show()
            }
        }

        btnAddFriend.setOnClickListener {
            addFriendToDatabase(searchedEmail)
        }

        btnViewRequests.setOnClickListener {
            loadAndShowRequests()
        }

        loadMyFriendsList()
        listenForFriendRequests()
    }

    private fun searchUserInFirestore(searchName: String) {
        val myEmail = auth.currentUser?.email ?: return

        db.collection("UserDirectory")
            .whereEqualTo("username", searchName)
            .get()
            .addOnSuccessListener { querySnapshot ->
                if (!querySnapshot.isEmpty) {
                    val doc = querySnapshot.documents[0]
                    val targetEmail = doc.getString("email") ?: ""

                    if (targetEmail == myEmail) {
                        Toast.makeText(this, "不能加自己為好友啦！", Toast.LENGTH_SHORT).show()
                        return@addOnSuccessListener
                    }

                    searchedEmail = targetEmail
                    cardResult.visibility = View.VISIBLE
                    tvResultName.text = "@${doc.getString("username")}"

                    val avatarUrl = doc.getString("avatar")
                    if (!avatarUrl.isNullOrEmpty()) {
                        Glide.with(this).load(avatarUrl).into(ivResultAvatar)
                    } else {
                        ivResultAvatar.setImageResource(R.drawable.user)
                    }

                    cardResult.setOnClickListener {
                        val intent = Intent(this@Friends, tw.edu.pu.csim.s1120336.e_fit.Community.Personal_Page::class.java)
                        intent.putExtra("TARGET_EMAIL", targetEmail)
                        startActivity(intent)
                    }

                    checkFriendStatus(targetEmail)

                } else {
                    cardResult.visibility = View.GONE
                    Toast.makeText(this, "找不到這個使用者名稱喔！(請確認大小寫完全相同)", Toast.LENGTH_SHORT).show()
                }
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "搜尋失敗，請稍後再試", Toast.LENGTH_SHORT).show()
                Log.e("SearchError", "Firebase 搜尋失敗原因: ", e)
            }
    }

    private fun checkFriendStatus(targetEmail: String) {
        val myEmail = auth.currentUser?.email ?: return

        val isAlreadyFriend = friendsList.any { it.email == targetEmail }
        if (isAlreadyFriend) {
            updateButtonState("已是好友", false)
            return
        }

        db.collection(targetEmail).document("friend_requests").collection("requests").document(myEmail)
            .get()
            .addOnSuccessListener { doc ->
                if (doc.exists()) {
                    updateButtonState("已送出邀請", false)
                } else {
                    updateButtonState("加好友", true)
                }
            }
    }

    private fun updateButtonState(text: String, isEnabled: Boolean) {
        btnAddFriend.text = text
        btnAddFriend.isEnabled = isEnabled
        if (isEnabled) {
            btnAddFriend.backgroundTintList = ColorStateList.valueOf(android.graphics.Color.parseColor("#EFEFEF"))
            btnAddFriend.setTextColor(android.graphics.Color.parseColor("#9C171E"))
        } else {
            btnAddFriend.backgroundTintList = ColorStateList.valueOf(android.graphics.Color.parseColor("#E0E0E0"))
            btnAddFriend.setTextColor(android.graphics.Color.parseColor("#888888"))
        }
    }

    private fun addFriendToDatabase(friendEmail: String) {
        val myEmail = auth.currentUser?.email ?: return
        val isAlreadyFriend = friendsList.any { it.email == friendEmail }
        if (isAlreadyFriend) {
            Toast.makeText(this, "你們已經是好友囉！", Toast.LENGTH_SHORT).show()
            return
        }

        updateButtonState("處理中...", false)

        db.collection(friendEmail).document("個人資料").get().addOnSuccessListener { doc ->
            val isPrivate = doc.getBoolean("isPrivate") ?: false
            val isFriendNotificationsEnabled = doc.getBoolean("notificationsEnabled") ?: true

            if (isPrivate) {
                val requestData = hashMapOf("senderEmail" to myEmail, "timestamp" to System.currentTimeMillis(), "status" to "pending")
                db.collection(friendEmail).document("friend_requests").collection("requests").document(myEmail)
                    .set(requestData)
                    .addOnSuccessListener {
                        Toast.makeText(this, "對方是私人帳號，已送出好友邀請等候同意！", Toast.LENGTH_LONG).show()
                        updateButtonState("已送出邀請", false)

                        if (isFriendNotificationsEnabled) {
                            val notificationData = hashMapOf("message" to "收到來自 $myEmail 的好友邀請", "timestamp" to System.currentTimeMillis())
                            db.collection(friendEmail).document("Notifications").collection("List").add(notificationData)
                        }
                    }
            } else {
                db.collection(myEmail).document("friends")
                    .set(hashMapOf("list" to FieldValue.arrayUnion(friendEmail)), com.google.firebase.firestore.SetOptions.merge())
                    .addOnSuccessListener {
                        db.collection(friendEmail).document("friends")
                            .set(hashMapOf("list" to FieldValue.arrayUnion(myEmail)), com.google.firebase.firestore.SetOptions.merge())

                        Toast.makeText(this, "加好友成功！", Toast.LENGTH_SHORT).show()
                        updateButtonState("已是好友", false)
                        loadMyFriendsList()

                        if (isFriendNotificationsEnabled) {
                            val notificationData = hashMapOf("message" to "新朋友加入：$myEmail", "timestamp" to System.currentTimeMillis())
                            db.collection(friendEmail).document("Notifications").collection("List").add(notificationData)
                        }
                    }
            }
        }
    }

    private fun setupSwipeToDelete() {
        val swipeHandler = object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT) {
            override fun onMove(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean = false

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val position = viewHolder.adapterPosition
                val friend = friendsList[position]

                AlertDialog.Builder(this@Friends)
                    .setTitle("解除好友 💔")
                    .setMessage("確定要解除與 @${friend.name} 的好友關係嗎？")
                    .setPositiveButton("確定解除") { _, _ ->
                        deleteFriendFromDatabase(friend, position)
                    }
                    .setNegativeButton("取消") { _, _ ->
                        friendsAdapter.notifyItemChanged(position)
                    }
                    .setCancelable(false)
                    .show()
            }

            override fun onChildDraw(c: android.graphics.Canvas, recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, dX: Float, dY: Float, actionState: Int, isCurrentlyActive: Boolean) {
                val itemView = viewHolder.itemView
                val background = android.graphics.drawable.ColorDrawable(android.graphics.Color.parseColor("#9C171E"))
                val icon = androidx.core.content.ContextCompat.getDrawable(this@Friends, android.R.drawable.ic_menu_delete)

                if (dX < 0) {
                    background.setBounds(itemView.right + dX.toInt(), itemView.top, itemView.right, itemView.bottom)
                    background.draw(c)

                    icon?.let {
                        androidx.core.graphics.drawable.DrawableCompat.setTint(it, android.graphics.Color.WHITE)
                        val iconMargin = (itemView.height - it.intrinsicHeight) / 2
                        val iconTop = itemView.top + (itemView.height - it.intrinsicHeight) / 2
                        val iconBottom = iconTop + it.intrinsicHeight
                        val iconLeft = itemView.right - iconMargin - it.intrinsicWidth
                        val iconRight = itemView.right - iconMargin
                        it.setBounds(iconLeft, iconTop, iconRight, iconBottom)
                        it.draw(c)
                    }
                }
                super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
            }
        }
        val itemTouchHelper = ItemTouchHelper(swipeHandler)
        itemTouchHelper.attachToRecyclerView(rvFriendsList)
    }

    private fun deleteFriendFromDatabase(friend: FriendData, position: Int) {
        val myEmail = auth.currentUser?.email ?: return
        db.collection(myEmail).document("friends")
            .update("list", FieldValue.arrayRemove(friend.email))
            .addOnSuccessListener {
                db.collection(friend.email).document("friends")
                    .update("list", FieldValue.arrayRemove(myEmail))
                    .addOnSuccessListener {
                        Toast.makeText(this, "已解除與 @${friend.name} 的好友關係", Toast.LENGTH_SHORT).show()
                        friendsList.removeAt(position)
                        friendsAdapter.notifyItemRemoved(position)
                    }
            }
    }

    private fun listenForFriendRequests() {
        val myEmail = auth.currentUser?.email ?: return
        db.collection(myEmail).document("friend_requests").collection("requests")
            .whereEqualTo("status", "pending")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val count = snapshot.size()
                if (count > 0) {
                    btnViewRequests.visibility = View.VISIBLE
                    btnViewRequests.text = "查看好友邀請 ($count)"
                } else {
                    btnViewRequests.visibility = View.GONE
                }
            }
    }

    private fun loadAndShowRequests() {
        val myEmail = auth.currentUser?.email ?: return
        db.collection(myEmail).document("friend_requests").collection("requests")
            .whereEqualTo("status", "pending")
            .get()
            .addOnSuccessListener { snapshot ->
                val requests = snapshot.documents.map { doc ->
                    val sender = doc.getString("senderEmail") ?: doc.id
                    sender
                }
                if (requests.isNotEmpty()) {
                    showRequestsDialog(requests)
                }
            }
    }

    private fun showRequestsDialog(requests: List<String>) {
        val recyclerView = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@Friends)
            setPadding(16, 16, 16, 16)
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("好友邀請 💌")
            .setView(recyclerView)
            .setPositiveButton("關閉", null)
            .show()

        recyclerView.adapter = RequestsAdapter(requests) { senderEmail, isAccepted ->
            handleRequest(senderEmail, isAccepted)
            dialog.dismiss()
        }
    }

    private fun handleRequest(senderEmail: String, isAccepted: Boolean) {
        val myEmail = auth.currentUser?.email ?: return
        val reqRef = db.collection(myEmail).document("friend_requests").collection("requests").document(senderEmail)

        if (isAccepted) {
            db.collection(myEmail).document("friends").set(hashMapOf("list" to FieldValue.arrayUnion(senderEmail)), com.google.firebase.firestore.SetOptions.merge())
            db.collection(senderEmail).document("friends").set(hashMapOf("list" to FieldValue.arrayUnion(myEmail)), com.google.firebase.firestore.SetOptions.merge())
            Toast.makeText(this, "已接受好友邀請！", Toast.LENGTH_SHORT).show()
            loadMyFriendsList()
        } else {
            Toast.makeText(this, "已拒絕邀請", Toast.LENGTH_SHORT).show()
        }
        reqRef.delete()
    }

    private fun loadMyFriendsList() {
        val myEmail = auth.currentUser?.email ?: return
        db.collection(myEmail).document("friends").get()
            .addOnSuccessListener { doc ->
                friendsList.clear()
                if (doc.exists()) {
                    val friendsEmails = doc.get("list") as? List<String> ?: emptyList()
                    if (friendsEmails.isEmpty()) {
                        friendsAdapter.notifyDataSetChanged()
                        return@addOnSuccessListener
                    }
                    var fetchCount = 0
                    for (friendEmail in friendsEmails) {
                        db.collection(friendEmail).document("個人資料").get()
                            .addOnSuccessListener { fDoc ->
                                val name = fDoc.getString("使用者名稱") ?: friendEmail
                                val avatar = fDoc.getString("頭貼圖片") ?: ""
                                friendsList.add(FriendData(friendEmail, name, avatar))
                                fetchCount++
                                if (fetchCount == friendsEmails.size) {
                                    friendsAdapter.notifyDataSetChanged()
                                }
                            }
                    }
                } else {
                    friendsAdapter.notifyDataSetChanged()
                }
            }
    }

    inner class RequestsAdapter(
        private val reqs: List<String>,
        private val onAction: (String, Boolean) -> Unit
    ) : RecyclerView.Adapter<RequestsAdapter.VH>() {
        inner class VH(val layout: LinearLayout, val tvSender: TextView, val btnAccept: Button, val btnDecline: Button) : RecyclerView.ViewHolder(layout)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val ctx = parent.context
            val layout = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(16, 24, 16, 24)
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            val tvSender = TextView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                textSize = 16f
                setTextColor(android.graphics.Color.BLACK)
            }
            val btnAccept = Button(ctx).apply {
                text = "接受"
                setBackgroundColor(android.graphics.Color.parseColor("#745E4D"))
                setTextColor(android.graphics.Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(8, 0, 8, 0) }
            }
            val btnDecline = Button(ctx).apply {
                text = "拒絕"
                setBackgroundColor(android.graphics.Color.parseColor("#EFEFEF"))
                setTextColor(android.graphics.Color.parseColor("#4A3E3D"))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }

            layout.addView(tvSender)
            layout.addView(btnAccept)
            layout.addView(btnDecline)
            return VH(layout, tvSender, btnAccept, btnDecline)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val senderEmail = reqs[position]
            holder.tvSender.text = senderEmail
            holder.btnAccept.setOnClickListener { onAction(senderEmail, true) }
            holder.btnDecline.setOnClickListener { onAction(senderEmail, false) }
        }
        override fun getItemCount() = reqs.size
    }

    inner class FriendsAdapter(private val list: List<FriendData>) : RecyclerView.Adapter<FriendsAdapter.ViewHolder>() {
        inner class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val ivAvatar = v.findViewById<ImageView>(R.id.iv_friend_avatar)
            val tvName = v.findViewById<TextView>(R.id.tv_friend_name)
            val btnChat = v.findViewById<ImageView>(R.id.btn_chat_icon)
        }
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_friend, parent, false)
            return ViewHolder(view)
        }
        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val friend = list[position]
            holder.tvName.text = friend.name
            Glide.with(holder.itemView.context).load(friend.avatar).placeholder(R.drawable.user).into(holder.ivAvatar)

            holder.itemView.setOnClickListener {
                val intent = Intent(this@Friends, tw.edu.pu.csim.s1120336.e_fit.Community.Personal_Page::class.java)
                intent.putExtra("TARGET_EMAIL", friend.email)
                startActivity(intent)
            }

            logger@ holder.btnChat.setOnClickListener {
                val intent = Intent(this@Friends, tw.edu.pu.csim.s1120336.e_fit.Match.ChatRoomActivity::class.java)
                intent.putExtra("FRIEND_EMAIL", friend.email)
                intent.putExtra("FRIEND_NAME", friend.name)
                intent.putExtra("FRIEND_AVATAR", friend.avatar)
                startActivity(intent)
            }
        }
        override fun getItemCount() = list.size
    }
}