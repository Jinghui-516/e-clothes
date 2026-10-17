package tw.edu.pu.csim.s1120336.e_fit.Match

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import tw.edu.pu.csim.s1120336.e_fit.R

class Edit_Label : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private val selectedStyles = mutableListOf<String>()

    lateinit var finish: ImageView
    lateinit var previous: ImageView

    // 宣告所有風格按鈕
    lateinit var btnHandsome: Button
    lateinit var btnCute: Button
    lateinit var btnDaily: Button
    lateinit var btnEasy: Button
    lateinit var btnKorean: Button
    lateinit var btnJapanese: Button
    lateinit var btnStreet: Button
    lateinit var btnSport: Button
    lateinit var btnVintage: Button
    lateinit var btnSweet: Button
    lateinit var btnSimple: Button
    lateinit var btnElegant: Button
    lateinit var btnY2k: Button
    lateinit var btnFormal: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_edit_label)

        val currentUser = auth.currentUser
        if (currentUser == null) {
            Toast.makeText(this, "用戶未登入，請先登入", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        // 1. 綁定按鈕元件
        btnHandsome = findViewById(R.id.handsome)
        btnCute = findViewById(R.id.cute)
        btnDaily = findViewById(R.id.daily)
        btnEasy = findViewById(R.id.easy)
        btnKorean = findViewById(R.id.korean)
        btnJapanese = findViewById(R.id.japanese)
        btnStreet = findViewById(R.id.street)
        btnSport = findViewById(R.id.sport)
        btnVintage = findViewById(R.id.vintage)
        btnSweet = findViewById(R.id.sweet)
        btnSimple = findViewById(R.id.simple)
        btnElegant = findViewById(R.id.elegant)
        btnY2k = findViewById(R.id.y2k)
        btnFormal = findViewById(R.id.formal)
        finish = findViewById(R.id.finish)
        previous = findViewById(R.id.previous)

        // 2. 撈取雲端已有標籤並點亮
        loadExistingStyles()

        // 3. 設定按鈕切換邏輯 (🌟 已經加入最多 5 個的限制)
        setupStyleButton(btnHandsome, "#帥氣")
        setupStyleButton(btnCute, "#可愛")
        setupStyleButton(btnDaily, "#日常")
        setupStyleButton(btnEasy, "#休閒")
        setupStyleButton(btnKorean, "#韓系")
        setupStyleButton(btnJapanese, "#日系")
        setupStyleButton(btnStreet, "#街頭")
        setupStyleButton(btnSport, "#運動")
        setupStyleButton(btnVintage, "#復古")
        setupStyleButton(btnSweet, "#甜美")
        setupStyleButton(btnSimple, "#簡約")
        setupStyleButton(btnElegant, "#氣質")
        setupStyleButton(btnY2k, "#Y2K")
        setupStyleButton(btnFormal, "#正式")

        previous.setOnClickListener { finish() }
        finish.setOnClickListener { saveStylesToFirebase() }
    }

    // 🌟 加入了數量限制的核心邏輯
    private fun setupStyleButton(button: Button, styleName: String) {
        button.setOnClickListener {
            if (selectedStyles.contains(styleName)) {
                // 取消選取
                selectedStyles.remove(styleName)
                button.setBackgroundColor(Color.parseColor("#EFEFEF"))
                button.setTextColor(Color.parseColor("#4A3E3D"))
            } else {
                // 檢查是否已經選滿 5 個
                if (selectedStyles.size >= 5) {
                    Toast.makeText(this, "最多只能選擇 5 個風格標籤喔！", Toast.LENGTH_SHORT).show()
                } else {
                    // 還沒滿 5 個，允許新增
                    selectedStyles.add(styleName)
                    button.setBackgroundColor(Color.parseColor("#745E4D"))
                    button.setTextColor(Color.WHITE)
                }
            }
        }
    }

    private fun loadExistingStyles() {
        val email = auth.currentUser?.email ?: return
        db.collection(email).document("profile").get().addOnSuccessListener { document ->
            if (document != null && document.exists()) {
                val savedStyles = document.get("myStyles") as? List<*>
                savedStyles?.forEach {
                    val style = it.toString()
                    selectedStyles.add(style)
                    matchButtonUI(style)
                }
            }
        }
    }

    private fun matchButtonUI(style: String) {
        when (style) {
            "#帥氣" -> setButtonSelectedVisual(btnHandsome)
            "#可愛" -> setButtonSelectedVisual(btnCute)
            "#日常" -> setButtonSelectedVisual(btnDaily)
            "#休閒" -> setButtonSelectedVisual(btnEasy)
            "#韓系" -> setButtonSelectedVisual(btnKorean)
            "#日系" -> setButtonSelectedVisual(btnJapanese)
            "#街頭" -> setButtonSelectedVisual(btnStreet)
            "#運動" -> setButtonSelectedVisual(btnSport)
            "#復古" -> setButtonSelectedVisual(btnVintage)
            "#甜美" -> setButtonSelectedVisual(btnSweet)
            "#簡約" -> setButtonSelectedVisual(btnSimple)
            "#氣質" -> setButtonSelectedVisual(btnElegant)
            "#Y2K" -> setButtonSelectedVisual(btnY2k)
            "#正式" -> setButtonSelectedVisual(btnFormal)
        }
    }

    private fun setButtonSelectedVisual(button: Button) {
        button.setBackgroundColor(Color.parseColor("#745E4D"))
        button.setTextColor(Color.WHITE)
    }

    private fun saveStylesToFirebase() {
        val email = auth.currentUser?.email ?: return
        val data = hashMapOf("myStyles" to selectedStyles)

        Toast.makeText(this, "正在儲存風格標籤...", Toast.LENGTH_SHORT).show()

        db.collection(email).document("profile")
            .set(data, com.google.firebase.firestore.SetOptions.merge())
            .addOnSuccessListener {
                Toast.makeText(this, "風格標籤設定成功！", Toast.LENGTH_SHORT).show()
                finish()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "儲存失敗，請重試", Toast.LENGTH_SHORT).show()
                Log.e("Edit_Label", "儲存風格失敗: ${e.message}")
            }
    }
}