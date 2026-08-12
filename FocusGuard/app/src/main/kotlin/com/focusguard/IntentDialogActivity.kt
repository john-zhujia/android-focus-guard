package com.focusguard

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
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

    private val timeOptions = listOf(5, 10, 15, 20, 30, 60)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

    private fun initViews() {
        ivBackground = findViewById(R.id.iv_background)
        ivTopIcon = findViewById(R.id.iv_top_icon)
        ivResearchIcon = findViewById(R.id.iv_research_icon)
        ivRelaxIcon = findViewById(R.id.iv_relax_icon)
        tvAppName = findViewById(R.id.tv_app_name)
        tvQuestion = findViewById(R.id.tv_question)
        btnResearch = findViewById(R.id.btn_research)
        btnRelax = findViewById(R.id.btn_relax)
        tvResearchLabel = findViewById(R.id.tv_research_label)
        tvRelaxLabel = findViewById(R.id.tv_relax_label)
        timeContainer = findViewById(R.id.time_container)
        btnStart = findViewById(R.id.btn_start)
        btnCancel = findViewById(R.id.btn_cancel)
        tvSelectedTime = findViewById(R.id.tv_selected_time)

        // 加载二次元 GIFs
        Glide.with(this).asGif().load("https://media.tenor.com/blvp0hGUu_4AAAAM/suzuki-miyu-miyu-suzuki.gif").into(ivBackground)
        Glide.with(this).asGif().load("https://media.tenor.com/7osLUbZr0RwAAAAM/you-and-i-are-polar-opposites-opening.gif").into(ivTopIcon)
        Glide.with(this).asGif().load("https://media.tenor.com/lDg24fEsK7gAAAAM/you-and-i-are-polar-opposites-tani.gif").into(ivResearchIcon)
        Glide.with(this).asGif().load("https://media.tenor.com/Cu5awUoJ08sAAAAM/miyu-suzuki-you-and-i-are-polar-opposites.gif").into(ivRelaxIcon)

        timeButtons = listOf(
            findViewById(R.id.btn_5min),
            findViewById(R.id.btn_10min),
            findViewById(R.id.btn_15min),
            findViewById(R.id.btn_20min),
            findViewById(R.id.btn_30min),
            findViewById(R.id.btn_60min)
        )

        // 初始隐藏时间选择和开始按钮
        timeContainer.visibility = View.INVISIBLE
        timeContainer.alpha = 0f
        btnStart.visibility = View.INVISIBLE
        btnStart.alpha = 0f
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

        // 启动倒计时服务
        val serviceIntent = Intent(this, CountdownService::class.java).apply {
            putExtra(EXTRA_TARGET_PACKAGE, targetPackage)
            putExtra(EXTRA_DURATION_MINUTES, selectedMinutes)
            putExtra(EXTRA_PURPOSE, selectedPurpose)
        }
        ContextCompat.startForegroundService(this, serviceIntent)

        // 关闭此界面，让目标 App 显示
        finish()
    }

    private fun goHome() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }

    private fun vibrate() {
        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        vibrator.vibrate(VibrationEffect.createOneShot(30, VibrationEffect.DEFAULT_AMPLITUDE))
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
