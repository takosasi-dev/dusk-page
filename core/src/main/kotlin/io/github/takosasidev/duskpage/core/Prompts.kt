package io.github.takosasidev.duskpage.core

import java.time.LocalDate

/**
 * 書く事に迷ったときの質問集。アプリに入れてある固定の物だけを使う(その場で作らない)。
 * ID は記録の promptUsedId に残るので、後から番号を付け替えない。足すときは末尾に足す。
 */
object Prompts {
    val all: List<WritingPrompt> = listOf(
        WritingPrompt(1, "今日いちばん印象に残った出来事は?", "振り返り"),
        WritingPrompt(2, "今日、少しでも前に進んだことは?", "振り返り"),
        WritingPrompt(3, "今日の自分に声を掛けるなら?", "振り返り"),
        WritingPrompt(4, "今日いちばん時間を使ったことは?", "振り返り"),
        WritingPrompt(5, "今日、初めて知ったことや気づいたことは?", "振り返り"),
        WritingPrompt(6, "今日、誰とどんな話をした?", "振り返り"),
        WritingPrompt(7, "今日ありがたいと感じたことは?", "感謝"),
        WritingPrompt(8, "最近、助けてもらったことは?", "感謝"),
        WritingPrompt(9, "身のまわりで、気に入っている物は?", "感謝"),
        WritingPrompt(10, "今日食べた物で、おいしかったのは?", "感謝"),
        WritingPrompt(11, "いまの暮らしで、続いてほしいことは?", "感謝"),
        WritingPrompt(12, "明日やりたいことを 1 つ挙げると?", "目標"),
        WritingPrompt(13, "今週のうちに片づけたいことは?", "目標"),
        WritingPrompt(14, "最近、始めてみたいと思っていることは?", "目標"),
        WritingPrompt(15, "1 か月後、どうなっていたらうれしい?", "目標"),
        WritingPrompt(16, "いま手を付けられそうな、小さな一歩は?", "目標"),
        WritingPrompt(17, "いまの気分を、天気にたとえると?", "気持ち"),
        WritingPrompt(18, "今日、気がかりだったことは?", "気持ち"),
        WritingPrompt(19, "今日、ほっとした瞬間は?", "気持ち"),
        WritingPrompt(20, "最近、楽しみにしていることは?", "気持ち"),
        WritingPrompt(21, "いま頭の中にあることを、そのまま書くと?", "気持ち"),
        WritingPrompt(22, "今日、笑ったのはどんなとき?", "気持ち"),
        WritingPrompt(23, "今日のからだの調子はどうだった?", "からだ"),
        WritingPrompt(24, "昨夜はよく眠れた?", "からだ"),
        WritingPrompt(25, "今日、からだを動かした?", "からだ"),
        WritingPrompt(26, "いま休ませたいのは、からだのどこ?", "からだ"),
        WritingPrompt(27, "今日見た景色で、覚えているものは?", "暮らし"),
        WritingPrompt(28, "今日聞いた音や音楽で、残っているものは?", "暮らし"),
        WritingPrompt(29, "最近読んだ物や見た物で、心に残ったのは?", "暮らし"),
        WritingPrompt(30, "今日の一日に題を付けるなら?", "暮らし"),
    )

    fun byId(id: Long?): WritingPrompt? = all.firstOrNull { it.id == id }

    /** 日付で決まる順に回す。同じ日は同じ質問から始まり、[skip] を増やすと次の質問になる。 */
    fun pick(date: LocalDate, skip: Int = 0): WritingPrompt =
        all[Math.floorMod(date.toEpochDay() + skip, all.size.toLong()).toInt()]
}
