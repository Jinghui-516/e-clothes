package tw.edu.pu.csim.s1120336.e_fit

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.app.ActivityCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import tw.edu.pu.csim.s1120336.e_fit.Community.Personal_Page
import tw.edu.pu.csim.s1120336.e_fit.Match.Match
import tw.edu.pu.csim.s1120336.e_fit.Match.Match_home
import tw.edu.pu.csim.s1120336.e_fit.Match.Rank
import tw.edu.pu.csim.s1120336.e_fit.clothes.Wardrobe
import tw.edu.pu.csim.s1120336.e_fit.weather.RetrofitClient
import tw.edu.pu.csim.s1120336.e_fit.weather.WeatherResponse
import tw.edu.pu.csim.s1120336.e_fit.weather.WeatherService
import tw.edu.pu.csim.s1120336.e_fit.weather.Time
import java.text.SimpleDateFormat
import java.util.*

class home : AppCompatActivity() {

    class MatchAdapter(private var matchList: List<Match>) : RecyclerView.Adapter<MatchAdapter.MatchViewHolder>() {

        inner class MatchViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val matchNameTextView: TextView = itemView.findViewById(R.id.match_name)
            private val weatherCategoryTextView: TextView = itemView.findViewById(R.id.weather_category)
            private val hatImageView: ImageView = itemView.findViewById(R.id.hat_image)
            private val clothesImageView: ImageView = itemView.findViewById(R.id.clothes_image)
            private val pantsImageView: ImageView = itemView.findViewById(R.id.pants_image)
            private val shoesImageView: ImageView = itemView.findViewById(R.id.shoes_image)

            fun bind(match: Match) {
                matchNameTextView.text = match.搭配名稱
                weatherCategoryTextView.text = match.天氣種類

                Glide.with(itemView.context).load(match.帽子圖片網址).into(hatImageView)
                Glide.with(itemView.context).load(match.上衣圖片網址).into(clothesImageView)
                Glide.with(itemView.context).load(match.褲子圖片網址).into(pantsImageView)
                Glide.with(itemView.context).load(match.鞋子圖片網址).into(shoesImageView)
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MatchViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.match_item, parent, false)
            return MatchViewHolder(view)
        }

        override fun onBindViewHolder(holder: MatchViewHolder, position: Int) {
            holder.bind(matchList[position])
        }

        override fun getItemCount(): Int = matchList.size

        fun updateMatches(newMatches: List<Match>) {
            matchList = newMatches
            notifyDataSetChanged()
        }
    }

    lateinit var profile: ImageView
    lateinit var bottomNavigationView: BottomNavigationView

    private lateinit var weatherService: WeatherService
    private lateinit var fusedLocationClient: FusedLocationProviderClient

    // 卡片上方元件
    private lateinit var layoutWeatherBg: ConstraintLayout
    private lateinit var locationTextView: TextView
    private lateinit var tvCurrentTemp: TextView
    private lateinit var ivMainWeather: ImageView
    private lateinit var tvRainChance: TextView
    private lateinit var tvUvIndex: TextView

    // 🌟 穿搭提示元件
    private lateinit var tvOutfitSuggestion: TextView

    // 卡片下方 4 個時段預報元件
    private lateinit var todayMorningTime: TextView
    private lateinit var todayMorningWeather: ImageView
    private lateinit var todayMorningTemperature: TextView
    private lateinit var todayNightTime: TextView
    private lateinit var todayNightWeather: ImageView
    private lateinit var todayNightTemperature: TextView
    private lateinit var tomorrowMorningTime: TextView
    private lateinit var tomorrowMorningWeather: ImageView
    private lateinit var tomorrowMorningTemperature: TextView
    private lateinit var tomorrowNightTime: TextView
    private lateinit var tomorrowNightWeather: ImageView
    private lateinit var tomorrowNightTemperature: TextView

    private val matchList = mutableListOf<Match>()
    private lateinit var matchRecyclerView: RecyclerView
    private lateinit var matchAdapter: MatchAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        profile = findViewById(R.id.profile)
        profile.setOnClickListener {
            startActivity(Intent(this, Personal_Page::class.java))
        }

        bottomNavigationView = findViewById(R.id.bottom_navigation)
        bottomNavigationView.selectedItemId = R.id.nav_weather
        bottomNavigationView.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_weather -> true
                R.id.nav_wardrobe -> {
                    startActivity(Intent(this, Wardrobe::class.java))
                    overridePendingTransition(0, 0)
                    finish()
                    true
                }
                R.id.nav_community -> {
                    startActivity(Intent(this, Match_home::class.java))
                    overridePendingTransition(0, 0)
                    finish()
                    true
                }
                R.id.nav_rank -> {
                    startActivity(Intent(this, Rank::class.java))
                    overridePendingTransition(0, 0)
                    finish()
                    true
                }
                R.id.nav_profile -> {
                    startActivity(Intent(this, Personal_Page::class.java))
                    overridePendingTransition(0, 0)
                    finish()
                    true
                }
                else -> false
            }
        }

        layoutWeatherBg = findViewById(R.id.layout_weather_bg)
        locationTextView = findViewById(R.id.tv_city)
        tvCurrentTemp = findViewById(R.id.tv_current_temp)
        ivMainWeather = findViewById(R.id.iv_main_weather)
        tvRainChance = findViewById(R.id.tv_rain_chance)
        tvUvIndex = findViewById(R.id.tv_uv_index)

        // 🌟 綁定穿搭提示元件
        tvOutfitSuggestion = findViewById(R.id.tv_outfit_suggestion)

        todayMorningTime = findViewById(R.id.today_morning_time)
        todayMorningWeather = findViewById(R.id.today_morning_weather)
        todayMorningTemperature = findViewById(R.id.today_morning_temperature)

        todayNightTime = findViewById(R.id.today_night_time)
        todayNightWeather = findViewById(R.id.today_night_weather)
        todayNightTemperature = findViewById(R.id.today_night_temperature)

        tomorrowMorningTime = findViewById(R.id.tomorrow_morning_time)
        tomorrowMorningWeather = findViewById(R.id.tomorrow_morning_weather)
        tomorrowMorningTemperature = findViewById(R.id.tomorrow_morning_temperature)

        tomorrowNightTime = findViewById(R.id.tomorrow_night_time)
        tomorrowNightWeather = findViewById(R.id.tomorrow_night_weather)
        tomorrowNightTemperature = findViewById(R.id.tomorrow_night_temperature)

        weatherService = RetrofitClient.service
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 1)
            return
        }

        val taiwanCities = mapOf(
            "台北市" to "臺北市", "新北市" to "新北市", "桃園市" to "桃園市", "台中市" to "臺中市",
            "台南市" to "臺南市", "高雄市" to "高雄市", "基隆市" to "基隆市", "新竹市" to "新竹市", "嘉義市" to "嘉義市"
        )

        fusedLocationClient.lastLocation.addOnSuccessListener { location: Location? ->
            if (location != null) {
                try {
                    val geocoder = Geocoder(this, Locale.getDefault())
                    val addresses = geocoder.getFromLocation(location.latitude, location.longitude, 1)
                    if (addresses?.isNotEmpty() == true) {
                        val city = addresses[0].adminArea
                        val cityChinese = taiwanCities[city] ?: city
                        locationTextView.text = cityChinese ?: "臺北市"
                        getWeather(cityChinese ?: "臺北市")
                    } else {
                        locationTextView.text = "臺北市"
                        getWeather("臺北市")
                    }
                } catch (e: Exception) {
                    locationTextView.text = "臺北市"
                    getWeather("臺北市")
                }
            } else {
                locationTextView.text = "臺北市"
                getWeather("臺北市")
            }
        }

        matchRecyclerView = findViewById(R.id.match_recycler_view)
        matchRecyclerView.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        matchAdapter = MatchAdapter(emptyList())
        matchRecyclerView.adapter = matchAdapter

        fetchMatchDataFromFirestore()
    }

    private fun fetchMatchDataFromFirestore() {
        val currentUser = FirebaseAuth.getInstance().currentUser
        if (currentUser != null) {
            val db = FirebaseFirestore.getInstance()
            db.collection(currentUser.email!!).get().addOnSuccessListener { documents ->
                if (!documents.isEmpty) {
                    for (document in documents) {
                        val match = document.toObject(Match::class.java)
                        if (match.isValid()) {
                            matchList.add(match)
                        }
                    }
                    runOnUiThread { matchAdapter.updateMatches(matchList) }
                }
            }
        }
    }

    private fun getWeather(locationCity: String) {
        val authorization = "CWA-A017743C-C744-4C39-9D6B-4CA2D7E6E086"
        weatherService.getWeatherApi(authorization, locationCity)
            .enqueue(object : Callback<WeatherResponse> {
                override fun onResponse(call: Call<WeatherResponse>, response: Response<WeatherResponse>) {
                    if (!response.isSuccessful) return

                    val weatherResponse = response.body()
                    weatherResponse?.records?.location?.firstOrNull { it.locationName == locationCity }?.let { location ->

                        val forecastWx = mutableMapOf<Int, String>()
                        val forecastT = mutableMapOf<Int, String>()

                        // 🌟 宣告變數，用來傳遞給穿搭建議邏輯
                        var currentCondition = ""
                        var currentTemp = 25
                        var currentPop = 0

                        location.weatherElement.forEach { element ->
                            val times = element.time
                            when (element.elementName) {
                                "Wx" -> {
                                    times.firstOrNull()?.let {
                                        currentCondition = it.parameter.parameterName
                                        setWeatherImage(ivMainWeather, currentCondition)
                                        updateWeatherBackground(currentCondition)
                                    }
                                    extractForecast(times, forecastWx)
                                }
                                "MaxT", "MinT" -> {
                                    times.firstOrNull()?.let {
                                        currentTemp = it.parameter.parameterName.toIntOrNull() ?: 25
                                        tvCurrentTemp.text = "${currentTemp}°C"
                                    }
                                    if (forecastT.isEmpty()) {
                                        extractForecast(times, forecastT)
                                    }
                                }
                                "PoP", "PoP12h" -> {
                                    times.firstOrNull()?.let {
                                        currentPop = it.parameter.parameterName.toIntOrNull() ?: 0
                                        tvRainChance.text = "${currentPop}%"
                                    }
                                }
                                "UVI" -> {
                                    times.firstOrNull()?.let {
                                        tvUvIndex.text = getUviDescription(it.parameter.parameterName)
                                    }
                                }
                            }
                        }

                        applyForecastUI(forecastWx, forecastT)

                        // 🌟 解析完畢後，執行穿搭推薦邏輯
                        updateOutfitSuggestion(currentTemp, currentPop, currentCondition)
                    }
                }
                override fun onFailure(call: Call<WeatherResponse>, t: Throwable) {}
            })
    }

    // 🌟 智慧穿搭推薦邏輯
    private fun updateOutfitSuggestion(temp: Int, pop: Int, condition: String) {
        var suggestion = "💡 穿搭小撇步：\n"

        // 溫度判斷
        suggestion += when {
            temp <= 15 -> "天氣寒冷，建議穿著厚外套、毛衣，並搭配圍巾保暖。"
            temp in 16..20 -> "天氣微涼，建議洋蔥式穿搭，帶件防風外套或薄長袖。"
            temp in 21..26 -> "氣溫舒適，適合穿長袖 T恤或薄衫，早晚微涼可備薄外套。"
            else -> "天氣偏熱，建議穿著透氣排汗的短袖，並多補充水分。"
        }

        // 降雨與防曬判斷
        if (pop >= 30 || condition.contains("雨")) {
            suggestion += "\n☔ 降雨機率較高，出門記得帶把傘，建議穿著防水鞋款喔！"
        } else if (condition.contains("晴") && temp > 25) {
            suggestion += "\n🕶️ 陽光強烈，出門別忘了準備帽子或防曬外套！"
        }

        tvOutfitSuggestion.text = suggestion
    }

    private fun extractForecast(times: List<Time>, targetMap: MutableMap<Int, String>) {
        for (i in times.indices) {
            targetMap[i + 1] = times[i].parameter.parameterName
        }
    }

    private fun applyForecastUI(forecastWx: Map<Int, String>, forecastT: Map<Int, String>) {
        todayMorningTemperature.text = forecastT[1]?.let { "$it°C" } ?: "--°C"
        forecastWx[1]?.let { setWeatherImage(todayMorningWeather, it) }

        todayNightTemperature.text = forecastT[2]?.let { "$it°C" } ?: "--°C"
        forecastWx[2]?.let { setWeatherImage(todayNightWeather, it) }

        tomorrowMorningTemperature.text = forecastT[3]?.let { "$it°C" } ?: "--°C"
        forecastWx[3]?.let { setWeatherImage(tomorrowMorningWeather, it) }

        tomorrowNightTemperature.text = forecastT[4]?.let { "$it°C" } ?: "--°C"
        forecastWx[4]?.let { setWeatherImage(tomorrowNightWeather, it) }
    }

    private fun updateWeatherBackground(condition: String) {
        if (condition.contains("晴")) {
            layoutWeatherBg.setBackgroundResource(R.drawable.bg_weather_sunny)
        } else {
            layoutWeatherBg.setBackgroundResource(R.drawable.bg_weather_cloudy)
        }
    }

    private fun getUviDescription(uviStr: String): String {
        val uvi = uviStr.toIntOrNull() ?: 0
        return when {
            uvi in 0..2 -> "低量級"
            uvi in 3..5 -> "中量級"
            uvi in 6..7 -> "高量級"
            uvi in 8..10 -> "過量級"
            else -> "危險級"
        }
    }

    private fun setWeatherImage(imageView: ImageView, weatherCondition: String) {
        if (weatherCondition.contains("晴")) {
            imageView.setImageResource(R.drawable.sunny)
        } else if (weatherCondition.contains("雨")) {
            imageView.setImageResource(R.drawable.raining)
        } else {
            imageView.setImageResource(R.drawable.cloudy)
        }
    }
}