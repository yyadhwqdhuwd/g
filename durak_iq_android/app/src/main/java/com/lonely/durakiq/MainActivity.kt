package com.lonely.durakiq

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var deckSpinner: Spinner
    private lateinit var modeSpinner: Spinner
    private lateinit var trumpSpinner: Spinner
    private lateinit var opponentCountInput: EditText
    private var savedDeck = 36

    private val backgroundColor = Color.rgb(16, 17, 22)
    private val surfaceColor = Color.rgb(29, 31, 40)
    private val accentColor = Color.rgb(167, 139, 250)
    private val textColor = Color.rgb(244, 244, 248)
    private val mutedColor = Color.rgb(166, 168, 180)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = backgroundColor
        window.navigationBarColor = backgroundColor
        buildScreen()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Int = 18): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }

    private fun label(value: String, size: Float, color: Int = textColor, bold: Boolean = false): TextView {
        return TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
    }

    private fun addSpace(parent: LinearLayout, height: Int) {
        parent.addView(View(this), LinearLayout.LayoutParams(1, dp(height)))
    }

    private fun makeSpinner(values: List<String>, selected: Int): Spinner {
        return Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, values).also {
                it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            }
            setSelection(selected.coerceIn(values.indices))
            background = rounded(Color.rgb(42, 44, 55), 12)
            setPadding(dp(10), dp(4), dp(10), dp(4))
        }
    }

    private fun actionButton(text: String, primary: Boolean = false, onClick: () -> Unit): Button {
        return Button(this).apply {
            this.text = text
            textSize = 14f
            isAllCaps = false
            setTextColor(if (primary) Color.rgb(20, 17, 30) else textColor)
            background = rounded(if (primary) accentColor else Color.rgb(48, 50, 62), 14)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            setOnClickListener { onClick() }
        }
    }

    private fun buildScreen() {
        val root = ScrollView(this).apply { setBackgroundColor(backgroundColor) }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(28))
        }
        root.addView(content)

        content.addView(label("DURAK IQ", 13f, accentColor, true))
        addSpace(content, 5)
        content.addView(label("Помощник для Дурака", 27f, textColor, true))
        addSpace(content, 7)
        content.addView(label("Первая версия для «Дурак Онлайн 3D». Отмечай карты — помощник пересчитает неизвестные карты и вероятности.", 14f, mutedColor))
        addSpace(content, 20)

        val setup = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = rounded(surfaceColor)
        }
        content.addView(setup)
        setup.addView(label("НАСТРОЙКИ ПАРТИИ", 12f, accentColor, true))
        addSpace(setup, 12)
        setup.addView(label("Размер колоды", 14f, textColor, true))
        addSpace(setup, 5)
        val deckValue = when (getSharedPreferences(CardEngine.PREFS, MODE_PRIVATE).getInt(CardEngine.KEY_DECK, 36)) {
            24 -> 0
            52 -> 2
            else -> 1
        }
        deckSpinner = makeSpinner(listOf("24 карты", "36 карт", "52 карты"), deckValue)
        setup.addView(deckSpinner, LinearLayout.LayoutParams(-1, dp(48)))
        addSpace(setup, 13)

        setup.addView(label("Режим игры", 14f, textColor, true))
        addSpace(setup, 5)
        val prefs = getSharedPreferences(CardEngine.PREFS, MODE_PRIVATE)
        val modeIndex = if (prefs.getString(CardEngine.KEY_MODE, "Подкидной") == "Переводной") 1 else 0
        modeSpinner = makeSpinner(listOf("Подкидной", "Переводной"), modeIndex)
        setup.addView(modeSpinner, LinearLayout.LayoutParams(-1, dp(48)))
        addSpace(setup, 13)

        setup.addView(label("Козырная масть", 14f, textColor, true))
        addSpace(setup, 5)
        val trumpIndex = prefs.getInt(CardEngine.KEY_TRUMP, -1) + 1
        trumpSpinner = makeSpinner(listOf("Не выбрана", "♠ Пики", "♥ Червы", "♦ Бубны", "♣ Трефы"), trumpIndex)
        setup.addView(trumpSpinner, LinearLayout.LayoutParams(-1, dp(48)))
        addSpace(setup, 13)

        setup.addView(label("Сколько карт сейчас у соперника", 14f, textColor, true))
        addSpace(setup, 5)
        opponentCountInput = EditText(this).apply {
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(prefs.getInt(CardEngine.KEY_OPPONENT_COUNT, 6).toString())
            textSize = 16f
            setTextColor(textColor)
            setHintTextColor(mutedColor)
            hint = "Например, 6"
            background = rounded(Color.rgb(42, 44, 55), 12)
            setPadding(dp(13), 0, dp(13), 0)
        }
        setup.addView(opponentCountInput, LinearLayout.LayoutParams(-1, dp(48)))
        addSpace(setup, 8)
        setup.addView(label("Для начала настроено на партию 1 на 1. Число карт соперника можно менять прямо в оверлее.", 12f, mutedColor))

        addSpace(content, 18)
        content.addView(actionButton("Сохранить настройки", false) { saveSettings(true) }, LinearLayout.LayoutParams(-1, dp(50)))
        addSpace(content, 10)
        content.addView(actionButton("Разрешить оверлей и запустить", true) { startOverlay() }, LinearLayout.LayoutParams(-1, dp(54)))
        addSpace(content, 10)
        content.addView(actionButton("Остановить оверлей", false) {
            stopService(Intent(this, OverlayService::class.java))
            Toast.makeText(this, "Оверлей остановлен", Toast.LENGTH_SHORT).show()
        }, LinearLayout.LayoutParams(-1, dp(50)))
        addSpace(content, 10)
        content.addView(actionButton("Сбросить текущую партию", false) {
            CardEngine(this).resetRound()
            stopService(Intent(this, OverlayService::class.java))
            startService(Intent(this, OverlayService::class.java))
            Toast.makeText(this, "Учёт партии сброшен", Toast.LENGTH_SHORT).show()
        }, LinearLayout.LayoutParams(-1, dp(50)))

        addSpace(content, 20)
        val note = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(14), dp(15), dp(14))
            background = rounded(Color.rgb(34, 35, 45), 15)
        }
        note.addView(label("ВАЖНО", 12f, accentColor, true))
        addSpace(note, 6)
        note.addView(label("Это первый рабочий прототип с ручной отметкой карт. Он не читает экран игры автоматически и не знает скрытые карты наверняка. Вероятности рассчитываются по неизвестным картам, которые ты ещё не отметил.", 13f, mutedColor))
        content.addView(note)

        setContentView(root)
    }

    private fun saveSettings(showToast: Boolean) {
        val deck = when (deckSpinner.selectedItemPosition) {
            0 -> 24
            2 -> 52
            else -> 36
        }
        val mode = if (modeSpinner.selectedItemPosition == 1) "Переводной" else "Подкидной"
        val trump = trumpSpinner.selectedItemPosition - 1
        val opponentCount = opponentCountInput.text.toString().toIntOrNull()?.coerceIn(0, deck) ?: 6
        val prefs = getSharedPreferences(CardEngine.PREFS, MODE_PRIVATE)
        val oldDeck = prefs.getInt(CardEngine.KEY_DECK, 36)
        if (oldDeck != deck) CardEngine(this).resetRound()
        prefs.edit()
            .putInt(CardEngine.KEY_DECK, deck)
            .putString(CardEngine.KEY_MODE, mode)
            .putInt(CardEngine.KEY_TRUMP, trump)
            .putInt(CardEngine.KEY_OPPONENT_COUNT, opponentCount)
            .putInt(CardEngine.KEY_PLAYERS, 2)
            .apply()
        savedDeck = deck
        if (showToast) Toast.makeText(this, "Настройки сохранены", Toast.LENGTH_SHORT).show()
    }

    private fun startOverlay() {
        saveSettings(false)
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Разреши Durak IQ отображаться поверх других окон", Toast.LENGTH_LONG).show()
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            startActivity(intent)
            return
        }
        startService(Intent(this, OverlayService::class.java))
        Toast.makeText(this, "Durak IQ запущен. Переключись в игру.", Toast.LENGTH_LONG).show()
    }
}
