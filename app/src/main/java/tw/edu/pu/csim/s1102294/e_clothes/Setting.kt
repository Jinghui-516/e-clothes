package tw.edu.pu.csim.s1120336.e_fit

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

class Setting : AppCompatActivity() {

    private lateinit var btnBack: ImageView
    private lateinit var layoutChangePassword: LinearLayout
    private lateinit var layoutLogout: LinearLayout
    private lateinit var layoutDeleteAccount: LinearLayout

    // 🌟 開關元件
    private lateinit var switchNotification: SwitchCompat
    private lateinit var switchPrivate: SwitchCompat // 改為私人帳號開關

    private lateinit var dialogDeleteOverlay: FrameLayout
    private lateinit var btnCancelDelete: TextView
    private lateinit var btnConfirmDelete: TextView

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setting)

        btnBack = findViewById(R.id.btn_back)
        layoutChangePassword = findViewById(R.id.layout_change_password)
        layoutLogout = findViewById(R.id.layout_logout)
        layoutDeleteAccount = findViewById(R.id.layout_delete_account)

        switchNotification = findViewById(R.id.switch_notification)
        switchPrivate = findViewById(R.id.switch_private)

        dialogDeleteOverlay = findViewById(R.id.dialog_delete_overlay)
        btnCancelDelete = findViewById(R.id.btn_cancel_delete)
        btnConfirmDelete = findViewById(R.id.btn_confirm_delete)

        // 讀取設定
        loadUserSettings()

        btnBack.setOnClickListener { finish() }

        layoutChangePassword.setOnClickListener {
            startActivity(Intent(this, change_password::class.java))
        }

        layoutLogout.setOnClickListener {
            auth.signOut()
            Toast.makeText(this, "已登出 e-fit 帳號", Toast.LENGTH_SHORT).show()
            val intent = Intent(this, login::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
        }

        layoutDeleteAccount.setOnClickListener { dialogDeleteOverlay.visibility = View.VISIBLE }
        btnCancelDelete.setOnClickListener { dialogDeleteOverlay.visibility = View.GONE }
        btnConfirmDelete.setOnClickListener { deleteUserAccountAndPosts() }

        // 🌟 監聽「私人帳號」開關切換
        switchPrivate.setOnCheckedChangeListener { _, isChecked ->
            val msg = if (isChecked) "已切換為私人帳號，加好友需要經過同意" else "已切換為公開帳號，任何人皆可加好友"
            updateUserSetting("isPrivate", isChecked, msg)
        }

        switchNotification.setOnCheckedChangeListener { _, isChecked ->
            updateUserSetting("notificationsEnabled", isChecked, "已更新推播通知設定")
        }
    }

    // 🌟 從正確的路徑讀取：集合(email) -> 文件("個人資料")
    private fun loadUserSettings() {
        val email = auth.currentUser?.email ?: return

        db.collection(email).document("個人資料").get()
            .addOnSuccessListener { document ->
                if (document.exists()) {
                    // 如果沒有設定過，預設為 false (公開)
                    val isPrivate = document.getBoolean("isPrivate") ?: false
                    val isNotificationEnabled = document.getBoolean("notificationsEnabled") ?: true

                    switchPrivate.isChecked = isPrivate
                    switchNotification.isChecked = isNotificationEnabled
                }
            }
    }

    // 🌟 更新設定：使用 SetOptions.merge() 確保不會洗掉原本的暱稱或大頭貼
    private fun updateUserSetting(field: String, value: Boolean, successMessage: String) {
        val email = auth.currentUser?.email ?: return
        val data = hashMapOf<String, Any>(field to value)

        db.collection(email).document("個人資料")
            .set(data, SetOptions.merge())
            .addOnSuccessListener {
                Toast.makeText(this, successMessage, Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener {
                Toast.makeText(this, "設定儲存失敗，請檢查網路", Toast.LENGTH_SHORT).show()
            }
    }

    private fun deleteUserAccountAndPosts() {
        val user = auth.currentUser
        val email = user?.email

        if (user != null && email != null) {
            btnConfirmDelete.text = "資料清除中..."
            btnConfirmDelete.isEnabled = false

            db.collection("AllPosts").whereEqualTo("userEmail", email).get()
                .addOnSuccessListener { documents ->
                    for (document in documents) {
                        db.collection("AllPosts").document(document.id).delete()
                    }

                    user.delete().addOnCompleteListener { task ->
                        if (task.isSuccessful) {
                            Toast.makeText(this, "帳號與相關貼文已成功刪除", Toast.LENGTH_SHORT).show()
                            val intent = Intent(this, login::class.java)
                            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                            startActivity(intent)
                            finish()
                        } else {
                            Toast.makeText(this, "刪除失敗，請重新登入後再試", Toast.LENGTH_LONG).show()
                            dialogDeleteOverlay.visibility = View.GONE
                            btnConfirmDelete.text = "確定刪除"
                            btnConfirmDelete.isEnabled = true
                        }
                    }
                }
                .addOnFailureListener {
                    Toast.makeText(this, "清除貼文時發生錯誤，請稍後再試", Toast.LENGTH_SHORT).show()
                    dialogDeleteOverlay.visibility = View.GONE
                    btnConfirmDelete.text = "確定刪除"
                    btnConfirmDelete.isEnabled = true
                }
        } else {
            Toast.makeText(this, "無法取得使用者資訊，請重新登入", Toast.LENGTH_SHORT).show()
        }
    }
}