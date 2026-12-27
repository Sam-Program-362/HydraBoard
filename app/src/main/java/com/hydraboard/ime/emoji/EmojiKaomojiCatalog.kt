package com.hydraboard.ime.emoji

enum class RichInputTab(val label: String) {
    EMOJI("☺"),
    GIF("GIF"),
    STICKER("Sticker"),
    KAOMOJI(":-)"),
}

enum class EmojiCategory(val label: String) {
    RECENTS("Recents"),
    SMILEYS("Smileys"),
    GESTURES("People"),
    ANIMALS("Nature"),
    FOOD("Food"),
    TRAVEL("Travel"),
    OBJECTS("Objects"),
    SYMBOLS("Symbols"),
}

enum class KaomojiCategory(val label: String) {
    CLASSIC("Classic"),
    HAPPY("Happy"),
    LOVE("Love"),
    SAD("Sad"),
    SHRUG("Shrug"),
    TABLEFLIP("Flip"),
    ANIMALS("Animals"),
}

data class EmojiEntry(
    val emoji: String,
    val name: String,
    val keywords: List<String>,
    val category: EmojiCategory,
    val supportsSkinTone: Boolean = false,
)

data class KaomojiEntry(
    val text: String,
    val keywords: List<String>,
    val category: KaomojiCategory,
)

/**
 * Pure-Kotlin recents manager for emojis. Uses ASCII Unit Separator (\u001F)
 * so multi-codepoint ZWJ emojis and skin-tone sequences never split on decode.
 */
object EmojiRecentsStore {
    const val MAX_RECENTS = 32
    private const val SEPARATOR = "\u001F"

    fun recordRecent(current: List<String>, emoji: String): List<String> {
        val clean = emoji.trim()
        if (clean.isEmpty()) return current
        val out = ArrayList<String>(MAX_RECENTS)
        out.add(clean)
        for (item in current) {
            if (item != clean && out.size < MAX_RECENTS) {
                out.add(item)
            }
        }
        return out
    }

    fun encode(recents: List<String>): String =
        recents.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_RECENTS)
            .joinToString(SEPARATOR)

    fun decode(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(SEPARATOR)
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_RECENTS)
            .toList()
    }
}

/**
 * 100% offline curated Emoji & Categorized :-) Kaomoji catalog with keyword search
 * and Fitzpatrick skin-tone variant generation.
 */
object EmojiKaomojiCatalog {

    private val SKIN_TONES = listOf("\uD83C\uDFFB", "\uD83C\uDFFC", "\uD83C\uDFFD", "\uD83C\uDFFE", "\uD83C\uDFFF")

    fun skinToneVariants(entry: EmojiEntry): List<String> {
        if (!entry.supportsSkinTone) return listOf(entry.emoji)
        val baseStripped = entry.emoji.replace("\uFE0F", "")
        return listOf(entry.emoji) + SKIN_TONES.map { tone -> baseStripped + tone }
    }

    val emojis: List<EmojiEntry> = listOf(
        // SMILEYS
        EmojiEntry("😀", "grinning", listOf("smile", "happy", "grin", "joy"), EmojiCategory.SMILEYS),
        EmojiEntry("😃", "smiley", listOf("smile", "happy", "glad"), EmojiCategory.SMILEYS),
        EmojiEntry("😄", "smile", listOf("happy", "laugh", "joy"), EmojiCategory.SMILEYS),
        EmojiEntry("😁", "grin", listOf("happy", "teeth", "cheer"), EmojiCategory.SMILEYS),
        EmojiEntry("😆", "laughing", listOf("haha", "lol", "funny"), EmojiCategory.SMILEYS),
        EmojiEntry("😅", "sweat smile", listOf("nervous", "relief", "phew"), EmojiCategory.SMILEYS),
        EmojiEntry("🤣", "rofl", listOf("lol", "lmao", "funny", "laugh"), EmojiCategory.SMILEYS),
        EmojiEntry("😂", "joy", listOf("laugh", "tears", "lol", "funny"), EmojiCategory.SMILEYS),
        EmojiEntry("🙂", "slightly smiling", listOf("smile", "ok", "fine"), EmojiCategory.SMILEYS),
        EmojiEntry("🙃", "upside down", listOf("silly", "sarcasm"), EmojiCategory.SMILEYS),
        EmojiEntry("😉", "wink", listOf("flirt", "joke"), EmojiCategory.SMILEYS),
        EmojiEntry("😊", "blush", listOf("smile", "warm", "happy", "cute"), EmojiCategory.SMILEYS),
        EmojiEntry("😇", "innocent", listOf("angel", "halo", "good"), EmojiCategory.SMILEYS),
        EmojiEntry("🥰", "smiling hearts", listOf("love", "adore", "crush"), EmojiCategory.SMILEYS),
        EmojiEntry("😍", "heart eyes", listOf("love", "crush", "wow"), EmojiCategory.SMILEYS),
        EmojiEntry("🤩", "star struck", listOf("wow", "amazing", "excited"), EmojiCategory.SMILEYS),
        EmojiEntry("😘", "kissing heart", listOf("kiss", "love"), EmojiCategory.SMILEYS),
        EmojiEntry("😋", "yum", listOf("delicious", "tasty", "food"), EmojiCategory.SMILEYS),
        EmojiEntry("😛", "stuck out tongue", listOf("playful", "silly"), EmojiCategory.SMILEYS),
        EmojiEntry("😜", "wink tongue", listOf("crazy", "silly", "fun"), EmojiCategory.SMILEYS),
        EmojiEntry("🤪", "zany", listOf("goofy", "wild"), EmojiCategory.SMILEYS),
        EmojiEntry("🤨", "raised eyebrow", listOf("skeptical", "hmm", "doubt"), EmojiCategory.SMILEYS),
        EmojiEntry("🧐", "monocle", listOf("inspect", "smart", "curious"), EmojiCategory.SMILEYS),
        EmojiEntry("🤓", "nerd", listOf("geek", "glasses", "study"), EmojiCategory.SMILEYS),
        EmojiEntry("😎", "sunglasses", listOf("cool", "chill", "awesome"), EmojiCategory.SMILEYS),
        EmojiEntry("🥳", "partying", listOf("party", "celebrate", "birthday"), EmojiCategory.SMILEYS),
        EmojiEntry("😏", "smirk", listOf("smug", "cheeky"), EmojiCategory.SMILEYS),
        EmojiEntry("😒", "unamused", listOf("meh", "bored", "annoyed"), EmojiCategory.SMILEYS),
        EmojiEntry("😞", "disappointed", listOf("sad", "down"), EmojiCategory.SMILEYS),
        EmojiEntry("😔", "pensive", listOf("sad", "sorry", "thoughtful"), EmojiCategory.SMILEYS),
        EmojiEntry("😟", "worried", listOf("anxious", "concern"), EmojiCategory.SMILEYS),
        EmojiEntry("😕", "confused", listOf("unsure", "huh"), EmojiCategory.SMILEYS),
        EmojiEntry("🙁", "frowning", listOf("sad", "frown"), EmojiCategory.SMILEYS),
        EmojiEntry("😣", "persevere", listOf("struggle", "ugh"), EmojiCategory.SMILEYS),
        EmojiEntry("😫", "tired", listOf("exhausted", "sleepy"), EmojiCategory.SMILEYS),
        EmojiEntry("🥺", "pleading", listOf("please", "puppy", "cute"), EmojiCategory.SMILEYS),
        EmojiEntry("😢", "cry", listOf("sad", "tear"), EmojiCategory.SMILEYS),
        EmojiEntry("😭", "sob", listOf("cry", "sad", "loud"), EmojiCategory.SMILEYS),
        EmojiEntry("😤", "triumph", listOf("angry", "huff", "proud"), EmojiCategory.SMILEYS),
        EmojiEntry("😠", "angry", listOf("mad", "upset"), EmojiCategory.SMILEYS),
        EmojiEntry("😡", "rage", listOf("furious", "mad"), EmojiCategory.SMILEYS),
        EmojiEntry("🤯", "exploding head", listOf("mindblown", "shock", "wow"), EmojiCategory.SMILEYS),
        EmojiEntry("😳", "flushed", listOf("embarrassed", "shy", "oops"), EmojiCategory.SMILEYS),
        EmojiEntry("🥵", "hot", listOf("heat", "sweat", "spicy"), EmojiCategory.SMILEYS),
        EmojiEntry("🥶", "cold", listOf("freeze", "winter", "chilly"), EmojiCategory.SMILEYS),
        EmojiEntry("😱", "scream", listOf("fear", "shock", "scared"), EmojiCategory.SMILEYS),
        EmojiEntry("🤔", "thinking", listOf("hmm", "wonder", "idea"), EmojiCategory.SMILEYS),
        EmojiEntry("🤫", "shushing", listOf("quiet", "secret", "shh"), EmojiCategory.SMILEYS),
        EmojiEntry("🤭", "hand over mouth", listOf("oops", "giggle"), EmojiCategory.SMILEYS),
        EmojiEntry("😴", "sleeping", listOf("sleep", "zzz", "tired"), EmojiCategory.SMILEYS),
        EmojiEntry("🤒", "sick", listOf("fever", "ill"), EmojiCategory.SMILEYS),
        EmojiEntry("🤮", "vomit", listOf("gross", "sick"), EmojiCategory.SMILEYS),
        EmojiEntry("🤡", "clown", listOf("funny", "joke"), EmojiCategory.SMILEYS),
        EmojiEntry("👻", "ghost", listOf("spooky", "halloween"), EmojiCategory.SMILEYS),
        EmojiEntry("💀", "skull", listOf("dead", "lol", "rip"), EmojiCategory.SMILEYS),
        EmojiEntry("🤖", "robot", listOf("ai", "bot", "tech"), EmojiCategory.SMILEYS),

        // GESTURES & PEOPLE
        EmojiEntry("👋", "wave", listOf("hello", "hi", "bye"), EmojiCategory.GESTURES, supportsSkinTone = true),
        EmojiEntry("🤚", "raised back hand", listOf("stop", "hand"), EmojiCategory.GESTURES, supportsSkinTone = true),
        EmojiEntry("✋", "raised hand", listOf("stop", "high five"), EmojiCategory.GESTURES, supportsSkinTone = true),
        EmojiEntry("👌", "ok hand", listOf("ok", "nice", "perfect"), EmojiCategory.GESTURES, supportsSkinTone = true),
        EmojiEntry("✌️", "victory", listOf("peace", "two"), EmojiCategory.GESTURES, supportsSkinTone = true),
        EmojiEntry("🤞", "crossed fingers", listOf("luck", "hope"), EmojiCategory.GESTURES, supportsSkinTone = true),
        EmojiEntry("🤟", "love you gesture", listOf("rock", "love"), EmojiCategory.GESTURES, supportsSkinTone = true),
        EmojiEntry("👍", "thumbs up", listOf("yes", "good", "ok", "approve", "like"), EmojiCategory.GESTURES, supportsSkinTone = true),
        EmojiEntry("👎", "thumbs down", listOf("no", "bad", "dislike"), EmojiCategory.GESTURES, supportsSkinTone = true),
        EmojiEntry("✊", "fist", listOf("power", "solidarity"), EmojiCategory.GESTURES, supportsSkinTone = true),
        EmojiEntry("👏", "clap", listOf("bravo", "applause", "congrats"), EmojiCategory.GESTURES, supportsSkinTone = true),
        EmojiEntry("🙌", "raising hands", listOf("yay", "celebrate", "hooray"), EmojiCategory.GESTURES, supportsSkinTone = true),
        EmojiEntry("🤝", "handshake", listOf("deal", "agree", "partner"), EmojiCategory.GESTURES),
        EmojiEntry("🙏", "folded hands", listOf("please", "thanks", "namaste", "pray"), EmojiCategory.GESTURES, supportsSkinTone = true),
        EmojiEntry("💪", "flexed biceps", listOf("strong", "gym", "muscle"), EmojiCategory.GESTURES, supportsSkinTone = true),
        EmojiEntry("👀", "eyes", listOf("look", "watch", "see"), EmojiCategory.GESTURES),
        EmojiEntry("🧠", "brain", listOf("smart", "think", "mind"), EmojiCategory.GESTURES),
        EmojiEntry("❤️", "red heart", listOf("love", "heart"), EmojiCategory.GESTURES),
        EmojiEntry("🧡", "orange heart", listOf("love", "warm"), EmojiCategory.GESTURES),
        EmojiEntry("💛", "yellow heart", listOf("love", "friend"), EmojiCategory.GESTURES),
        EmojiEntry("💚", "green heart", listOf("love", "nature"), EmojiCategory.GESTURES),
        EmojiEntry("💙", "blue heart", listOf("love", "trust"), EmojiCategory.GESTURES),
        EmojiEntry("💜", "purple heart", listOf("love", "purple"), EmojiCategory.GESTURES),
        EmojiEntry("🖤", "black heart", listOf("love", "dark"), EmojiCategory.GESTURES),
        EmojiEntry("💔", "broken heart", listOf("sad", "heartbreak"), EmojiCategory.GESTURES),
        EmojiEntry("💯", "hundred", listOf("100", "perfect", "agree"), EmojiCategory.GESTURES),
        EmojiEntry("🔥", "fire", listOf("lit", "hot", "awesome", "flame"), EmojiCategory.GESTURES),
        EmojiEntry("✨", "sparkles", listOf("magic", "clean", "shiny", "new"), EmojiCategory.GESTURES),

        // ANIMALS & NATURE
        EmojiEntry("🐶", "dog", listOf("puppy", "pet"), EmojiCategory.ANIMALS),
        EmojiEntry("🐱", "cat", listOf("kitty", "pet"), EmojiCategory.ANIMALS),
        EmojiEntry("🦊", "fox", listOf("clever", "animal"), EmojiCategory.ANIMALS),
        EmojiEntry("🐻", "bear", listOf("animal", "cute"), EmojiCategory.ANIMALS),
        EmojiEntry("🐼", "panda", listOf("animal", "cute"), EmojiCategory.ANIMALS),
        EmojiEntry("🦁", "lion", listOf("king", "wild"), EmojiCategory.ANIMALS),
        EmojiEntry("🐸", "frog", listOf("animal", "green"), EmojiCategory.ANIMALS),
        EmojiEntry("🦋", "butterfly", listOf("insect", "nature"), EmojiCategory.ANIMALS),
        EmojiEntry("🌸", "cherry blossom", listOf("flower", "spring", "pink"), EmojiCategory.ANIMALS),
        EmojiEntry("🌹", "rose", listOf("flower", "love"), EmojiCategory.ANIMALS),
        EmojiEntry("🌻", "sunflower", listOf("flower", "sun"), EmojiCategory.ANIMALS),
        EmojiEntry("🌿", "herb", listOf("leaf", "plant", "green"), EmojiCategory.ANIMALS),
        EmojiEntry("☀️", "sun", listOf("sunny", "morning", "bright"), EmojiCategory.ANIMALS),
        EmojiEntry("🌙", "crescent moon", listOf("night", "sleep"), EmojiCategory.ANIMALS),
        EmojiEntry("⭐", "star", listOf("favorite", "shine"), EmojiCategory.ANIMALS),
        EmojiEntry("⚡", "lightning", listOf("fast", "zap", "energy"), EmojiCategory.ANIMALS),
        EmojiEntry("🌧️", "rain", listOf("weather", "cloud"), EmojiCategory.ANIMALS),
        EmojiEntry("🌈", "rainbow", listOf("color", "sky"), EmojiCategory.ANIMALS),

        // FOOD & DRINK
        EmojiEntry("☕", "coffee", listOf("tea", "morning", "cafe", "drink"), EmojiCategory.FOOD),
        EmojiEntry("🍵", "tea", listOf("chai", "matcha", "drink"), EmojiCategory.FOOD),
        EmojiEntry("🍕", "pizza", listOf("food", "cheese", "slice"), EmojiCategory.FOOD),
        EmojiEntry("🍔", "burger", listOf("food", "fastfood"), EmojiCategory.FOOD),
        EmojiEntry("🍟", "fries", listOf("food", "potato"), EmojiCategory.FOOD),
        EmojiEntry("🌮", "taco", listOf("food", "mexican"), EmojiCategory.FOOD),
        EmojiEntry("🍜", "ramen", listOf("noodles", "soup", "food"), EmojiCategory.FOOD),
        EmojiEntry("🍛", "curry", listOf("rice", "food", "indian"), EmojiCategory.FOOD),
        EmojiEntry("🥞", "pancakes", listOf("breakfast", "sweet", "food"), EmojiCategory.FOOD),
        EmojiEntry("🍩", "donut", listOf("sweet", "dessert"), EmojiCategory.FOOD),
        EmojiEntry("🍪", "cookie", listOf("sweet", "snack"), EmojiCategory.FOOD),
        EmojiEntry("🎂", "birthday cake", listOf("party", "cake", "celebrate"), EmojiCategory.FOOD),
        EmojiEntry("🍫", "chocolate", listOf("sweet", "candy"), EmojiCategory.FOOD),
        EmojiEntry("🍎", "apple", listOf("fruit", "healthy"), EmojiCategory.FOOD),
        EmojiEntry("🍌", "banana", listOf("fruit"), EmojiCategory.FOOD),
        EmojiEntry("🍉", "watermelon", listOf("fruit", "summer"), EmojiCategory.FOOD),

        // TRAVEL & PLACES
        EmojiEntry("🚗", "car", listOf("drive", "auto", "road"), EmojiCategory.TRAVEL),
        EmojiEntry("🚆", "train", listOf("rail", "commute"), EmojiCategory.TRAVEL),
        EmojiEntry("✈️", "airplane", listOf("flight", "travel", "trip"), EmojiCategory.TRAVEL),
        EmojiEntry("🚀", "rocket", listOf("launch", "ship", "fast", "space"), EmojiCategory.TRAVEL),
        EmojiEntry("🏠", "house", listOf("home", "building"), EmojiCategory.TRAVEL),
        EmojiEntry("🏢", "office", listOf("work", "building"), EmojiCategory.TRAVEL),
        EmojiEntry("🌍", "globe", listOf("world", "earth", "map"), EmojiCategory.TRAVEL),
        EmojiEntry("🏔️", "mountain", listOf("nature", "hike"), EmojiCategory.TRAVEL),
        EmojiEntry("🏖️", "beach", listOf("vacation", "sea"), EmojiCategory.TRAVEL),
        EmojiEntry("🗺️", "world map", listOf("travel", "navigate"), EmojiCategory.TRAVEL),

        // OBJECTS & ACTIVITIES
        EmojiEntry("📱", "phone", listOf("mobile", "android", "device"), EmojiCategory.OBJECTS),
        EmojiEntry("💻", "laptop", listOf("code", "computer", "work", "dev"), EmojiCategory.OBJECTS),
        EmojiEntry("⌨️", "keyboard", listOf("type", "keys"), EmojiCategory.OBJECTS),
        EmojiEntry("🎧", "headphones", listOf("music", "audio"), EmojiCategory.OBJECTS),
        EmojiEntry("📷", "camera", listOf("photo", "picture"), EmojiCategory.OBJECTS),
        EmojiEntry("📚", "books", listOf("read", "study", "learn"), EmojiCategory.OBJECTS),
        EmojiEntry("📝", "memo", listOf("note", "write", "edit"), EmojiCategory.OBJECTS),
        EmojiEntry("📌", "pushpin", listOf("pin", "save", "clip"), EmojiCategory.OBJECTS),
        EmojiEntry("🔒", "lock", listOf("secure", "private", "password"), EmojiCategory.OBJECTS),
        EmojiEntry("🔑", "key", listOf("unlock", "access", "secret"), EmojiCategory.OBJECTS),
        EmojiEntry("💡", "light bulb", listOf("idea", "tip", "bright"), EmojiCategory.OBJECTS),
        EmojiEntry("🎯", "target", listOf("goal", "focus", "bullseye"), EmojiCategory.OBJECTS),
        EmojiEntry("🎉", "party popper", listOf("celebrate", "congrats", "tada"), EmojiCategory.OBJECTS),
        EmojiEntry("🏆", "trophy", listOf("win", "award", "first"), EmojiCategory.OBJECTS),
        EmojiEntry("⚽", "soccer", listOf("football", "sport"), EmojiCategory.OBJECTS),
        EmojiEntry("🎮", "controller", listOf("game", "play"), EmojiCategory.OBJECTS),

        // SYMBOLS
        EmojiEntry("✅", "check mark", listOf("done", "yes", "ok", "pass"), EmojiCategory.SYMBOLS),
        EmojiEntry("❌", "cross mark", listOf("no", "wrong", "cancel", "fail"), EmojiCategory.SYMBOLS),
        EmojiEntry("⚠️", "warning", listOf("alert", "caution"), EmojiCategory.SYMBOLS),
        EmojiEntry("❓", "question", listOf("help", "what"), EmojiCategory.SYMBOLS),
        EmojiEntry("❗", "exclamation", listOf("important", "bang"), EmojiCategory.SYMBOLS),
        EmojiEntry("➕", "plus", listOf("add", "more"), EmojiCategory.SYMBOLS),
        EmojiEntry("➖", "minus", listOf("remove", "less"), EmojiCategory.SYMBOLS),
        EmojiEntry("➡️", "right arrow", listOf("next", "arrow"), EmojiCategory.SYMBOLS),
        EmojiEntry("⬅️", "left arrow", listOf("back", "arrow"), EmojiCategory.SYMBOLS),
        EmojiEntry("🔄", "refresh", listOf("sync", "reload", "repeat"), EmojiCategory.SYMBOLS),
        EmojiEntry("💬", "speech balloon", listOf("chat", "message", "talk"), EmojiCategory.SYMBOLS),
        EmojiEntry("🔔", "bell", listOf("notify", "alert", "reminder"), EmojiCategory.SYMBOLS),
        EmojiEntry("🇮🇳", "india flag", listOf("india", "in", "flag"), EmojiCategory.SYMBOLS),
        EmojiEntry("🇺🇸", "us flag", listOf("usa", "us", "flag"), EmojiCategory.SYMBOLS),
    )

    val kaomoji: List<KaomojiEntry> = listOf(
        // CLASSIC
        KaomojiEntry(":-)", listOf("smile", "happy", "classic"), KaomojiCategory.CLASSIC),
        KaomojiEntry(":-D", listOf("grin", "happy", "laugh"), KaomojiCategory.CLASSIC),
        KaomojiEntry(";-)", listOf("wink", "joke"), KaomojiCategory.CLASSIC),
        KaomojiEntry(":-P", listOf("tongue", "silly", "playful"), KaomojiCategory.CLASSIC),
        KaomojiEntry(":-O", listOf("surprise", "wow", "shock"), KaomojiCategory.CLASSIC),
        KaomojiEntry(":-(", listOf("sad", "frown"), KaomojiCategory.CLASSIC),
        KaomojiEntry(":'-(", listOf("cry", "sad", "tear"), KaomojiCategory.CLASSIC),
        KaomojiEntry(":-/", listOf("unsure", "meh", "skeptical"), KaomojiCategory.CLASSIC),
        KaomojiEntry("XD", listOf("laugh", "lol", "funny"), KaomojiCategory.CLASSIC),
        KaomojiEntry("^_^", listOf("happy", "smile", "cute"), KaomojiCategory.CLASSIC),

        // HAPPY
        KaomojiEntry("(◕‿◕)", listOf("happy", "cute", "smile"), KaomojiCategory.HAPPY),
        KaomojiEntry("(ﾉ◕ヮ◕)ﾉ*:･ﾟ✧", listOf("magic", "sparkle", "excited", "yay"), KaomojiCategory.HAPPY),
        KaomojiEntry("(⌒‿⌒)", listOf("warm", "smile", "happy"), KaomojiCategory.HAPPY),
        KaomojiEntry("(✧ω✧)", listOf("sparkle", "excited", "wow"), KaomojiCategory.HAPPY),
        KaomojiEntry("＼(＾▽＾)／", listOf("hooray", "celebrate", "yay"), KaomojiCategory.HAPPY),
        KaomojiEntry("(≧▽≦)", listOf("laugh", "joy", "excited"), KaomojiCategory.HAPPY),
        KaomojiEntry("٩(◕‿◕｡)۶", listOf("cheer", "happy", "yay"), KaomojiCategory.HAPPY),
        KaomojiEntry("(✿◠‿◠)", listOf("flower", "cute", "peaceful"), KaomojiCategory.HAPPY),
        KaomojiEntry("(*^▽^*)", listOf("happy", "blush", "glad"), KaomojiCategory.HAPPY),
        KaomojiEntry("ヽ(・∀・)ﾉ", listOf("wave", "hi", "happy"), KaomojiCategory.HAPPY),

        // LOVE
        KaomojiEntry("(♥ω♥*)", listOf("love", "heart", "crush"), KaomojiCategory.LOVE),
        KaomojiEntry("(づ￣ ³￣)づ", listOf("hug", "kiss", "love"), KaomojiCategory.LOVE),
        KaomojiEntry("(｡♥‿♥｡)", listOf("love", "adore", "cute"), KaomojiCategory.LOVE),
        KaomojiEntry("(♡°▽°♡)", listOf("love", "happy", "heart"), KaomojiCategory.LOVE),
        KaomojiEntry("( ˘ ³˘)♥", listOf("kiss", "love"), KaomojiCategory.LOVE),
        KaomojiEntry("(◍•ᴗ•◍)❤", listOf("warm", "love", "heart"), KaomojiCategory.LOVE),
        KaomojiEntry("ヽ(♡‿♡)ノ", listOf("love", "celebrate"), KaomojiCategory.LOVE),
        KaomojiEntry("♡( ◡‿◡ )", listOf("calm", "love", "sweet"), KaomojiCategory.LOVE),

        // SAD
        KaomojiEntry("(╥﹏╥)", listOf("cry", "sad", "sob"), KaomojiCategory.SAD),
        KaomojiEntry("(ಥ﹏ಥ)", listOf("tears", "sad", "cry"), KaomojiCategory.SAD),
        KaomojiEntry("(｡•́︿•̀｡)", listOf("upset", "sad", "pout"), KaomojiCategory.SAD),
        KaomojiEntry("(´；ω；`)", listOf("cry", "sorry", "sad"), KaomojiCategory.SAD),
        KaomojiEntry("(T_T)", listOf("cry", "sad", "classic"), KaomojiCategory.SAD),
        KaomojiEntry("(;_;)", listOf("cry", "sad"), KaomojiCategory.SAD),
        KaomojiEntry("(｡ŏ﹏ŏ)", listOf("worried", "sad"), KaomojiCategory.SAD),
        KaomojiEntry("(っ- ‸ – ς)", listOf("tired", "down", "sad"), KaomojiCategory.SAD),

        // SHRUG
        KaomojiEntry("¯\\_(ツ)_/¯", listOf("shrug", "idk", "whatever", "dunno"), KaomojiCategory.SHRUG),
        KaomojiEntry("┐(￣ー￣)┌", listOf("shrug", "meh", "idk"), KaomojiCategory.SHRUG),
        KaomojiEntry("乁( •_• )ㄏ", listOf("shrug", "confused", "idk"), KaomojiCategory.SHRUG),
        KaomojiEntry("¯\\_(⊙_ʖ⊙)_/¯", listOf("shrug", "shock", "idk"), KaomojiCategory.SHRUG),
        KaomojiEntry("╮(︶▽︶)╭", listOf("shrug", "chill", "easy"), KaomojiCategory.SHRUG),
        KaomojiEntry("┐( ˘_˘ )┌", listOf("shrug", "sigh"), KaomojiCategory.SHRUG),

        // TABLEFLIP
        KaomojiEntry("(╯°□°)╯︵ ┻━┻", listOf("flip", "table", "angry", "rage"), KaomojiCategory.TABLEFLIP),
        KaomojiEntry("┬─┬ノ( º _ ºノ)", listOf("unflip", "calm", "table", "respect"), KaomojiCategory.TABLEFLIP),
        KaomojiEntry("(ノಠ益ಠ)ノ彡┻━┻", listOf("flip", "table", "mad"), KaomojiCategory.TABLEFLIP),
        KaomojiEntry("(ﾉಥ益ಥ)ﾉ彡┻━┻", listOf("flip", "cry", "rage"), KaomojiCategory.TABLEFLIP),
        KaomojiEntry("ʕノ•ᴥ•ʔノ ︵ ┻━┻", listOf("bear", "flip", "table"), KaomojiCategory.TABLEFLIP),
        KaomojiEntry("(┛◉Д◉)┛彡┻━┻", listOf("flip", "shock", "table"), KaomojiCategory.TABLEFLIP),

        // ANIMALS
        KaomojiEntry("ʕ•ᴥ•ʔ", listOf("bear", "cute", "animal"), KaomojiCategory.ANIMALS),
        KaomojiEntry("(=^･ω･^=)", listOf("cat", "kitty", "meow"), KaomojiCategory.ANIMALS),
        KaomojiEntry("ฅ^•ﻌ•^ฅ", listOf("cat", "paws", "cute"), KaomojiCategory.ANIMALS),
        KaomojiEntry("(U・ᴥ・U)", listOf("dog", "puppy"), KaomojiCategory.ANIMALS),
        KaomojiEntry("(•ө•)♡", listOf("bird", "chick", "cute"), KaomojiCategory.ANIMALS),
        KaomojiEntry("くコ:彡", listOf("squid", "ocean"), KaomojiCategory.ANIMALS),
        KaomojiEntry("ϵ( 'Θ' )϶", listOf("fish", "ocean"), KaomojiCategory.ANIMALS),
        KaomojiEntry("(・∀・)", listOf("cute", "face"), KaomojiCategory.ANIMALS),
    )

    private val emojiByGlyph: Map<String, EmojiEntry> by lazy {
        emojis.associateBy { it.emoji }
    }

    fun emojisForCategory(category: EmojiCategory, recents: List<String>): List<EmojiEntry> {
        if (category == EmojiCategory.RECENTS) {
            return recents.map { glyph ->
                emojiByGlyph[glyph] ?: EmojiEntry(
                    emoji = glyph,
                    name = glyph,
                    keywords = emptyList(),
                    category = EmojiCategory.RECENTS,
                )
            }
        }
        return emojis.filter { it.category == category }
    }

    fun kaomojiForCategory(category: KaomojiCategory): List<KaomojiEntry> =
        kaomoji.filter { it.category == category }

    fun searchEmojis(query: String, limit: Int = 32): List<EmojiEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emojis.take(limit)
        val prefixMatches = mutableListOf<EmojiEntry>()
        val containsMatches = mutableListOf<EmojiEntry>()
        for (entry in emojis) {
            val nameLower = entry.name.lowercase()
            if (nameLower.startsWith(q) || entry.keywords.any { it.startsWith(q) }) {
                prefixMatches.add(entry)
            } else if (nameLower.contains(q) || entry.keywords.any { it.contains(q) }) {
                containsMatches.add(entry)
            }
        }
        return (prefixMatches + containsMatches).take(limit.coerceAtLeast(1))
    }

    fun searchKaomoji(query: String, limit: Int = 24): List<KaomojiEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return kaomoji.take(limit)
        val prefixMatches = mutableListOf<KaomojiEntry>()
        val containsMatches = mutableListOf<KaomojiEntry>()
        for (entry in kaomoji) {
            if (entry.category.label.lowercase().startsWith(q) || entry.keywords.any { it.startsWith(q) }) {
                prefixMatches.add(entry)
            } else if (entry.text.lowercase().contains(q) || entry.keywords.any { it.contains(q) }) {
                containsMatches.add(entry)
            }
        }
        return (prefixMatches + containsMatches).take(limit.coerceAtLeast(1))
    }
}
