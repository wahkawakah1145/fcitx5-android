/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.picker

import java.util.Locale

/**
 * Bilingual (English + Chinese/Pinyin) keyword dictionary for searching emojis & symbols
 * in PickerWindow and injecting real-time symbol/emoji candidates during typing
 * (e.g. typing "beta" surfaces "β", "alpha" surfaces "α", "fire" surfaces "🔥").
 */
object EmojiSymbolSearchDict {

    data class Entry(
        val keywords: List<String>,
        val symbols: List<String>
    )

    val entries: List<Entry> = listOf(
        // Greek letters
        Entry(listOf("alpha", "aerfa", "阿尔法"), listOf("α", "Α")),
        Entry(listOf("beta", "beita", "贝塔"), listOf("β", "Β")),
        Entry(listOf("gamma", "gama", "伽马"), listOf("γ", "Γ")),
        Entry(listOf("delta", "deerta", "德尔塔", "增量"), listOf("δ", "Δ", "∆")),
        Entry(listOf("epsilon", "艾普西隆"), listOf("ε", "ϵ", "Ε")),
        Entry(listOf("zeta", "泽塔"), listOf("ζ", "Ζ")),
        Entry(listOf("eta", "艾塔"), listOf("η", "Η")),
        Entry(listOf("theta", "xita", "西塔", "角度"), listOf("θ", "Θ", "ϑ")),
        Entry(listOf("iota", "约塔"), listOf("ι", "Ι")),
        Entry(listOf("kappa", "卡帕"), listOf("κ", "Κ")),
        Entry(listOf("lambda", "lamuda", "拉姆达", "波长"), listOf("λ", "Λ")),
        Entry(listOf("mu", "miu", "微", "缪"), listOf("μ", "µ", "Μ")),
        Entry(listOf("nu", "niu", "纽"), listOf("ν", "Ν")),
        Entry(listOf("xi", "克西"), listOf("ξ", "Ξ")),
        Entry(listOf("omicron", "奥密克戎"), listOf("ο", "Ο")),
        Entry(listOf("pi", "pai", "派", "圆周率"), listOf("π", "Π")),
        Entry(listOf("rho", "rou", "罗", "密度"), listOf("ρ", "Ρ")),
        Entry(listOf("sigma", "xigema", "西格玛", "求和"), listOf("σ", "Σ", "ς")),
        Entry(listOf("tau", "tao", "陶"), listOf("τ", "Τ")),
        Entry(listOf("upsilon", "宇普西隆"), listOf("υ", "Υ")),
        Entry(listOf("phi", "fai", "斐", "黄金比例"), listOf("φ", "Φ", "ϕ")),
        Entry(listOf("chi", "kai", "卡方"), listOf("χ", "Χ")),
        Entry(listOf("psi", "psai", "普西"), listOf("ψ", "Ψ")),
        Entry(listOf("omega", "oumiga", "欧米伽", "欧姆", "电阻"), listOf("ω", "Ω", "Ω")),

        // Math & Science
        Entry(listOf("pm", "plusminus", "zhengfu", "正负"), listOf("±", "∓")),
        Entry(listOf("inf", "infinity", "wuqiong", "无穷", "无限"), listOf("∞")),
        Entry(listOf("sqrt", "genhao", "根号", "开方"), listOf("√", "∛", "∜")),
        Entry(listOf("sum", "qiuhe", "求和"), listOf("∑")),
        Entry(listOf("prod", "liancheng", "连乘"), listOf("∏")),
        Entry(listOf("int", "integral", "jifen", "积分"), listOf("∫", "∬", "∭", "∮")),
        Entry(listOf("partial", "piandao", "偏导"), listOf("∂")),
        Entry(listOf("nabla", "tidu", "梯度"), listOf("∇")),
        Entry(listOf("neq", "budengyu", "不等于"), listOf("≠")),
        Entry(listOf("leq", "xiaoyudengyu", "小于等于"), listOf("≤")),
        Entry(listOf("geq", "dayudengyu", "大于等于"), listOf("≥")),
        Entry(listOf("approx", "yuedengyu", "约等于"), listOf("≈", "∼", "≅")),
        Entry(listOf("equiv", "hengdengyu", "恒等于"), listOf("≡")),
        Entry(listOf("prop", "zhengbi", "正比"), listOf("∝")),
        Entry(listOf("belong", "shuyu", "属于"), listOf("∈", "∉", "∋")),
        Entry(listOf("subset", "ziji", "子集"), listOf("⊂", "⊃", "⊆", "⊇")),
        Entry(listOf("union", "bingji", "并集"), listOf("∪")),
        Entry(listOf("intersect", "jiaoji", "交集"), listOf("∩")),
        Entry(listOf("forall", "renyi", "任意"), listOf("∀")),
        Entry(listOf("exists", "cunzai", "存在"), listOf("∃", "∄")),
        Entry(listOf("empty", "kongji", "空集"), listOf("∅")),
        Entry(listOf("therefore", "suoyi", "所以"), listOf("∴")),
        Entry(listOf("because", "yinwei", "因为"), listOf("∵")),
        Entry(listOf("deg", "degree", "du", "度", "摄氏度", "温度"), listOf("°", "℃", "℉")),
        Entry(listOf("mul", "times", "cheng", "乘"), listOf("×", "·", "⊗")),
        Entry(listOf("div", "chu", "除"), listOf("÷")),
        Entry(listOf("permille", "qianfen", "千分号"), listOf("‰")),
        Entry(listOf("angle", "jiao", "角"), listOf("∠", "∟", "⊥", "∥")),
        Entry(listOf("square", "pingfang", "平方"), listOf("²")),
        Entry(listOf("cube", "lifang", "立方"), listOf("³")),
        Entry(listOf("sup", "shangbiao", "上标"), listOf("⁰", "¹", "²", "³", "⁴", "⁵", "⁶", "⁷", "⁸", "⁹", "ⁿ", "⁺", "⁻")),
        Entry(listOf("sub", "xiabiao", "下标"), listOf("₀", "₁", "₂", "₃", "₄", "₅", "₆", "₇", "₈", "₉")),
        Entry(listOf("frac", "fenshu", "分数"), listOf("½", "⅓", "⅔", "¼", "¾", "⅕", "⅛")),
        Entry(listOf("number", "shuzi", "序号", "圈"), listOf("①", "②", "③", "④", "⑤", "⑥", "⑦", "⑧", "⑨", "⑩")),
        Entry(listOf("roman", "luoma", "罗马数字"), listOf("Ⅰ", "Ⅱ", "Ⅲ", "Ⅳ", "Ⅴ", "Ⅵ", "Ⅶ", "Ⅷ", "Ⅸ", "Ⅹ")),
        Entry(listOf("set", "shuji", "数集"), listOf("ℝ", "ℂ", "ℕ", "ℤ", "ℚ")),

        // Arrows
        Entry(listOf("arrow", "jiantou", "箭头"), listOf("→", "←", "↑", "↓", "↔", "↕", "⇒", "⇔")),
        Entry(listOf("right", "you", "右"), listOf("→", "⇒", "➜", "➡️")),
        Entry(listOf("left", "zuo", "左"), listOf("←", "⇐", "⬅️")),
        Entry(listOf("up", "shang", "上"), listOf("↑", "⇑", "⬆️")),
        Entry(listOf("down", "xia", "下"), listOf("↓", "⇓", "⬇️")),
        Entry(listOf("return", "enter", "huiche", "回车"), listOf("↵", "⏎", "↩")),

        // Currency
        Entry(listOf("yuan", "rmb", "cny", "renminbi", "人民币"), listOf("¥", "￥")),
        Entry(listOf("dollar", "usd", "meiyuan", "美元"), listOf("$")),
        Entry(listOf("euro", "eur", "ouyuan", "欧元"), listOf("€")),
        Entry(listOf("pound", "gbp", "yingbang", "英镑"), listOf("£")),
        Entry(listOf("btc", "bitcoin", "bitebi", "比特币"), listOf("₿")),
        Entry(listOf("won", "krw", "hanyuan", "韩元"), listOf("₩")),
        Entry(listOf("rupee", "inr", "lubi", "卢比"), listOf("₹")),

        // Common symbols & UI
        Entry(listOf("check", "ok", "dui", "gou", "勾", "对号"), listOf("✓", "✔", "✅", "👌")),
        Entry(listOf("cross", "cuo", "cha", "叉", "错号"), listOf("✕", "✖", "✗", "❌", "❎")),
        Entry(listOf("star", "xing", "xingxing", "星", "星星"), listOf("★", "☆", "✦", "✧", "⭐", "🌟", "✨")),
        Entry(listOf("heart", "xin", "love", "ai", "心", "爱心"), listOf("❤", "♥", "❤️", "🩷", "💛", "💚", "💙", "💜", "🤍")),
        Entry(listOf("copy", "copyright", "banquan", "版权", "商标"), listOf("©", "®", "™", "℠")),
        Entry(listOf("dot", "bullet", "dian", "点", "间隔号"), listOf("·", "•", "●", "○", "▪")),
        Entry(listOf("mac", "cmd", "command", "快捷键"), listOf("⌘", "⌥", "⇧", "⌃", "⌫", "⏎", "⇥", "⎋")),
        Entry(listOf("male", "nan", "男"), listOf("♂")),
        Entry(listOf("female", "nv", "女"), listOf("♀")),

        // Latest Unicode 15.1 / 16.0 & popular Emojis
        Entry(listOf("smile", "happy", "xiao", "kaixin", "笑", "开心", "微笑"), listOf("😊", "😄", "😁", "🙂", "😂", "🤣")),
        Entry(listOf("laugh", "lol", "daxiao", "大笑", "笑哭"), listOf("😂", "🤣", "😆")),
        Entry(listOf("cry", "sad", "ku", "nanguo", "哭", "难过"), listOf("😭", "😢", "🥹", "😿")),
        Entry(listOf("angry", "mad", "nu", "shengqi", "生气", "愤怒"), listOf("😠", "😡", "🤬", "😤")),
        Entry(listOf("think", "hmm", "sikao", "思考", "疑惑"), listOf("🤔", "🧐", "🤨")),
        Entry(listOf("tired", "sleepy", "lei", "kun", "累", "疲惫", "困"), listOf("🫩", "😮‍💨", "😫", "😴")),
        Entry(listOf("distorted", "niuqu", "扭曲", "变形", "崩溃"), listOf("🫪", "🥴", "😵‍💫")),
        Entry(listOf("fight", "dajia", "打架", "冲突"), listOf("🫯", "💥", "💢")),
        Entry(listOf("orca", "hujing", "虎鲸", "鲸鱼"), listOf("🫍", "🐋", "🐳")),
        Entry(listOf("trombone", "changhao", "长号", "乐器"), listOf("🪊", "🎺", "🎷")),
        Entry(listOf("treasure", "baoxiang", "宝箱"), listOf("🫥", "💎", "💰")),
        Entry(listOf("shake", "no", "yaotou", "摇头"), listOf("🙂‍↔️", "🙅")),
        Entry(listOf("nod", "yes", "diantou", "点头"), listOf("🙂‍↕️", "🙆")),
        Entry(listOf("fire", "hot", "huo", "火", "热"), listOf("🔥", "🐦‍🔥")),
        Entry(listOf("phoenix", "fenghuang", "凤凰"), listOf("🐦‍🔥")),
        Entry(listOf("lime", "qingning", "青柠", "柠檬"), listOf("🍋‍🟩", "🍋")),
        Entry(listOf("mushroom", "mogu", "蘑菇"), listOf("🍄‍🟫", "🍄")),
        Entry(listOf("chain", "broken", "duanlian", "断链"), listOf("⛓️‍💥", "⛓️")),
        Entry(listOf("fingerprint", "zhiwen", "指纹"), listOf("🫆")),
        Entry(listOf("splatter", "paint", "jian", "泼墨", "颜料"), listOf("🫟", "🎨")),
        Entry(listOf("harp", "shuqin", "竖琴"), listOf("🪉")),
        Entry(listOf("shovel", "chanzi", "铲子"), listOf("🪏")),
        Entry(listOf("tree", "shu", "枯树", "树"), listOf("🪾", "🌳", "🌲")),
        Entry(listOf("radish", "luobo", "萝卜"), listOf("🫜", "🥕")),
        Entry(listOf("thumbs", "like", "zan", "赞", "点赞"), listOf("👍", "👎", "👏", "🙌")),
        Entry(listOf("pray", "thanks", "xiexie", "谢谢", "拜托"), listOf("🙏", "🙇")),
        Entry(listOf("cool", "ku", "酷"), listOf("😎", "🤙")),
        Entry(listOf("party", "celebrate", "qingzhu", "庆祝", "派对"), listOf("🎉", "🎊", "🥳")),
        Entry(listOf("cat", "mao", "猫", "猫咪"), listOf("🐱", "😺", "😸", "😻", "🐈")),
        Entry(listOf("dog", "gou", "狗", "狗狗"), listOf("🐶", "🐕", "🐕‍🦺")),
        Entry(listOf("coffee", "kafei", "咖啡", "奶茶"), listOf("☕", "🧋", "🍵")),
        Entry(listOf("music", "yinyue", "音乐", "歌"), listOf("🎵", "🎶", "🎧", "🎸", "🪉")),
        Entry(listOf("sun", "taiyang", "太阳", "晴天"), listOf("☀️", "🌤️", "🌅")),
        Entry(listOf("moon", "yueliang", "月亮", "晚安"), listOf("🌙", "🌕", "🌛")),
        Entry(listOf("rain", "xiayu", "雨", "下雨"), listOf("🌧️", "☔", "⛈️")),
        Entry(listOf("snow", "xiaxue", "雪", "下雪"), listOf("❄️", "⛄", "☃️")),
        Entry(listOf("rocket", "huojian", "火箭", "起飞"), listOf("🚀", "🛸")),
        Entry(listOf("warning", "alert", "jinggao", "警告", "注意"), listOf("⚠️", "❗", "❓", "🚨")),
        Entry(listOf("lock", "key", "suo", "锁", "钥匙"), listOf("🔒", "🔓", "🔑")),
        Entry(listOf("money", "cash", "qian", "钱", "发财"), listOf("💰", "💵", "💸", "🤑")),
        Entry(listOf("time", "clock", "shijian", "时间", "闹钟"), listOf("⏰", "⏳", "🕒")),
        Entry(listOf("gift", "liwu", "礼物"), listOf("🎁", "🎀")),
        Entry(listOf("flower", "rose", "hua", "花", "玫瑰"), listOf("🌸", "🌹", "🌻", "🌷", "💐")),
        Entry(listOf("sparkle", "shining", "shan", "闪", "亮"), listOf("✨", "💫", "🌟")),
        Entry(listOf("100", "manfen", "满分"), listOf("💯"))
    )

    private val exactIndex: Map<String, List<String>> by lazy {
        val map = LinkedHashMap<String, MutableList<String>>()
        for (entry in entries) {
            for (kw in entry.keywords) {
                val key = kw.lowercase(Locale.ROOT)
                val list = map.getOrPut(key) { mutableListOf() }
                for (sym in entry.symbols) {
                    if (sym !in list) list.add(sym)
                }
            }
        }
        map
    }

    /**
     * Search symbols and emojis by keyword (exact > prefix > substring).
     */
    fun search(query: String, limit: Int = 48): List<String> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return emptyList()
        val result = LinkedHashSet<String>()

        // 1. Exact keyword match
        exactIndex[q]?.let { result.addAll(it) }
        if (result.size >= limit) return result.take(limit)

        // 2. Prefix keyword match
        for ((kw, syms) in exactIndex) {
            if (kw.startsWith(q)) {
                result.addAll(syms)
                if (result.size >= limit) return result.take(limit)
            }
        }

        // 3. Substring keyword match or direct symbol match
        for (entry in entries) {
            if (entry.keywords.any { it.lowercase(Locale.ROOT).contains(q) } ||
                entry.symbols.any { it.contains(q) }
            ) {
                result.addAll(entry.symbols)
                if (result.size >= limit) return result.take(limit)
            }
        }
        return result.toList()
    }

    // Short 2-letter queries that collide with everyday Chinese Pinyin syllables.
    private val ambiguousPinyinShortKeys = setOf(
        "ai", "an", "ao", "ba", "bi", "bo", "bu", "ca", "ce", "ci", "cu",
        "da", "de", "di", "du", "en", "er", "fa", "fo", "fu", "ga", "ge",
        "gu", "ha", "he", "hu", "ji", "ju", "ka", "ke", "ku", "la", "le",
        "li", "lo", "lu", "lv", "ma", "me", "mi", "mo", "mu", "na", "ne",
        "ni", "nu", "nv", "ou", "pa", "pi", "po", "pu", "qi", "qu", "re",
        "ri", "ru", "sa", "se", "si", "su", "ta", "te", "ti", "tu", "wa",
        "wo", "wu", "xi", "xu", "ya", "ye", "yi", "yo", "yu", "za", "ze",
        "zi", "zu", "in", "no", "up", "ok"
    )

    /**
     * Fast inline candidate matching while typing (e.g. "beta" -> ["β", "Β"]).
     * Uses exact keyword matching only so partial Pinyin never gets flooded by
     * prefix-matched symbols/emojis. When [hasCjkCandidates] is true, ambiguous
     * 2-letter Pinyin syllables are skipped so Chinese words are never crowded out.
     */
    fun matchInlineCandidates(
        rawPreedit: String,
        limit: Int = 2,
        hasCjkCandidates: Boolean = false
    ): List<String> {
        val q = rawPreedit.trim().replace(" ", "").replace("'", "").lowercase(Locale.ROOT)
        if (q.length < 2 || q.length > 24) return emptyList()
        if (hasCjkCandidates && q.length <= 2 && q in ambiguousPinyinShortKeys) {
            return emptyList()
        }
        val hits = exactIndex[q] ?: return emptyList()
        return hits.take(limit)
    }
}
