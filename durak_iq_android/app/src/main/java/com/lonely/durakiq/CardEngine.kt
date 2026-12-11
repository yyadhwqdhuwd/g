package com.lonely.durakiq

import android.content.Context
import kotlin.math.max

 data class PlayingCard(val rank: Int, val suit: Int) {
    val id: String get() = "$rank:$suit"
    val rankText: String get() = when (rank) {
        11 -> "В"
        12 -> "Д"
        13 -> "К"
        14 -> "Т"
        else -> rank.toString()
    }
    val suitText: String get() = listOf("♠", "♥", "♦", "♣")[suit]
    val label: String get() = rankText + suitText
    val isRed: Boolean get() = suit == 1 || suit == 2
}

class CardEngine(private val context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    companion object {
        const val PREFS = "durak_iq"
        const val KEY_DECK = "deck_size"
        const val KEY_MODE = "game_mode"
        const val KEY_PLAYERS = "players"
        const val KEY_OPPONENT_COUNT = "opponent_count"
        const val KEY_TRUMP = "trump_suit"
        const val KEY_HAND = "my_hand"
        const val KEY_OPPONENT = "known_opponent"
        const val KEY_VISIBLE = "visible_cards"
        const val KEY_PLAYED = "played_cards"

        const val HAND = "hand"
        const val OPPONENT = "opponent"
        const val VISIBLE = "visible"
        const val PLAYED = "played"
    }

    fun deckSize(): Int = prefs.getInt(KEY_DECK, 36)
    fun opponentCount(): Int = prefs.getInt(KEY_OPPONENT_COUNT, 6)
    fun trumpSuit(): Int = prefs.getInt(KEY_TRUMP, -1)
    fun gameMode(): String = prefs.getString(KEY_MODE, "Подкидной") ?: "Подкидной"
    fun players(): Int = prefs.getInt(KEY_PLAYERS, 2)

    fun deck(): List<PlayingCard> {
        val firstRank = when (deckSize()) {
            24 -> 9
            52 -> 2
            else -> 6
        }
        return (firstRank..14).flatMap { rank -> (0..3).map { suit -> PlayingCard(rank, suit) } }
    }

    private fun readSet(key: String): MutableSet<String> =
        prefs.getString(key, "").orEmpty().split(",").filter { it.isNotBlank() }.toMutableSet()

    private fun writeSet(key: String, cards: Set<String>) {
        prefs.edit().putString(key, cards.joinToString(",")).apply()
    }

    private fun categoryKey(category: String): String = when (category) {
        HAND -> KEY_HAND
        OPPONENT -> KEY_OPPONENT
        VISIBLE -> KEY_VISIBLE
        else -> KEY_PLAYED
    }

    fun cardsFor(category: String): Set<String> = readSet(categoryKey(category))

    fun stateOf(cardId: String): String? {
        return listOf(HAND, OPPONENT, VISIBLE, PLAYED).firstOrNull { cardId in cardsFor(it) }
    }

    fun toggle(card: PlayingCard, category: String) {
        val keys = listOf(KEY_HAND, KEY_OPPONENT, KEY_VISIBLE, KEY_PLAYED)
        val wasSelectedHere = card.id in readSet(categoryKey(category))
        val sets = keys.associateWith { readSet(it) }.toMutableMap()
        keys.forEach { sets[it]?.remove(card.id) }
        if (!wasSelectedHere) sets[categoryKey(category)]?.add(card.id)
        keys.forEach { key -> writeSet(key, sets[key].orEmpty()) }
    }

    fun setOpponentCount(value: Int) {
        prefs.edit().putInt(KEY_OPPONENT_COUNT, value.coerceIn(0, deckSize())).apply()
    }

    fun setTrumpSuit(value: Int) {
        prefs.edit().putInt(KEY_TRUMP, value).apply()
    }

    fun resetRound() {
        prefs.edit()
            .remove(KEY_HAND)
            .remove(KEY_OPPONENT)
            .remove(KEY_VISIBLE)
            .remove(KEY_PLAYED)
            .putInt(KEY_OPPONENT_COUNT, 6)
            .apply()
    }

    data class Stats(
        val myCards: Int,
        val knownOpponentCards: Int,
        val opponentCards: Int,
        val visibleCards: Int,
        val playedCards: Int,
        val unknownCards: List<PlayingCard>,
        val unknownOpponentCards: Int
    )

    fun stats(): Stats {
        val hand = cardsFor(HAND)
        val opponent = cardsFor(OPPONENT)
        val visible = cardsFor(VISIBLE)
        val played = cardsFor(PLAYED)
        val known = hand + opponent + visible + played
        val unknown = deck().filter { it.id !in known }
        val remainingOpponent = max(0, opponentCount() - opponent.size).coerceAtMost(unknown.size)
        return Stats(
            myCards = hand.size,
            knownOpponentCards = opponent.size,
            opponentCards = opponentCount(),
            visibleCards = visible.size,
            playedCards = played.size,
            unknownCards = unknown,
            unknownOpponentCards = remainingOpponent
        )
    }

    private fun probabilityAtLeastOne(totalUnknown: Int, matching: Int, handSize: Int): Double {
        if (matching <= 0 || handSize <= 0 || totalUnknown <= 0) return 0.0
        if (totalUnknown - matching < handSize) return 1.0
        var probabilityNone = 1.0
        repeat(handSize) { index ->
            probabilityNone *= (totalUnknown - matching - index).toDouble() /
                (totalUnknown - index).toDouble()
        }
        return (1.0 - probabilityNone).coerceIn(0.0, 1.0)
    }

    fun rankChances(): List<Pair<String, Double>> {
        val current = stats()
        val unknownByRank = current.unknownCards.groupBy { it.rank }
        val knownOpponentRanks = deck()
            .filter { it.id in cardsFor(OPPONENT) }
            .map { it.rank }
            .toSet()
        val allRanks = (unknownByRank.keys + knownOpponentRanks).distinct()
        return allRanks.map { rank ->
            val label = when (rank) {
                11 -> "Валет"
                12 -> "Дама"
                13 -> "Король"
                14 -> "Туз"
                else -> rank.toString()
            }
            val chance = if (rank in knownOpponentRanks) 1.0 else {
                probabilityAtLeastOne(
                    current.unknownCards.size,
                    unknownByRank[rank]?.size ?: 0,
                    current.unknownOpponentCards
                )
            }
            label to chance
        }.sortedByDescending { it.second }
    }

    fun exactCardChance(): Double {
        val current = stats()
        if (current.unknownCards.isEmpty()) return 0.0
        return current.unknownOpponentCards.toDouble() / current.unknownCards.size.toDouble()
    }

    private fun canBeat(candidate: PlayingCard, attack: PlayingCard, trump: Int): Boolean {
        return (candidate.suit == attack.suit && candidate.rank > attack.rank) ||
            (candidate.suit == trump && attack.suit != trump)
    }

    private fun chanceOpponentCanBeat(attack: PlayingCard): Double {
        val current = stats()
        val knownOpponent = deck().filter { it.id in cardsFor(OPPONENT) }
        if (knownOpponent.any { canBeat(it, attack, trumpSuit()) }) return 1.0
        val unknown = current.unknownCards.filter { it.id != attack.id }
        val matching = unknown.count { canBeat(it, attack, trumpSuit()) }
        return probabilityAtLeastOne(unknown.size, matching, current.unknownOpponentCards)
    }

    private fun attackScore(card: PlayingCard, hand: List<PlayingCard>): Double {
        val trump = trumpSuit()
        val coverRisk = chanceOpponentCanBeat(card)
        val rankMates = hand.count { it.rank == card.rank && it.id != card.id }
        val sameSuitHigher = hand.count { it.suit == card.suit && it.rank > card.rank }
        val trumpCost = if (card.suit == trump && trump in 0..3) 0.30 else 0.0
        val highCardCost = (card.rank - 6).coerceAtLeast(0) * 0.018
        val pairBonus = rankMates * 0.10
        val suitControlBonus = sameSuitHigher * 0.025
        return coverRisk * 0.62 + trumpCost + highCardCost - pairBonus - suitControlBonus
    }

    fun attackSuggestion(): String {
        val hand = deck().filter { it.id in cardsFor(HAND) }
        if (hand.isEmpty()) return "Сначала отметь свои карты в разделе «Мои»."
        if (trumpSuit() !in 0..3) return "Сначала укажи козырную масть — тогда оценка ходов будет точнее."
        val ranked = hand.map { it to attackScore(it, hand) }.sortedBy { it.second }
        val chosen = ranked.first().first
        val risk = chanceOpponentCanBeat(chosen)
        val mates = hand.count { it.rank == chosen.rank && it.id != chosen.id }
        val reserve = hand.count { it.suit == trumpSuit() }
        val riskText = when {
            risk < 0.25 -> "низкий риск, что у соперника найдётся защита"
            risk < 0.55 -> "средний риск защиты соперника"
            else -> "высокий риск, что соперник сможет отбиться"
        }
        val pairText = if (mates > 0) " Есть ещё $mates карта того же достоинства — это полезно для подкидывания." else ""
        val trumpText = " У тебя остаётся $reserve козырей."
        return "Лучший расчётный сброс: ${chosen.label}. ${"%.0f".format(risk * 100)}% — $riskText.$pairText$trumpText Оценка учитывает известные карты и неизвестную часть колоды."
    }

    fun defenseSuggestion(target: PlayingCard): String {
        val hand = deck().filter { it.id in cardsFor(HAND) }
        if (hand.isEmpty()) return "Сначала отметь свои карты в разделе «Мои»."
        val trump = trumpSuit()
        val canCover = hand.filter { card ->
            (card.suit == target.suit && card.rank > target.rank) ||
                (card.suit == trump && target.suit != trump)
        }
        if (canCover.isEmpty()) return "Среди отмеченных карт нет подходящей защиты. Проверь, все ли свои карты внесены."
        val best = canCover.minByOrNull { card ->
            val usesTrump = card.suit == trump && target.suit != trump
            val rankPenalty = (card.rank - 6).coerceAtLeast(0) * 0.04
            val duplicateBonus = hand.count { it.rank == card.rank && it.id != card.id } * 0.08
            (if (usesTrump) 1.0 else 0.0) + rankPenalty - duplicateBonus
        } ?: canCover.first()
        val usesTrump = best.suit == trump && target.suit != trump
        val remainingTrumps = hand.count { it.suit == trump } - if (usesTrump) 1 else 0
        val reason = if (usesTrump) "Это расходует козырь" else "Можно отбиться без козыря"
        return "Рекомендуемая защита: ${best.label}. $reason. После хода останется $remainingTrumps козырей."
    }

    fun strategicSummary(): String {
        val current = stats()
        val hand = deck().filter { it.id in cardsFor(HAND) }
        if (hand.isEmpty()) return "Добавь свои карты, чтобы получить стратегический анализ."
        val trump = trumpSuit()
        val trumpCount = hand.count { it.suit == trump }
        val knownOpponent = deck().filter { it.id in cardsFor(OPPONENT) }
        val knownTrump = knownOpponent.count { it.suit == trump }
        val unseenTrump = current.unknownCards.count { it.suit == trump }
        val trumpChance = probabilityAtLeastOne(
            current.unknownCards.size,
            unseenTrump,
            current.unknownOpponentCards
        )
        val pairRanks = hand.groupBy { it.rank }.filterValues { it.size >= 2 }.keys
        val advice = mutableListOf<String>()
        if (trump in 0..3) {
            advice += if (trumpCount >= 3) "Козырей много: не отдавай их за мелкие карты." else "Козырей мало: береги каждый, если нет угрозы взять много карт."
            advice += "Вероятность, что у соперника есть хотя бы один неизвестный козырь: ${"%.0f".format(trumpChance * 100)}%."
            if (knownTrump > 0) advice += "У соперника уже известно козырей: $knownTrump."
        } else advice += "Укажи козырь для полноценной оценки стратегии."
        if (pairRanks.isNotEmpty()) advice += "Сохраняй пары по достоинству (${pairRanks.size}): они дают варианты подкидывания."
        val highNonTrump = hand.count { it.rank >= 12 && it.suit != trump }
        if (highNonTrump > 0) advice += "В руке $highNonTrump старших некозырных карт — не трать их на слабую защиту без необходимости."
        return advice.joinToString("\n")
    }

    fun statusText(): String {
        val current = stats()
        val unseenCount = current.unknownCards.size
        val p = exactCardChance() * 100.0
        val topRanks = rankChances().take(3).joinToString(" · ") {
            "${it.first} ${"%.0f".format(it.second * 100)}%"
        }
        val trumpText = if (trumpSuit() in 0..3) listOf("♠", "♥", "♦", "♣")[trumpSuit()] else "не выбран"
        return "Мои: ${current.myCards}   У соперника: ${current.opponentCards} (${current.knownOpponentCards} известно)\n" +
            "Видно: ${current.visibleCards}   Вышло: ${current.playedCards}\n" +
            "Неизвестных карт: $unseenCount   Козырь: $trumpText\n" +
            "Шанс одной конкретной неизвестной карты у соперника: ${"%.0f".format(p)}%\n" +
            if (topRanks.isNotBlank()) "Вероятность хотя бы одной карты ранга: $topRanks" else "Пока недостаточно данных для оценки."
    }
}
