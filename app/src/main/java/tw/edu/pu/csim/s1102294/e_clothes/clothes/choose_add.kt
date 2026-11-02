package tw.edu.pu.csim.s1120336.e_fit.clothes

import android.app.Dialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// 🌟 引入 TensorFlow Lite 影像處理套件與妳專屬的模型
import org.tensorflow.lite.support.image.TensorImage
import tw.edu.pu.csim.s1120336.e_fit.ml.ModelUnquant
import org.tensorflow.lite.DataType
import org.tensorflow.lite.support.tensorbuffer.TensorBuffer
import java.nio.ByteBuffer
import java.nio.ByteOrder

import tw.edu.pu.csim.s1120336.e_fit.Community.Personal_Page
import tw.edu.pu.csim.s1120336.e_fit.Match.Match_home
import tw.edu.pu.csim.s1120336.e_fit.Match.Rank
import tw.edu.pu.csim.s1120336.e_fit.R
import tw.edu.pu.csim.s1120336.e_fit.home

class choose_add : AppCompatActivity() {

    private lateinit var spinnerCategory: Spinner
    private lateinit var spinnerColor: Spinner
    private lateinit var layoutAnalysis: LinearLayout
    private lateinit var ivPreview: ImageView
    private lateinit var btnNextStep: Button
    lateinit var bottomNavigationView: BottomNavigationView

    private var selectedPortfolioUrl: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_choose_add)

        // 隱藏頂部預設的 ActionBar (如果妳需要的話)
        supportActionBar?.hide()

        spinnerCategory = findViewById(R.id.spinner_category)
        spinnerColor = findViewById(R.id.spinner_color)
        layoutAnalysis = findViewById(R.id.layout_analysis)
        ivPreview = findViewById(R.id.iv_preview)
        btnNextStep = findViewById(R.id.btn_next_step)

        bottomNavigationView = findViewById(R.id.bottom_navigation)
        bottomNavigationView.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_weather -> { startActivity(Intent(this, home::class.java)); finish(); true }
                R.id.nav_wardrobe -> { startActivity(Intent(this, Wardrobe::class.java)); finish(); true }
                R.id.nav_community -> { startActivity(Intent(this, Match_home::class.java)); finish(); true }
                R.id.nav_rank -> { startActivity(Intent(this, Rank::class.java)); finish(); true }
                R.id.nav_profile -> { startActivity(Intent(this, Personal_Page::class.java)); finish(); true }
                else -> false
            }
        }

        findViewById<Button>(R.id.photo_btn).setOnClickListener {
            showPortfolioDialog()
        }

        btnNextStep.setOnClickListener {
            val category = spinnerCategory.selectedItem.toString()
            val color = spinnerColor.selectedItem.toString()

            if (category == "請選擇種類" || color == "請選擇顏色") {
                Toast.makeText(this, "請確認服裝種類與顏色唷！", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val weatherAttr = if (category == "鞋子" || category == "帽子") "四季通用" else "一般"

            val intent = Intent(this, New_clothes::class.java).apply {
                putExtra("portfolioImageUrl", selectedPortfolioUrl)
                putExtra("category", category)
                putExtra("color", color)
                putExtra("weather", weatherAttr)
            }
            startActivity(intent)
            finish()
        }
    }

    private fun showPortfolioDialog() {
        val email = FirebaseAuth.getInstance().currentUser?.email ?: return
        val dialog = Dialog(this)

        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 50, 40, 50)
            setBackgroundColor(Color.parseColor("#EBE6E2"))
        }

        val titleTv = TextView(this).apply {
            text = "請選擇去背作品集照片"
            textSize = 18f
            setTextColor(Color.parseColor("#5D4037"))
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 30)
        }
        rootLayout.addView(titleTv)

        val recyclerView = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@choose_add, 3)
        }
        rootLayout.addView(recyclerView)
        dialog.setContentView(rootLayout)
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        FirebaseFirestore.getInstance().collection(email).document("去背相簿").collection("images")
            .get()
            .addOnSuccessListener { documents ->
                val urls = mutableListOf<String>()
                for (doc in documents) {
                    doc.getString("imageUrl")?.let { urls.add(it) }
                }

                if (urls.isEmpty()) {
                    Toast.makeText(this, "作品集裡目前沒有照片唷！", Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                    return@addOnSuccessListener
                }

                recyclerView.adapter = DialogAlbumAdapter(urls) { selectedUrl ->
                    dialog.dismiss()
                    Toast.makeText(this, "🧠 專屬 AI 模型辨識中...", Toast.LENGTH_SHORT).show()
                    loadAndAnalyzeImage(selectedUrl)
                }
                dialog.show()
            }
    }

    private fun loadAndAnalyzeImage(url: String) {
        lifecycleScope.launch {
            try {
                val bitmap = withContext(Dispatchers.IO) {
                    Glide.with(this@choose_add).asBitmap().load(url).submit().get()
                }
                ivPreview.setImageBitmap(bitmap)
                selectedPortfolioUrl = url
                layoutAnalysis.visibility = View.VISIBLE

                // 顏色辨識保持不變
                val colorName = extractDominantColor(bitmap)

                // 🌟 呼叫自定義的 TFLite 模型進行精準辨識
                runTFLiteModel(bitmap, colorName)

            } catch (e: Exception) {
                Toast.makeText(this@choose_add, "圖片載入失敗，請重試", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun extractDominantColor(bitmap: Bitmap): String {
        var rSum = 0L; var gSum = 0L; var bSum = 0L; var pixelCount = 0
        for (x in 0 until bitmap.width step 5) {
            for (y in 0 until bitmap.height step 5) {
                val pixel = bitmap.getPixel(x, y)
                if (Color.alpha(pixel) > 128) {
                    rSum += Color.red(pixel); gSum += Color.green(pixel); bSum += Color.blue(pixel)
                    pixelCount++
                }
            }
        }
        if (pixelCount == 0) return "其他"
        val avgR = (rSum / pixelCount).toInt(); val avgG = (gSum / pixelCount).toInt(); val avgB = (bSum / pixelCount).toInt()
        val hsv = FloatArray(3); Color.RGBToHSV(avgR, avgG, avgB, hsv)

        val h = hsv[0]; val s = hsv[1]; val v = hsv[2]
        if (v < 0.18f) return "黑色"
        if (v > 0.85f && s < 0.15f) return "白色"
        if (s < 0.25f && v in 0.18f..0.85f) return "灰色"

        return when (h) {
            in 0f..15f, in 345f..360f -> "紅色"
            in 15f..45f -> if (v < 0.6f || s < 0.6f) "大地色系" else "橘色"
            in 45f..75f -> "黃色"
            in 75f..165f -> "綠色"
            in 165f..265f -> "藍色"
            in 265f..315f -> "紫色"
            in 315f..345f -> "粉色"
            else -> "其他"
        }
    }

    // 🌟 專屬模型辨識核心邏輯 (TensorBuffer 底層處理版)
    private fun runTFLiteModel(bitmap: Bitmap, colorName: String) {
        try {
            // 縮放至 224x224
            val resizedBitmap = Bitmap.createScaledBitmap(bitmap, 224, 224, true)
            val model = ModelUnquant.newInstance(this)

            // 1. 準備輸入緩衝區
            val inputFeature0 = TensorBuffer.createFixedSize(intArrayOf(1, 224, 224, 3), DataType.FLOAT32)
            val byteBuffer = ByteBuffer.allocateDirect(4 * 224 * 224 * 3)
            byteBuffer.order(ByteOrder.nativeOrder())

            // 2. 將圖片轉換為浮點陣列
            val intValues = IntArray(224 * 224)
            resizedBitmap.getPixels(intValues, 0, 224, 0, 0, 224, 224)
            var pixel = 0
            for (i in 0 until 224) {
                for (j in 0 until 224) {
                    val valInt = intValues[pixel++]
                    // Teachable Machine 浮點模型專用的圖片常態化公式
                    byteBuffer.putFloat(((valInt shr 16 and 0xFF) - 127.5f) / 127.5f)
                    byteBuffer.putFloat(((valInt shr 8 and 0xFF) - 127.5f) / 127.5f)
                    byteBuffer.putFloat(((valInt and 0xFF) - 127.5f) / 127.5f)
                }
            }
            inputFeature0.loadBuffer(byteBuffer)

            // 3. 執行推論
            val outputs = model.process(inputFeature0)
            val outputFeature0 = outputs.getOutputFeature0AsTensorBuffer()
            val confidences = outputFeature0.floatArray

            // 4. ⚠️ 非常重要：這裡的順序必須和妳在 Teachable Machine 上「由上往下」的類別順序一模一樣！
            val labels = arrayOf("上衣", "褲子", "裙子", "洋裝", "外套", "鞋子", "帽子")

            // 找出信心分數最高的分類
            var maxPos = 0
            var maxConfidence = 0f
            for (i in confidences.indices) {
                if (confidences[i] > maxConfidence) {
                    maxConfidence = confidences[i]
                    maxPos = i
                }
            }

            // 門檻設為 0.4 (40%)，沒超過或出錯就預設為上衣
            val aiCategory = if (maxConfidence > 0.4f && maxPos < labels.size) {
                labels[maxPos]
            } else {
                "上衣"
            }

            Log.d("TFLite_AI", "自定義模型判定: $aiCategory (最高分數: $maxConfidence)")

            // 更新介面
            setSpinnerSelection(spinnerColor, colorName)
            setSpinnerSelection(spinnerCategory, aiCategory)
            Toast.makeText(this@choose_add, "專屬 AI 辨識完成！", Toast.LENGTH_SHORT).show()

            model.close()
        } catch (e: Exception) {
            Log.e("TFLite_AI", "模型執行失敗: ${e.message}")
            setSpinnerSelection(spinnerColor, colorName)
            Toast.makeText(this@choose_add, "辨識發生錯誤，請手動選擇", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setSpinnerSelection(spinner: Spinner, targetName: String) {
        var found = false
        for (i in 0 until spinner.count) {
            val item = spinner.getItemAtPosition(i).toString()
            if (item == targetName || item.contains(targetName)) {
                spinner.setSelection(i)
                found = true
                break
            }
        }
        if (!found) Log.d("AI_Match", "下拉選單找不到對應選項：$targetName")
    }

    inner class DialogAlbumAdapter(
        private val urls: List<String>,
        private val onSelected: (String) -> Unit
    ) : RecyclerView.Adapter<DialogAlbumAdapter.ViewHolder>() {

        inner class ViewHolder(val iv: ImageView) : RecyclerView.ViewHolder(iv)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val size = (100 * parent.context.resources.displayMetrics.density).toInt()
            val imageView = ImageView(parent.context).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, size)
                scaleType = ImageView.ScaleType.CENTER_CROP
                setPadding(8, 8, 8, 8)
                setBackgroundColor(Color.parseColor("#D1CFCF"))
            }
            return ViewHolder(imageView)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val url = urls[position]
            Glide.with(holder.itemView.context).load(url).into(holder.iv)
            holder.iv.setOnClickListener { onSelected(url) }
        }
        override fun getItemCount() = urls.size
    }
}