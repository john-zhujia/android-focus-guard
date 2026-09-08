package com.focusguard

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.bumptech.glide.Glide
import com.focusguard.AppWatcherService.Companion.EXTRA_DURATION_MINUTES
import com.focusguard.AppWatcherService.Companion.EXTRA_PURPOSE
import com.focusguard.AppWatcherService.Companion.EXTRA_TARGET_PACKAGE
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView

class IntentDialogActivity : AppCompatActivity() {

    private val prefs: SharedPreferences by lazy {
        getSharedPreferences("focusguard_prefs", MODE_PRIVATE)
    }

    private var selectedPurpose: String? = null
    private var selectedMinutes: Int = 0
    private var targetPackage: String = ""

    // Views
    private lateinit var ivBackground: ImageView
    private lateinit var ivTopIcon: ImageView
    private lateinit var ivResearchIcon: ImageView
    private lateinit var ivRelaxIcon: ImageView
    private lateinit var ivMood: ImageView
    private lateinit var tvMoodLabel: TextView
    private lateinit var tvMoodSub: TextView
    private lateinit var tvMoodEmoji: TextView
    private lateinit var moodBar: View
    private lateinit var tvAppName: TextView
    private lateinit var tvQuestion: TextView
    private lateinit var btnResearch: MaterialCardView
    private lateinit var btnRelax: MaterialCardView
    private lateinit var tvResearchLabel: TextView
    private lateinit var tvRelaxLabel: TextView
    private lateinit var timeContainer: View
    private lateinit var timeButtons: List<MaterialButton>
    private lateinit var btnStart: MaterialButton
    private lateinit var btnCancel: MaterialButton
    private lateinit var tvSelectedTime: TextView
    private lateinit var timeWheelPicker: TimeWheelPicker

    // 情绪数据
    data class MoodData(val maxMin: Int, val rawRes: Int, val label: String, val sub: String, val colorHex: String, val emoji: String)
    private val moods = listOf(
        MoodData(10,  R.raw.gif_mood_happy, "她很开心 💜", "这点时间完全没问题～",  "#7C4DFF", "😊"),
        MoodData(20,  R.raw.gif_mood_smile, "她在笑～",    "这个时间还可以接受！",   "#9C70FF", "🙂"),
        MoodData(35,  R.raw.gif_mood_think, "她在想什么...","有点长呢，你确定吗？", "#B08AFF", "🤔"),
        MoodData(55,  R.raw.gif_mood_sad,   "她有点难过...","这么久？你能做到吗",  "#FF9060", "😟"),
        MoodData(80,  R.raw.gif_mood_cry,   "她快哭了！",  "这也太久了吧！！",      "#FF6060", "😢"),
        MoodData(120, R.raw.gif_mood_angry, "她生气了！",  "你是来刷废寝忘食的吗！","#FF3030", "😤")
    )
    private var lastMoodIdx = -1

    private val timeOptions = listOf(5, 10, 15, 20, 30, 60)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppWatcherService.isDialogShowing = true
        setContentView(R.layout.activity_intent_dialog)

        targetPackage = intent.getStringExtra(EXTRA_TARGET_PACKAGE) ?: ""
        if (targetPackage.isEmpty()) {
            goHome()
            return
        }

        initViews()
        setupAppInfo()
        setupClickListeners()
        playEnterAnimation()
    }

    override fun onResume() {
        super.onResume()
        AppWatcherService.isDialogShowing = true
    }

    override fun onPause() {
        super.onPause()
        AppWatcherService.isDialogShowing = false
    }

    override fun onDestroy() {
        super.onDestroy()
        AppWatcherService.isDialogShowing = false
        // 释放 Glide 占用的内存，防止内存泄漏和 OOM
        try {
            Glide.with(applicationContext).clear(ivBackground)
            Glide.with(applicationContext).clear(ivTopIcon)
            Glide.with(applicationContext).clear(ivResearchIcon)
            Glide.with(applicationContext).clear(ivRelaxIcon)
            Glide.with(applicationContext).clear(ivMood)
        } catch (e: Throwable) {
            Log.w("IntentDialogActivity", "Error clearing Glide resources", e)
        }
    }

    private fun initViews() {
        ivBackground   = findViewById(R.id.iv_background)
        ivTopIcon      = findViewById(R.id.iv_top_icon)
        ivResearchIcon = findViewById(R.id.iv_research_icon)
        ivRelaxIcon    = findViewById(R.id.iv_relax_icon)
        ivMood         = findViewById(R.id.iv_mood)
        tvMoodLabel    = findViewById(R.id.tv_mood_label)
        tvMoodSub      = findViewById(R.id.tv_mood_sub)
        tvMoodEmoji    = findViewById(R.id.tv_mood_emoji)
        moodBar        = findViewById(R.id.mood_bar)
        tvAppName      = findViewById(R.id.tv_app_name)
        tvQuestion     = findViewById(R.id.tv_question)
        btnResearch    = findViewById(R.id.btn_research)
        btnRelax       = findViewById(R.id.btn_relax)
        tvResearchLabel = findViewById(R.id.tv_research_label)
        tvRelaxLabel   = findViewById(R.id.tv_relax_label)
        timeContainer  = findViewById(R.id.time_container)
        btnStart       = findViewById(R.id.btn_start)
        btnCancel      = findViewById(R.id.btn_cancel)
        tvSelectedTime = findViewById(R.id.tv_selected_time)

        // 安全加载 GIF：加入分辨率限制 (override) 极大降低内存消耗，杜绝 OOM 闪退
        try {
            Glide.with(this).asGif().load(R.raw.gif_bg).override(360, 640).into(ivBackground)
            Glide.with(this).asGif().load(R.raw.gif_top).override(160, 160).into(ivTopIcon)
            Glide.with(this).asGif().load(R.raw.gif_research).override(120, 120).into(ivResearchIcon)
            Glide.with(this).asGif().load(R.raw.gif_relax).override(120, 120).into(ivRelaxIcon)
        } catch (t: Throwable) {
            Log.e("IntentDialogActivity", "OOM or Error loading static GIFs", t)
        }

        // 初始情绪（5 分钟默认）
        updateMood(5)
        selectedMinutes = 5
        tvSelectedTime.text = "已选：5 分钟"

        timeButtons = listOf(
            findViewById(R.id.btn_5min),
            findViewById(R.id.btn_10min),
            findViewById(R.id.btn_15min),
            findViewById(R.id.btn_20min),
            findViewById(R.id.btn_30min),
            findViewById(R.id.btn_60min)
        )

        // 默认高亮 5 分钟按钮
        timeButtons[0].backgroundTintList = ContextCompat.getColorStateList(this, R.color.accent_purple)
        timeButtons[0].setTextColor(ContextCompat.getColor(this, android.R.color.white))

        // 绑定滚轮
        timeWheelPicker = findViewById(R.id.time_wheel_picker)
        timeWheelPicker.setSelectedMinutes(5)
        timeWheelPicker.onValueChanged = { minutes ->
            timeButtons.forEach { btn ->
                btn.backgroundTintList = ContextCompat.getColorStateList(this, R.color.surface_card)
                btn.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            }
            selectedMinutes = minutes
            tvSelectedTime.text = "已选：$minutes 分钟"
            updateMood(minutes)
            checkCanStart()
        }

        // 初始隐藏时间选择和开始按钮
        timeContainer.visibility = View.INVISIBLE
        timeContainer.alpha = 0f
        btnStart.visibility = View.INVISIBLE
        btnStart.alpha = 0f
    }

    private fun updateMood(minutes: Int) {
        val mood = moods.first { minutes <= it.maxMin }
        val moodIdx = moods.indexOf(mood)
        val pct = (minutes.toFloat() / 120f * 100f).toInt().coerceIn(1, 100)

        // 进度条宽度动画
        moodBar.post {
            try {
                val parentWidth = (moodBar.parent as android.view.View).width
                val animator = android.animation.ValueAnimator.ofInt(moodBar.width, parentWidth * pct / 100)
                animator.duration = 300
                animator.addUpdateListener {
                    val lp = moodBar.layoutParams
                    lp.width = it.animatedValue as Int
                    moodBar.layoutParams = lp
                }
                animator.start()
            } catch (e: Exception) { /* ignore layout errors */ }
        }

        // 颜色 & 文字
        try {
            val color = android.graphics.Color.parseColor(mood.colorHex)
            tvMoodLabel.text = mood.label
            tvMoodLabel.setTextColor(color)
            tvMoodSub.text   = mood.sub
            tvMoodEmoji.text = mood.emoji
            moodBar.setBackgroundColor(color)
        } catch (e: Exception) { }

        // 只有情绪档位变了才切换 GIF（加 override 限制分辨率，避免堆内存剧增）
        if (moodIdx != lastMoodIdx) {
            lastMoodIdx = moodIdx
            ivMood.animate().alpha(0f).setDuration(150).withEndAction {
                try {
                    Glide.with(this).asGif().load(mood.rawRes).override(140, 140).into(ivMood)
                    ivMood.animate().alpha(1f).setDuration(200).start()
                } catch (t: Throwable) {
                    Log.e("IntentDialogActivity", "Error loading mood GIF", t)
                }
            }.start()
        }
    }

    private fun setupAppInfo() {
        val appName = AppWatcherService.DEFAULT_PACKAGES[targetPackage] ?: run {
            try {
                val pm = packageManager
                val info = pm.getApplicationInfo(targetPackage, 0)
                pm.getApplicationLabel(info).toString()
            } catch (e: PackageManager.NameNotFoundException) {
                targetPackage
            }
        }
        tvAppName.text = appName
    }

    private fun setupClickListeners() {
        btnResearch.setOnClickListener {
            selectPurpose("research")
            vibrate()
        }
        btnRelax.setOnClickListener {
            selectPurpose("relax")
            vibrate()
        }
        btnCancel.setOnClickListener {
            goHome()
        }
        btnStart.setOnClickListener {
            if (selectedPurpose != null && selectedMinutes > 0) {
                startSession()
            }
        }

        timeButtons.forEachIndexed { index, btn ->
            btn.setOnClickListener {
                selectTime(index, timeOptions[index])
                vibrate()
            }
        }
    }

    private fun selectPurpose(purpose: String) {
        selectedPurpose = purpose

        val isResearch = purpose == "research"
        btnResearch.strokeWidth = if (isResearch) 4 else 0
        btnRelax.strokeWidth = if (!isResearch) 4 else 0

        btnResearch.alpha = if (isResearch) 1f else 0.55f
        btnRelax.alpha = if (!isResearch) 1f else 0.55f

        if (timeContainer.visibility != View.VISIBLE) {
            timeContainer.visibility = View.VISIBLE
            ObjectAnimator.ofFloat(timeContainer, "alpha", 0f, 1f).apply {
                duration = 350
                start()
            }
        }
        checkCanStart()
    }

    private fun selectTime(index: Int, minutes: Int) {
        selectedMinutes = minutes
        tvSelectedTime.text = "已选：$minutes 分钟"
        timeWheelPicker.setSelectedMinutes(minutes)
        updateMood(minutes)

        timeButtons.forEachIndexed { i, btn ->
            if (i == index) {
                btn.backgroundTintList = ContextCompat.getColorStateList(this, R.color.accent_purple)
                btn.setTextColor(ContextCompat.getColor(this, android.R.color.white))
            } else {
                btn.backgroundTintList = ContextCompat.getColorStateList(this, R.color.surface_card)
                btn.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            }
        }
        checkCanStart()
    }

    private fun checkCanStart() {
        if (selectedPurpose != null && selectedMinutes > 0) {
            btnStart.text = "✅ 开始使用 (${selectedMinutes} 分钟)"
            if (btnStart.visibility != View.VISIBLE) {
                btnStart.visibility = View.VISIBLE
                ObjectAnimator.ofFloat(btnStart, "alpha", 0f, 1f).apply {
                    duration = 350
                    start()
                }
                AnimatorSet().apply {
                    playTogether(
                        ObjectAnimator.ofFloat(btnStart, "scaleX", 0.8f, 1f),
                        ObjectAnimator.ofFloat(btnStart, "scaleY", 0.8f, 1f)
                    )
                    duration = 350
                    interpolator = OvershootInterpolator()
                    start()
                }
            }
        }
    }

    private fun startSession() {
        val durationMs = selectedMinutes * 60 * 1000L
        val endTime = System.currentTimeMillis() + durationMs

        // 保存会话信息
        prefs.edit()
            .putString("active_session_app", targetPackage)
            .putLong("active_session_end", endTime)
            .putString("active_session_purpose", selectedPurpose)
            .apply()

        // 启动倒计时前台服务
        try {
            val serviceIntent = Intent(this, CountdownService::class.java).apply {
                putExtra(EXTRA_TARGET_PACKAGE, targetPackage)
                putExtra(EXTRA_DURATION_MINUTES, selectedMinutes)
                putExtra(EXTRA_PURPOSE, selectedPurpose)
            }
            ContextCompat.startForegroundService(this, serviceIntent)
        } catch (e: Throwable) {
            Log.e("IntentDialogActivity", "Failed to start CountdownService", e)
        }

        // 关闭此界面，让目标 App 显示
        finish()
    }

    private fun goHome() {
        try {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(homeIntent)
        } catch (e: Exception) {
            Log.e("IntentDialogActivity", "Failed to go home", e)
        }
        finish()
    }

    private fun vibrate() {
        try {
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            vibrator.vibrate(VibrationEffect.createOneShot(30, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (e: Exception) { }
    }

    private fun playEnterAnimation() {
        val root = findViewById<View>(R.id.root_container)
        root.alpha = 0f
        root.translationY = 80f
        root.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(400)
            .setInterpolator(OvershootInterpolator(0.8f))
            .start()
    }

    override fun onBackPressed() {
        goHome()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        targetPackage = intent?.getStringExtra(EXTRA_TARGET_PACKAGE) ?: ""
        if (targetPackage.isNotEmpty()) {
            setupAppInfo()
        }
    }
}
