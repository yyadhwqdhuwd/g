package com.lonely.durakiq

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.max

class OverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private lateinit var engine: CardEngine
    private lateinit var windowParams: WindowManager.LayoutParams
    private lateinit var root: LinearLayout
    private lateinit var header: LinearLayout
    private lateinit var body: LinearLayout
    private lateinit var scrollView: ScrollView
    private lateinit var summaryText: TextView
    private lateinit var modeText: TextView
    private lateinit var messageText: TextView
    private lateinit var opponentCountText: TextView

    private var selectedCategory = CardEngine.HAND
    private var defenseMode = false
    private var minimized = false
    private var message = "Отметь свои карты, карты соперника и сыгранные карты."
    private var startX = 0f
    private var startY = 0f
    private var initialWindowX = 0
    private var initialWindowY = 0

    private val purple = Color.rgb(167, 139, 250)
    private val panel = Color.rgb(25, 27, 35)
    private val panelLight = Color.rgb(39, 42, 53)
    private val white = Color.rgb(245, 245, 249)
    private val muted = Color.rgb(172, 175, 188)

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        engine = CardEngine(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!android.provider.Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!::root.isInitialized || root.parent == null) showOverlay()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Int = 12, stroke: Int = Color.TRANSPARENT): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != Color.TRANSPARENT) setStroke(dp(1), stroke)
        }

    private fun text(value: String, size: Float, color: Int = white, bold: Boolean = false): TextView {
        return TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }
    }

    private fun button(value: String, selected: Boolean = false, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = value
            textSize = 11f
            isAllCaps = false
            minHeight = dp(38)
            minWidth = 0
            setPadding(dp(4), 0, dp(4), 0)
            setTextColor(if (selected) Color.rgb(25, 18, 38) else white)
            background = rounded(if (selected) purple else panelLight, 10)
            setOnClickListener { onClick() }
        }
    }

    private fun showOverlay() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(panel, 17, Color.rgb(74, 77, 94))
            elevation = dp(12).toFloat()
            clipToOutline = true
        }

        header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(6), dp(7), dp(6))
            background = rounded(Color.rgb(35, 37, 48), 16)
        }
        val title = text("DURAK IQ", 13f, purple, true)
        header.addView(title, LinearLayout.LayoutParams(0, dp(38), 1f))
        val minimizeButton = button("—") {
            minimized = !minimized
            scrollView.visibility = if (minimized) View.GONE else View.VISIBLE
            root.requestLayout()
        }
        header.addView(minimizeButton, LinearLayout.LayoutParams(dp(38), dp(36)))
        val closeButton = button("×") { stopSelf() }
        header.addView(closeButton, LinearLayout.LayoutParams(dp(38), dp(36)).apply { leftMargin = dp(5) })
        root.addView(header, LinearLayout.LayoutParams(-1, dp(50)))

        scrollView = ScrollView(this).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(13))
        }
        scrollView.addView(body)
        root.addView(scrollView, LinearLayout.LayoutParams(-1, dp(500)))

        title.setOnTouchListener { _, event -> handleDrag(event) }
        header.setOnTouchListener { _, event -> handleDrag(event) }

        windowParams = WindowManager.LayoutParams(
            dp(330),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(8)
            y = dp(90)
        }

        windowManager.addView(root, windowParams)
        refresh()
    }

    private fun handleDrag(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.rawX
                startY = event.rawY
                initialWindowX = windowParams.x
                initialWindowY = windowParams.y
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                windowParams.x = initialWindowX + (event.rawX - startX).toInt()
                windowParams.y = initialWindowY + (event.rawY - startY).toInt()
                try {
                    windowManager.updateViewLayout(root, windowParams)
                } catch (_: Exception) {
                }
                return true
            }
            MotionEvent.ACTION_UP -> return true
        }
        return false
    }

    private fun refresh() {
        if (!::body.isInitialized) return
        body.removeAllViews()

        summaryText = text(engine.statusText(), 11.5f, white)
        summaryText.setLineSpacing(dp(2).toFloat(), 1f)
        summaryText.setPadding(dp(10), dp(10), dp(10), dp(10))
        summaryText.background = rounded(Color.rgb(34, 36, 46), 12)
        body.addView(summaryText, LinearLayout.LayoutParams(-1, -2))

        val strategyPanel = text("СТРАТЕГИЯ\n${engine.strategicSummary()}", 10.8f, Color.rgb(220, 235, 226))
        strategyPanel.setLineSpacing(dp(2).toFloat(), 1f)
        strategyPanel.setPadding(dp(10), dp(9), dp(10), dp(9))
        strategyPanel.background = rounded(Color.rgb(31, 48, 42), 12)
        body.addView(strategyPanel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) })

        val countRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(5))
        }
        countRow.addView(text("Карт у соперника", 12f, muted, true), LinearLayout.LayoutParams(0, dp(36), 1f))
        countRow.addView(button("−") { engine.setOpponentCount(max(0, engine.opponentCount() - 1)); refresh() }, LinearLayout.LayoutParams(dp(36), dp(34)))
        opponentCountText = text(" ${engine.opponentCount()} ", 13f, white, true).apply { gravity = Gravity.CENTER }
        countRow.addView(opponentCountText, LinearLayout.LayoutParams(dp(45), dp(34)))
        countRow.addView(button("+") { engine.setOpponentCount(engine.opponentCount() + 1); refresh() }, LinearLayout.LayoutParams(dp(36), dp(34)))
        body.addView(countRow)

        modeText = text(
            if (defenseMode) "ЗАЩИТА: выбери карту соперника на столе" else "Что отмечаем?",
            11f,
            if (defenseMode) purple else muted,
            true
        )
        modeText.setPadding(0, dp(4), 0, dp(6))
        body.addView(modeText)

        val firstModes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val secondModes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val modes = listOf(
            Triple("Мои карты", CardEngine.HAND, firstModes),
            Triple("У соперника", CardEngine.OPPONENT, firstModes),
            Triple("На столе", CardEngine.VISIBLE, secondModes),
            Triple("Вышли", CardEngine.PLAYED, secondModes)
        )
        modes.forEach { (label, category, row) ->
            val b = button(label, selectedCategory == category && !defenseMode) {
                selectedCategory = category
                defenseMode = false
                message = "Отметь карты: $label. Повторное нажатие убирает отметку."
                refresh()
            }
            row.addView(b, LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                rightMargin = dp(4)
                bottomMargin = dp(4)
            })
        }
        body.addView(firstModes)
        body.addView(secondModes)

        val adviceRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        adviceRow.addView(button("Подсказка на ход") {
            defenseMode = false
            message = engine.attackSuggestion()
            refresh()
        }, LinearLayout.LayoutParams(0, dp(40), 1f).apply { rightMargin = dp(4) })
        adviceRow.addView(button(if (defenseMode) "Отмена защиты" else "Как отбиться") {
            defenseMode = !defenseMode
            message = if (defenseMode) "Теперь выбери карту соперника в сетке ниже." else "Режим защиты выключен."
            refresh()
        }, LinearLayout.LayoutParams(0, dp(40), 1f).apply { leftMargin = dp(4) })
        body.addView(adviceRow)

        val messageView = text(message, 11.5f, Color.rgb(224, 218, 247))
        messageView.setPadding(dp(9), dp(9), dp(9), dp(9))
        messageView.background = rounded(Color.rgb(43, 39, 57), 10)
        body.addView(messageView, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(8)
            bottomMargin = dp(8)
        })

        val gridTitle = text(
            if (defenseMode) "Выбери карту, которой атакуют" else "Колода — нажимай на карты для отметки",
            10.5f,
            muted
        )
        body.addView(gridTitle)
        val grid = GridLayout(this).apply {
            columnCount = 6
            alignmentMode = GridLayout.ALIGN_BOUNDS
            useDefaultMargins = false
        }
        engine.deck().forEach { card ->
            val state = engine.stateOf(card.id)
            val bg = when (state) {
                CardEngine.HAND -> Color.rgb(91, 69, 125)
                CardEngine.OPPONENT -> Color.rgb(112, 67, 55)
                CardEngine.VISIBLE -> Color.rgb(49, 88, 112)
                CardEngine.PLAYED -> Color.rgb(61, 65, 77)
                else -> Color.rgb(39, 42, 53)
            }
            val cardButton = Button(this).apply {
                text = card.label
                textSize = 12f
                isAllCaps = false
                minWidth = 0
                minHeight = 0
                setPadding(0, 0, 0, 0)
                setTextColor(if (card.isRed) Color.rgb(255, 151, 164) else white)
                background = rounded(bg, 8, if (state == selectedCategory && !defenseMode) purple else Color.TRANSPARENT)
                alpha = if (state == CardEngine.PLAYED) 0.62f else 1f
                setOnClickListener {
                    if (defenseMode) {
                        message = engine.defenseSuggestion(card)
                        defenseMode = false
                    } else {
                        engine.toggle(card, selectedCategory)
                        message = "Отметка обновлена: ${card.label}."
                    }
                    refresh()
                }
            }
            val params = GridLayout.LayoutParams().apply {
                width = dp(45)
                height = dp(39)
                setMargins(dp(2), dp(2), dp(2), dp(2))
            }
            grid.addView(cardButton, params)
        }
        body.addView(grid, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })

        body.addView(text("Метки: фиолетовый — твоя рука · коричневый — известно у соперника · синий — видно на столе/в колоде · серый — вышло из игры.", 9.5f, muted).apply {
            setPadding(0, dp(7), 0, 0)
        })
        body.addView(button("Сбросить партию") {
            engine.resetRound()
            defenseMode = false
            selectedCategory = CardEngine.HAND
            message = "Партия сброшена. Отметь свои новые карты."
            refresh()
        }, LinearLayout.LayoutParams(-1, dp(38)).apply { topMargin = dp(9) })
    }

    override fun onDestroy() {
        if (::root.isInitialized && root.parent != null) {
            try {
                windowManager.removeView(root)
            } catch (_: Exception) {
            }
        }
        super.onDestroy()
    }
}
