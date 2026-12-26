package com.example.data

enum class RoomUser(val id: String, val displayName: String, val emoji: String) {
    RAFAEL("rafael967", "rafael967", "🎧"),
    TEXAS("texas", "texas", "🤠");

    fun other(): RoomUser = if (this == RAFAEL) TEXAS else RAFAEL
}

enum class RadioCategory(val id: String, val label: String) {
    MUSIC("music", "Music"),
    TALK("talk", "Talk"),
    NEWS("news", "News"),
    COMEDY("comedy", "Comedy"),
    SPORTS("sports", "Sports"),
    STORIES("stories", "Stories"),
    AMBIENT("ambient", "Ambient"),
    WILDCARD("wildcard", "Wildcard"),
}

enum class RadioMood(val id: String, val label: String, val emoji: String, val description: String) {
    CHRISTMAS("christmas", "Christmas FM", "🎄", "Holiday lounge, classics, jazz & rock"),
    LATE_NIGHT("late_night", "Late Night", "🌙", "Lo-fi, synthwave & chill jazz"),
    PORTUGAL("portugal", "Portugal Live", "🇵🇹", "Comercial, RFM, M80, Smooth, Cidade & TSF"),
    JAPAN("japan", "Japan & Anime", "🇯🇵", "Tokyo J-pop, anime & city vibes"),
    FOCUS("focus", "Deep Focus", "🚀", "Ambient, classical & space missions"),
    ENERGY("energy", "High Energy", "⚡", "Rock, metal, game OSTs & sports"),
    LAUGHS("laughs", "Talk & Laughs", "🎙️", "Comedy, live debates & world news"),
}

enum class RadioGenre(val id: String, val label: String, val effect: String, val bpm: Int) {
    LOFI("lofi", "Lo-fi", "+Endurance, +Recovery", 78),
    ROCK("rock", "Rock", "+Strength, +Chaos", 128),
    ELECTRONIC("electronic", "Electronic", "+Speed, +Combo chance", 132),
    JAZZ("jazz", "Jazz", "+Luck, +Dodge", 104),
    POP("pop", "Pop", "+Crowd Control, +Hype gain", 116),
    AMBIENT("ambient", "Ambient", "+Focus, -Chaos", 64),
    NEWS_TALK("news_talk", "News Talk", "+Strategy, +Accuracy", 92),
    METAL("metal", "Metal", "+Strength, -Endurance", 164),
    COMEDY("comedy", "Comedy", "+Chaos, +Crowd Control", 100),
    SPORTS("sports", "Sports", "+Speed, +Endurance", 122),
}

data class RadioStation(
    val id: String,
    val name: String,
    val category: RadioCategory,
    val genre: RadioGenre,
    val streamUrl: String,
    val source: String,
    val country: String = "Global",
    val flag: String = "📻",
    val tagline: String = "",
    val moods: List<RadioMood> = emptyList(),
    val isCustom: Boolean = false,
    val addedBy: String = "",
)

data class ActivityDef(val id: String, val label: String, val emoji: String)
data class ActivityGroup(val label: String, val activities: List<ActivityDef>)
data class StageLine(val fromMinutes: Int, val emoji: String, val line: String)

data class RoomStatusItem(
    val id: String,
    val label: String,
    val emoji: String,
    val groupLabel: String,
    val sortOrder: Int,
    val removed: Boolean = false,
)

data class FrequentStatusItem(
    val id: String,
    val label: String,
    val emoji: String,
    val sessions: Long,
    val seconds: Long,
    val isCustom: Boolean,
)

data class StatusGroup(
    val label: String,
    val statuses: List<RoomStatusItem>,
)

sealed class StatusDraftResult {
    data class Valid(val label: String, val emoji: String, val groupLabel: String) : StatusDraftResult()
    data class Invalid(val error: String) : StatusDraftResult()
}

data class LifeStatusDef(
    val key: String,
    val icon: String,
    val label: String,
    val effect: String,
    val tip: String,
    val strMod: Int = 0,
    val spdMod: Int = 0,
    val endMod: Int = 0,
    val chaosMod: Int = 0,
    val luckMod: Int = 0,
)

data class DealItem(
    val name: String,
    val price: String,
    val oldPrice: String?,
    val discountPct: Int,
    val note: String,
    val delicious: Boolean = false,
)

data class StoreDealSnapshot(
    val id: String,
    val label: String,
    val validity: String,
    val items: List<DealItem>,
)

data class ReleaseNoteEntry(val version: String, val changes: List<String>)

object StudioCatalog {
    val APP_VERSION: String
        get() = com.example.BuildConfig.VERSION_NAME
    const val REQUIRED_SLEEP_MINUTES = 480
    const val WATER_DAILY_GOAL = 8
    const val MIN_TOP_REACTIONS = 10
    const val START_BUCKS = 400
    const val BAILOUT_BUCKS = 100

    val QUICK_EMOJIS = listOf("😂", "🔥", "❤️", "😭", "🍺", "🎉", "😎", "👀", "💎", "🎶", "💀", "🙌")

    val BUILTIN_STATIONS: List<RadioStation> = listOf(
        RadioStation(
            id = "somafm-christmas-lounge",
            name = "SomaFM Christmas Lounge",
            category = RadioCategory.AMBIENT,
            genre = RadioGenre.LOFI,
            streamUrl = "https://ice1.somafm.com/christmas-256-mp3",
            source = "somafm.com (North Pole)",
            country = "Christmas",
            flag = "🎄",
            tagline = "Chilled holiday grooves & cozy winter lounge tracks",
            moods = listOf(RadioMood.CHRISTMAS, RadioMood.LATE_NIGHT, RadioMood.FOCUS),
        ),
        RadioStation(
            id = "181-christmas-classics",
            name = "181.FM Christmas Classics",
            category = RadioCategory.MUSIC,
            genre = RadioGenre.POP,
            streamUrl = "https://listen.181fm.com/181-xtraditional_128k.mp3",
            source = "181.fm (Holiday)",
            country = "Christmas",
            flag = "🎅",
            tagline = "Timeless traditional Christmas classics & warm holiday carols",
            moods = listOf(RadioMood.CHRISTMAS),
        ),
        RadioStation(
            id = "181-christmas-mix",
            name = "181.FM Christmas Mix",
            category = RadioCategory.MUSIC,
            genre = RadioGenre.POP,
            streamUrl = "https://listen.181fm.com/181-xmix_128k.mp3",
            source = "181.fm (Holiday)",
            country = "Christmas",
            flag = "🎁",
            tagline = "Nonstop holiday hits — classic favorites & festive pop",
            moods = listOf(RadioMood.CHRISTMAS, RadioMood.ENERGY),
        ),
        RadioStation(
            id = "181-christmas-jazz",
            name = "181.FM Christmas Smooth Jazz",
            category = RadioCategory.MUSIC,
            genre = RadioGenre.JAZZ,
            streamUrl = "https://listen.181fm.com/181-xsmooth_128k.mp3",
            source = "181.fm (Holiday)",
            country = "Christmas",
            flag = "❄️",
            tagline = "Fireside winter sax, cozy jazz standards & snowy nights",
            moods = listOf(RadioMood.CHRISTMAS, RadioMood.LATE_NIGHT),
        ),
        RadioStation(
            id = "181-christmas-rock",
            name = "181.FM Christmas Rock",
            category = RadioCategory.MUSIC,
            genre = RadioGenre.ROCK,
            streamUrl = "https://listen.181fm.com/181-xrock_128k.mp3",
            source = "181.fm (Holiday)",
            country = "Christmas",
            flag = "🎸",
            tagline = "High-voltage festive guitar riffs & Christmas rock anthems",
            moods = listOf(RadioMood.CHRISTMAS, RadioMood.ENERGY),
        ),
        RadioStation(
            id = "listen-moe",
            name = "LISTEN.moe — J-pop & anime",
            category = RadioCategory.MUSIC,
            genre = RadioGenre.POP,
            streamUrl = "https://listen.moe/fallback",
            source = "listen.moe (Japan)",
            country = "Japan",
            flag = "🇯🇵",
            tagline = "Non-stop anime OPs, J-pop & Tokyo idol hits",
            moods = listOf(RadioMood.JAPAN, RadioMood.ENERGY),
        ),
        RadioStation(
            id = "japan-hits",
            name = "Asia DREAM Radio — Japan Hits",
            category = RadioCategory.MUSIC,
            genre = RadioGenre.POP,
            streamUrl = "https://kathy.torontocast.com:3330/stream",
            source = "asiadreamradio.com (Japan)",
            country = "Japan",
            flag = "🇯🇵",
            tagline = "Chart-topping Japanese pop & city sounds",
            moods = listOf(RadioMood.JAPAN),
        ),
        RadioStation(
            id = "jpop-powerplay",
            name = "J-Pop Powerplay",
            category = RadioCategory.MUSIC,
            genre = RadioGenre.POP,
            streamUrl = "https://kathy.torontocast.com:3560/stream",
            source = "asiadreamradio.com (Japan)",
            country = "Japan",
            flag = "🇯🇵",
            tagline = "High-rotation J-pop bangers all day",
            moods = listOf(RadioMood.JAPAN, RadioMood.ENERGY),
        ),
        RadioStation(
            id = "chillhop",
            name = "FluxFM Chillhop",
            category = RadioCategory.MUSIC,
            genre = RadioGenre.LOFI,
            streamUrl = "https://streams.fluxfm.de/Chillhop/mp3-128/streams.fluxfm.de/",
            source = "fluxfm.de",
            country = "Germany",
            flag = "🇩🇪",
            tagline = "Dusty lo-fi hip-hop & jazzy study beats",
            moods = listOf(RadioMood.LATE_NIGHT, RadioMood.FOCUS),
        ),
        RadioStation(
            id = "kexp",
            name = "KEXP Seattle",
            category = RadioCategory.MUSIC,
            genre = RadioGenre.ROCK,
            streamUrl = "https://kexp-mp3-128.streamguys1.com/kexp128.mp3",
            source = "kexp.org",
            country = "USA",
            flag = "🇺🇸",
            tagline = "Listener-powered indie, alternative & live sessions",
            moods = listOf(RadioMood.ENERGY),
        ),
        RadioStation(
            id = "nightride",
            name = "Nightride FM — synthwave",
            category = RadioCategory.MUSIC,
            genre = RadioGenre.ELECTRONIC,
            streamUrl = "https://stream.nightride.fm/nightride.mp3",
            source = "nightride.fm",
            country = "Global",
            flag = "🌆",
            tagline = "Outrun, cyberpunk & midnight neon synthwave",
            moods = listOf(RadioMood.LATE_NIGHT, RadioMood.ENERGY),
        ),
        RadioStation(
            id = "swiss-jazz",
            name = "Radio Swiss Jazz",
            category = RadioCategory.MUSIC,
            genre = RadioGenre.JAZZ,
            streamUrl = "https://stream.srg-ssr.ch/m/rsj/mp3_128",
            source = "radioswissjazz.ch",
            country = "Switzerland",
            flag = "🇨🇭",
            tagline = "Ad-free classic jazz, soul & swing",
            moods = listOf(RadioMood.LATE_NIGHT, RadioMood.FOCUS),
        ),
        RadioStation(
            id = "swiss-pop",
            name = "Radio Swiss Pop",
            category = RadioCategory.MUSIC,
            genre = RadioGenre.POP,
            streamUrl = "https://stream.srg-ssr.ch/m/rsp/mp3_128",
            source = "radioswisspop.ch",
            country = "Switzerland",
            flag = "🇨🇭",
            tagline = "Zero-talk curated pop hits from across the decades",
            moods = listOf(RadioMood.ENERGY),
        ),
        RadioStation(
            id = "comercial",
            name = "Rádio Comercial",
            category = RadioCategory.MUSIC,
            genre = RadioGenre.POP,
            streamUrl = "https://stream-icy.bauermedia.pt/comercial.mp3",
            source = "radiocomercial.pt (Portugal)",
            country = "Portugal",
            flag = "🇵🇹",
            tagline = "Portugal's #1 station — top hits & morning laughs",
            moods = listOf(RadioMood.PORTUGAL, RadioMood.ENERGY),
        ),
        RadioStation(
            id = "rfm",
            name = "RFM",
            category = RadioCategory.MUSIC,
            genre = RadioGenre.POP,
            streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/RFMAAC.aac",
            source = "rfm.pt (Portugal)",
            country = "Portugal",
            flag = "🇵🇹",
            tagline = "Só grandes músicas — Portuguese pop & dance hits",
            moods = listOf(RadioMood.PORTUGAL, RadioMood.ENERGY),
        ),
        RadioStation(
            id = "m80",
            name = "M80 Rádio",
            category = RadioCategory.MUSIC,
            genre = RadioGenre.ROCK,
            streamUrl = "https://stream-icy.bauermedia.pt/m80.mp3",
            source = "m80.pt (Portugal)",
            country = "Portugal",
            flag = "🇵🇹",
            tagline = "Iconic 70s, 80s & 90s rock and pop anthems",
            moods = listOf(RadioMood.PORTUGAL, RadioMood.ENERGY),
        ),
        RadioStation(
            id = "cidade-fm",
            name = "Cidade FM",
            category = RadioCategory.MUSIC,
            genre = RadioGenre.POP,
            streamUrl = "https://stream-icy.bauermedia.pt/cidade.mp3",
            source = "cidade.fm (Portugal)",
            country = "Portugal",
            flag = "🇵🇹",
            tagline = "Fresh chart hits, hip-hop & urban beats from Lisbon",
            moods = listOf(RadioMood.PORTUGAL, RadioMood.ENERGY),
        ),
        RadioStation(
            id = "smooth-fm",
            name = "Smooth FM",
            category = RadioCategory.MUSIC,
            genre = RadioGenre.JAZZ,
            streamUrl = "https://stream-icy.bauermedia.pt/smooth.mp3",
            source = "smoothfm.pt (Portugal)",
            country = "Portugal",
            flag = "🇵🇹",
            tagline = "Silky soul, bossa nova & late-night smooth jazz",
            moods = listOf(RadioMood.PORTUGAL, RadioMood.LATE_NIGHT),
        ),
        RadioStation(
            id = "fip",
            name = "FIP Radio France",
            category = RadioCategory.MUSIC,
            genre = RadioGenre.JAZZ,
            streamUrl = "https://icecast.radiofrance.fr/fip-midfi.mp3",
            source = "radiofrance.fr (France)",
            country = "France",
            flag = "🇫🇷",
            tagline = "Cult ad-free eclectic mix — jazz, funk, world & electro",
            moods = listOf(RadioMood.LATE_NIGHT, RadioMood.FOCUS),
        ),
        RadioStation(
            id = "metal-detector",
            name = "SomaFM Metal Detector",
            category = RadioCategory.MUSIC,
            genre = RadioGenre.METAL,
            streamUrl = "https://ice1.somafm.com/metal-128-mp3",
            source = "somafm.com",
            country = "USA",
            flag = "🇺🇸",
            tagline = "Black, doom, thrash & heavy riffs from San Francisco",
            moods = listOf(RadioMood.ENERGY),
        ),
        RadioStation(
            id = "lbc",
            name = "LBC",
            category = RadioCategory.TALK,
            genre = RadioGenre.NEWS_TALK,
            streamUrl = "https://media-ice.musicradio.com/LBCUKMP3",
            source = "lbc.co.uk",
            country = "UK",
            flag = "🇬🇧",
            tagline = "Live British call-ins, debates & breaking talk",
            moods = listOf(RadioMood.LAUGHS),
        ),
        RadioStation(
            id = "npr",
            name = "NPR Program Stream",
            category = RadioCategory.TALK,
            genre = RadioGenre.NEWS_TALK,
            streamUrl = "https://npr-ice.streamguys1.com/live.mp3",
            source = "npr.org",
            country = "USA",
            flag = "🇺🇸",
            tagline = "24/7 public radio stories, culture & interviews",
            moods = listOf(RadioMood.LAUGHS),
        ),
        RadioStation(
            id = "bbc-world",
            name = "BBC World Service",
            category = RadioCategory.NEWS,
            genre = RadioGenre.NEWS_TALK,
            streamUrl = "https://stream.live.vc.bbcmedia.co.uk/bbc_world_service",
            source = "bbc.co.uk",
            country = "UK",
            flag = "🇬🇧",
            tagline = "Global headlines, documentaries & world analysis",
            moods = listOf(RadioMood.LAUGHS),
        ),
        RadioStation(
            id = "tsf",
            name = "TSF Rádio Notícias",
            category = RadioCategory.NEWS,
            genre = RadioGenre.NEWS_TALK,
            streamUrl = "https://tsfdirecto.tsf.pt/tsfdirecto.mp3",
            source = "tsf.pt (Portugal)",
            country = "Portugal",
            flag = "🇵🇹",
            tagline = "Notícias ao minuto, desporto e atualidade em Portugal",
            moods = listOf(RadioMood.PORTUGAL, RadioMood.LAUGHS),
        ),
        RadioStation(
            id = "franceinfo",
            name = "franceinfo",
            category = RadioCategory.NEWS,
            genre = RadioGenre.NEWS_TALK,
            streamUrl = "https://icecast.radiofrance.fr/franceinfo-midfi.mp3",
            source = "radiofrance.fr",
            country = "France",
            flag = "🇫🇷",
            tagline = "Continuous French & European breaking news",
            moods = listOf(RadioMood.LAUGHS),
        ),
        RadioStation(
            id = "comedy-club",
            name = "181.FM Comedy Club",
            category = RadioCategory.COMEDY,
            genre = RadioGenre.COMEDY,
            streamUrl = "https://listen.181fm.com/181-comedy_128k.mp3",
            source = "181.fm",
            country = "USA",
            flag = "🇺🇸",
            tagline = "Stand-up sets & classic comedy bits nonstop",
            moods = listOf(RadioMood.LAUGHS),
        ),
        RadioStation(
            id = "talksport",
            name = "talkSPORT",
            category = RadioCategory.SPORTS,
            genre = RadioGenre.SPORTS,
            streamUrl = "https://radio.talksport.com/stream",
            source = "talksport.com",
            country = "UK",
            flag = "🇬🇧",
            tagline = "Live football commentary, transfer talk & sports banter",
            moods = listOf(RadioMood.ENERGY, RadioMood.LAUGHS),
        ),
        RadioStation(
            id = "hoerspiel",
            name = "laut.fm Hörspiel (German)",
            category = RadioCategory.STORIES,
            genre = RadioGenre.NEWS_TALK,
            streamUrl = "https://stream.laut.fm/hoerspiel",
            source = "laut.fm",
            country = "Germany",
            flag = "🇩🇪",
            tagline = "Audio dramas, mysteries & late-night radio plays",
            moods = listOf(RadioMood.LATE_NIGHT),
        ),
        RadioStation(
            id = "drone-zone",
            name = "SomaFM Drone Zone",
            category = RadioCategory.AMBIENT,
            genre = RadioGenre.AMBIENT,
            streamUrl = "https://ice1.somafm.com/dronezone-128-mp3",
            source = "somafm.com",
            country = "USA",
            flag = "🇺🇸",
            tagline = "Atmospheric textures with minimal beats for deep chill",
            moods = listOf(RadioMood.FOCUS, RadioMood.LATE_NIGHT),
        ),
        RadioStation(
            id = "mission-control",
            name = "SomaFM Mission Control",
            category = RadioCategory.AMBIENT,
            genre = RadioGenre.AMBIENT,
            streamUrl = "https://ice1.somafm.com/missioncontrol-128-mp3",
            source = "somafm.com",
            country = "USA",
            flag = "🇺🇸",
            tagline = "Ambient electronica mixed with real NASA mission audio",
            moods = listOf(RadioMood.FOCUS, RadioMood.LATE_NIGHT),
        ),
        RadioStation(
            id = "groove-salad",
            name = "SomaFM Groove Salad",
            category = RadioCategory.AMBIENT,
            genre = RadioGenre.LOFI,
            streamUrl = "https://ice1.somafm.com/groovesalad-128-mp3",
            source = "somafm.com",
            country = "USA",
            flag = "🇺🇸",
            tagline = "Downtempo chillout grooves — internet radio classic",
            moods = listOf(RadioMood.FOCUS, RadioMood.LATE_NIGHT),
        ),
        RadioStation(
            id = "swiss-classic",
            name = "Radio Swiss Classic",
            category = RadioCategory.AMBIENT,
            genre = RadioGenre.AMBIENT,
            streamUrl = "https://stream.srg-ssr.ch/m/rsc_de/mp3_128",
            source = "radioswissclassic.ch",
            country = "Switzerland",
            flag = "🇨🇭",
            tagline = "Pure orchestral & piano masterpieces, zero interruptions",
            moods = listOf(RadioMood.FOCUS),
        ),
        RadioStation(
            id = "plaza",
            name = "Nightwave Plaza — vaporwave",
            category = RadioCategory.WILDCARD,
            genre = RadioGenre.ELECTRONIC,
            streamUrl = "https://radio.plaza.one/mp3",
            source = "plaza.one",
            country = "Global",
            flag = "🌴",
            tagline = "Aesthetic 80s/90s vaporwave & nostalgic mallsoft",
            moods = listOf(RadioMood.LATE_NIGHT, RadioMood.JAPAN),
        ),
        RadioStation(
            id = "rainwave",
            name = "Rainwave — video game music",
            category = RadioCategory.WILDCARD,
            genre = RadioGenre.ELECTRONIC,
            streamUrl = "https://relay.rainwave.cc/all.mp3",
            source = "rainwave.cc",
            country = "Global",
            flag = "🎮",
            tagline = "Iconic RPG, Nintendo & retro video game soundtracks",
            moods = listOf(RadioMood.ENERGY, RadioMood.JAPAN, RadioMood.FOCUS),
        ),
        RadioStation(
            id = "secret-agent",
            name = "SomaFM Secret Agent",
            category = RadioCategory.WILDCARD,
            genre = RadioGenre.JAZZ,
            streamUrl = "https://ice1.somafm.com/secretagent-128-mp3",
            source = "somafm.com",
            country = "USA",
            flag = "🕶️",
            tagline = "Spy lounge jazz & stylish cinematic heist soundtracks",
            moods = listOf(RadioMood.LATE_NIGHT),
        ),
    )

    const val CUSTOM_ACTIVITY_MAX = 40

    val QUICK_STATUS_EMOJIS: List<String> = listOf(
        "✨", "🎮", "🎧", "☕", "🍿", "🍕", "💻", "📚",
        "🏃", "😴", "🎬", "🍺", "🔥", "💬", "💎", "⚔️",
    )

    val ACTIVITY_GROUPS: List<ActivityGroup> = listOf(
        ActivityGroup(
            "Screen time",
            listOf(
                ActivityDef("watching", "Watching videos", "📺"),
                ActivityDef("movies", "Movies & series", "🎬"),
                ActivityDef("music", "Listening to music", "🎵"),
                ActivityDef("podcast", "Podcasts", "🎙️"),
                ActivityDef("gaming", "Gaming", "🎮"),
                ActivityDef("livestream", "Watching a live stream", "🔴"),
                ActivityDef("browsing", "Browsing the web", "🌐"),
                ActivityDef("social", "Social media", "📱"),
                ActivityDef("sports", "Watching sports", "⚽"),
                ActivityDef("doomscrolling", "Doomscrolling", "🌀"),
                ActivityDef("anime", "Watching anime", "🍥"),
                ActivityDef("radio", "Listening to the radio", "📻"),
            ),
        ),
        ActivityGroup(
            "Final Fantasy XIV",
            listOf(
                ActivityDef("ffxiv_mode", "FFXIV Mode (Warrior of Light)", "💎"),
                ActivityDef("ffxiv_dawntrail_caught_up", "Dawntrail Patches: Caught Up!", "🌅"),
                ActivityDef("ffxiv_dawntrail_msq", "Dawntrail MSQ & Patches", "⛵"),
                ActivityDef("ffxiv_stream_hype", "FFXIV Stream Starting Soon Hype", "📣"),
                ActivityDef("ffxiv_raiding", "FFXIV Savage / Ultimate Raiding", "🐉"),
                ActivityDef("ffxiv_glamour", "FFXIV Glamour & Housing", "🪞"),
            ),
        ),
        ActivityGroup(
            "Work & study",
            listOf(
                ActivityDef("big_dick", "Going Big Dick (Locked In)", "⚔️"),
                ActivityDef("working", "Working", "💼"),
                ActivityDef("studying", "Studying", "📚"),
                ActivityDef("coding", "Coding", "💻"),
                ActivityDef("email", "Email", "📧"),
                ActivityDef("meeting", "In a meeting", "🗓️"),
                ActivityDef("jobhunt", "Job hunting", "🧑‍💼"),
                ActivityDef("writing", "Writing", "✍️"),
                ActivityDef("admin", "Paperwork & bills", "🧾"),
                ActivityDef("planning", "Planning a trip", "✈️"),
                ActivityDef("procrastinating", "Procrastinating", "🦥"),
            ),
        ),
        ActivityGroup(
            "Talking",
            listOf(
                ActivityDef("chatting", "Chatting", "💬"),
                ActivityDef("videocall", "Video call", "📹"),
                ActivityDef("phonecall", "On the phone", "📞"),
                ActivityDef("family", "With family", "👨‍👩‍👧"),
                ActivityDef("friends", "With friends", "🧑‍🤝‍🧑"),
                ActivityDef("date", "On a date", "💘"),
                ActivityDef("arguing", "Arguing on the internet", "🤬"),
            ),
        ),
        ActivityGroup(
            "Food & drink",
            listOf(
                ActivityDef("cooking", "Cooking", "🍳"),
                ActivityDef("eating", "Eating", "🍽️"),
                ActivityDef("breakfast", "Having breakfast", "🥐"),
                ActivityDef("snacking", "Snacking", "🍿"),
                ActivityDef("coffee", "Having a coffee", "☕"),
                ActivityDef("drinking", "Having a drink", "🍺"),
                ActivityDef("baking", "Baking", "🧁"),
                ActivityDef("takeaway", "Waiting for a takeaway", "🛵"),
                ActivityDef("groceries", "Grocery shopping", "🛒"),
            ),
        ),
        ActivityGroup(
            "Home",
            listOf(
                ActivityDef("cleaning", "Cleaning", "🧹"),
                ActivityDef("dishes", "Doing the dishes", "🧽"),
                ActivityDef("laundry", "Laundry", "🧺"),
                ActivityDef("tidying", "Tidying up", "🗂️"),
                ActivityDef("fixing", "Fixing something", "🔧"),
                ActivityDef("gardening", "Gardening", "🌱"),
                ActivityDef("pets", "Looking after the pet", "🐾"),
                ActivityDef("bins", "Taking the bins out", "🗑️"),
                ActivityDef("shopping", "Shopping", "🛍️"),
            ),
        ),
        ActivityGroup(
            "Body",
            listOf(
                ActivityDef("sleeping", "Sleeping", "😴"),
                ActivityDef("nap", "Taking a nap", "🛌"),
                ActivityDef("wakingup", "Waking up", "🥱"),
                ActivityDef("shower", "In the shower", "🚿"),
                ActivityDef("toilet", "On the toilet", "🚽"),
                ActivityDef("teeth", "Brushing teeth", "🪥"),
                ActivityDef("gettingready", "Getting ready", "🪞"),
                ActivityDef("gym", "At the gym", "🏋️"),
                ActivityDef("running", "Running", "🏃"),
                ActivityDef("walking", "Going for a walk", "🚶"),
                ActivityDef("cycling", "Cycling", "🚴"),
                ActivityDef("swimming", "Swimming", "🏊"),
                ActivityDef("football", "Playing football", "🥅"),
                ActivityDef("stretching", "Stretching", "🤸"),
                ActivityDef("haircut", "Getting a haircut", "💈"),
                ActivityDef("doctor", "At the doctor", "🩺"),
                ActivityDef("sick", "Being ill", "🤒"),
                ActivityDef("hungover", "Hungover", "🥴"),
            ),
        ),
        ActivityGroup(
            "Out and about",
            listOf(
                ActivityDef("commuting", "Commuting", "🚆"),
                ActivityDef("driving", "Driving", "🚗"),
                ActivityDef("errands", "Running errands", "🏃‍♂️"),
                ActivityDef("cafe", "At a café", "🥤"),
                ActivityDef("pub", "At the pub", "🍻"),
                ActivityDef("restaurant", "At a restaurant", "🍝"),
                ActivityDef("cinema", "At the cinema", "🎟️"),
                ActivityDef("concert", "At a concert", "🎤"),
                ActivityDef("party", "At a party", "🥳"),
                ActivityDef("travelling", "Travelling", "🧳"),
                ActivityDef("beach", "At the beach", "🏖️"),
                ActivityDef("outside", "Outside, touching grass", "🌳"),
            ),
        ),
        ActivityGroup(
            "Mind & hobbies",
            listOf(
                ActivityDef("reading", "Reading", "📖"),
                ActivityDef("news", "Reading the news", "📰"),
                ActivityDef("creating", "Creating & editing", "🎨"),
                ActivityDef("instrument", "Playing an instrument", "🎸"),
                ActivityDef("singing", "Singing", "🎶"),
                ActivityDef("dancing", "Dancing", "💃"),
                ActivityDef("photography", "Taking photos", "📷"),
                ActivityDef("boardgames", "Board games", "🎲"),
                ActivityDef("meditating", "Meditating", "🧘"),
                ActivityDef("thinking", "Thinking about life", "💭"),
                ActivityDef("daydreaming", "Daydreaming", "☁️"),
                ActivityDef("praying", "Praying", "🙏"),
                ActivityDef("learning", "Learning something new", "🧠"),
                ActivityDef("smoking", "Smoke break", "🚬"),
                ActivityDef("nothing", "Doing absolutely nothing", "🫥"),
                ActivityDef("break", "Taking a break", "☕"),
            ),
        ),
    )

    val ALL_ACTIVITIES: List<ActivityDef> = ACTIVITY_GROUPS.flatMap { it.activities }

    val DEFAULT_ROOM_STATUSES: List<RoomStatusItem> = ACTIVITY_GROUPS
        .flatMap { group ->
            group.activities.map { activity ->
                RoomStatusItem(
                    id = activity.id,
                    label = activity.label,
                    emoji = activity.emoji,
                    groupLabel = group.label,
                    sortOrder = 0,
                    removed = false,
                )
            }
        }
        .mapIndexed { index, item ->
            item.copy(sortOrder = (index + 1) * 10)
        }

    fun activityOf(id: String): ActivityDef =
        ALL_ACTIVITIES.find { it.id == id } ?: ActivityDef(id, id, "✨")

    fun activityOf(id: String, catalog: List<RoomStatusItem>): ActivityDef {
        catalog.find { it.id == id }?.let { return ActivityDef(it.id, it.label, it.emoji) }
        return activityOf(id)
    }

    private val DIACRITIC_REGEX = Regex("\\p{Mn}+")

    fun normalizeStatusSearch(value: String): String {
        val decomposed = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
        return DIACRITIC_REGEX.replace(decomposed, "").lowercase(java.util.Locale.ROOT).trim()
    }

    fun groupRoomStatuses(statuses: List<RoomStatusItem>): List<StatusGroup> {
        val active = statuses
            .filter { !it.removed }
            .sortedWith(compareBy<RoomStatusItem> { it.sortOrder }.thenBy { it.label.lowercase(java.util.Locale.ROOT) })
        val grouped = LinkedHashMap<String, MutableList<RoomStatusItem>>()
        active.forEach { item ->
            val key = item.groupLabel.trim().ifBlank { "Custom" }
            grouped.getOrPut(key) { mutableListOf() }.add(item)
        }
        return grouped.entries.map { (label, items) -> StatusGroup(label, items) }
    }

    fun filterRoomStatuses(statuses: List<RoomStatusItem>, query: String): List<RoomStatusItem> {
        val active = statuses
            .filter { !it.removed }
            .sortedWith(compareBy<RoomStatusItem> { it.sortOrder }.thenBy { it.label.lowercase(java.util.Locale.ROOT) })
        val q = normalizeStatusSearch(query)
        val rawTrimmed = query.trim()
        if (q.isEmpty() && rawTrimmed.isEmpty()) return active
        return active.filter { s ->
            (q.isNotEmpty() && (
                normalizeStatusSearch(s.label).contains(q) ||
                    normalizeStatusSearch(s.id).contains(q) ||
                    normalizeStatusSearch(s.groupLabel).contains(q)
                )) || (rawTrimmed.isNotEmpty() && s.emoji.contains(rawTrimmed))
        }
    }

    fun findExactStatusMatch(statuses: List<RoomStatusItem>, query: String): RoomStatusItem? {
        val q = normalizeStatusSearch(query)
        if (q.isEmpty()) return null
        return statuses.firstOrNull {
            !it.removed && (normalizeStatusSearch(it.label) == q || normalizeStatusSearch(it.id) == q)
        }
    }

    fun rankFrequentStatuses(
        stats: List<RemoteActivityStat>,
        userId: String,
        catalog: List<RoomStatusItem>,
        limit: Int = 6,
    ): List<FrequentStatusItem> {
        val catalogById = catalog.associateBy { it.id }
        return stats
            .filter { row ->
                if (row.userId != userId || row.sessions <= 0L) return@filter false
                val entry = catalogById[row.activity]
                !(entry != null && entry.removed)
            }
            .sortedWith(
                compareByDescending<RemoteActivityStat> { it.sessions }
                    .thenByDescending { it.seconds }
                    .thenBy { it.activity },
            )
            .take(limit)
            .map { row ->
                val act = activityOf(row.activity, catalog)
                FrequentStatusItem(
                    id = act.id,
                    label = act.label,
                    emoji = act.emoji,
                    sessions = row.sessions,
                    seconds = row.seconds,
                    isCustom = !catalogById.containsKey(row.activity),
                )
            }
    }

    fun makeStatusId(label: String, existingIds: Set<String>): String {
        val base = label.trim().take(CUSTOM_ACTIVITY_MAX)
        if (base !in existingIds) return base
        for (n in 2 until 1000) {
            val suffix = " ($n)"
            val candidate = base.take((CUSTOM_ACTIVITY_MAX - suffix.length).coerceAtLeast(1)) + suffix
            if (candidate !in existingIds) return candidate
        }
        return base.take(CUSTOM_ACTIVITY_MAX)
    }

    fun validateStatusDraft(label: String, emoji: String, groupLabel: String): StatusDraftResult {
        val cleanLabel = label.trim()
        val cleanEmoji = emoji.trim().ifBlank { "✨" }
        val cleanGroup = groupLabel.trim().ifBlank { "Custom" }
        if (cleanLabel.isEmpty()) return StatusDraftResult.Invalid("Enter a status label.")
        if (cleanLabel.length > CUSTOM_ACTIVITY_MAX) {
            return StatusDraftResult.Invalid("Status label must be $CUSTOM_ACTIVITY_MAX characters or less.")
        }
        if (cleanEmoji.length > 16) return StatusDraftResult.Invalid("Emoji must be 16 characters or less.")
        if (cleanGroup.length > 40) return StatusDraftResult.Invalid("Category must be 40 characters or less.")
        return StatusDraftResult.Valid(cleanLabel, cleanEmoji, cleanGroup)
    }

    fun formatCompactClock(totalSeconds: Long): String {
        val s = totalSeconds.coerceAtLeast(0L)
        val hours = s / 3600L
        val mins = (s % 3600L) / 60L
        val secs = s % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(java.util.Locale.US, hours, mins, secs)
        } else {
            "%02d:%02d".format(java.util.Locale.US, mins, secs)
        }
    }

    private val COOKING_STAGES = listOf(
        StageLine(0, "🔪", "Mise en place: chopping with suspicious confidence"),
        StageLine(5, "🧅", "Onions are in. Tears are normal"),
        StageLine(12, "🔥", "Things are sizzling. Smoke alarm on standby"),
        StageLine(25, "🥘", "Simmering. Tasting it \"just to check\", again"),
        StageLine(40, "👨‍🍳", "Plating up like it's a cooking show final"),
        StageLine(60, "🍽️", "Slow roast or disaster. Either way: respect"),
    )

    private val LOCKED_IN_STAGES = listOf(
        StageLine(0, "⚔️", "Cooldowns popped. Dead serious, no backing down"),
        StageLine(5, "🔥", "Locked in — zero distractions, full send"),
        StageLine(15, "💪", "Unstoppable momentum in the studio"),
        StageLine(30, "👑", "Half an hour deep. Parsing 99s in real life"),
        StageLine(60, "🏆", "One hour of pure focus. Legendary raid-boss stamina"),
    )

    private val FFXIV_STAGES = listOf(
        StageLine(0, "💎", "Attuned to the Aetheryte — crystal resonance online"),
        StageLine(10, "🌅", "Cruising through Tural & Dawntrail vibes, zero wipes"),
        StageLine(30, "⚔️", "Limit Break bar filled — Warrior of Light locked in"),
        StageLine(60, "🐉", "One hour deep in Eorzea. Parsing gold in spirit"),
    )

    fun statusCommentary(activityId: String, elapsedSeconds: Long): StageLine? {
        val minutes = (elapsedSeconds / 60).toInt()
        return when {
            activityId == "cooking" -> COOKING_STAGES.lastOrNull { minutes >= it.fromMinutes }
            activityId == "big_dick" || activityId == "locked_in" -> LOCKED_IN_STAGES.lastOrNull { minutes >= it.fromMinutes }
            activityId == "ffxiv_dawntrail_caught_up" ->
                if (minutes >= 60) StageLine(60, "👑", "Dawntrail patches caught up — basking in endgame drip")
                else StageLine(0, "🌅", "Dawntrail patches: 100% caught up and ready!")
            activityId == "ffxiv_stream_hype" ->
                if (minutes >= 10) StageLine(10, "🔥", "LIMIT BREAK III HYPE! FFXIV stream imminent!")
                else StageLine(0, "📣", "FFXIV Stream Starting Soon — hype meter charging!")
            activityId.startsWith("ffxiv_") -> FFXIV_STAGES.lastOrNull { minutes >= it.fromMinutes }
            else -> null
        }
    }

    val LIFE_STATUSES: List<LifeStatusDef> = listOf(
        LifeStatusDef("hydrated", "💧", "Hydrated", "+5 Endurance", "Had water — lasts longer.", endMod = 5),
        LifeStatusDef("refueled", "🥨", "Refueled", "+5 Speed", "A snack keeps the pace crisp.", spdMod = 5),
        LifeStatusDef("good_vibes", "🍻", "Good Vibes", "+4 Luck", "A cheers lifts the room.", luckMod = 4),
        LifeStatusDef("caffeinated", "☕", "Caffeinated", "+5 Speed, +2 Str", "Coffee buff active.", spdMod = 5, strMod = 2),
        LifeStatusDef("well_fed", "🍝", "Well Fed", "+6 Endurance", "Proper meal armor.", endMod = 6),
        LifeStatusDef("fresh_air", "🌿", "Fresh Air", "+3 Luck, +3 End", "Walked outside briefly.", luckMod = 3, endMod = 3),
        LifeStatusDef("post_work", "🎉", "Post-Work", "+6 Chaos, +3 Luck", "Clocked out. Wild card.", chaosMod = 6, luckMod = 3),
        LifeStatusDef("sleep_debt", "😴", "Sleep Debt", "-4 Spd, -3 Str", "Short on sleep.", spdMod = -4, strMod = -3),
    )

    val SUPERMARKET_DEALS: List<StoreDealSnapshot> = listOf(
        StoreDealSnapshot(
            id = "intermarche",
            label = "Intermarché",
            validity = "17 a 24 dez",
            items = listOf(
                DealItem("Vinho DOC Palmela Tarelha 0,75 L", "1,99 €", "4,99 €", 60, "Baixa forte no folheto"),
                DealItem("Azeite Oliveira da Serra Ouro 0,75 L", "4,99 €", "12,09 €", 58, "Abaixo do preço recente"),
                DealItem("Cerveja Super Bock Mini 20x25 cl", "9,99 €", "19,99 €", 50, "Metade do PVPR"),
                DealItem("Postas de Bacalhau Riberalves 1 kg", "14,79 €", "23,09 €", 35, "Congelado, bom preço/kg"),
                DealItem("Bombons Ferrero Rocher 16 un", "4,99 €", null, 25, "Especial fim de semana", delicious = true),
            ),
        ),
        StoreDealSnapshot(
            id = "continente",
            label = "Continente",
            validity = "18 a 21 dez",
            items = listOf(
                DealItem("Azeite Oliveira da Serra Selecionado 750 ml", "3,59 €", "14,04 €", 74, "No piso recente"),
                DealItem("Couve Portuguesa / Penca", "0,99 €/kg", "1,99 €/kg", 50, "Desconto direto"),
                DealItem("Vinho Monte Velho Alentejo 75 cl", "2,99 €", "5,99 €", 50, "Tinto, Branco ou Rosé"),
                DealItem("Cerveja Sagres Mini 30x25 cl", "14,35 €", "28,99 €", 50, "Pack 30 minis"),
                DealItem("Panettone Pistácio / Tiramisu 750 g", "7,19 €", "8,49 €", 15, "Sobremesa festiva", delicious = true),
            ),
        ),
        StoreDealSnapshot(
            id = "lidl",
            label = "Lidl",
            validity = "18 a 27 dez",
            items = listOf(
                DealItem("Pastilhas Finish Ultimate Plus 51 un", "10,99 €", "29,98 €", 63, "0,22 €/un — grande descida"),
                DealItem("Azeite Gallo Virgem Subtil 750 ml", "3,79 €", "7,99 €", 52, "Ótimo intervalo recente"),
                DealItem("Super Bock Mini 20x25 cl", "9,99 €", "19,99 €", 50, "-50% PVPR"),
                DealItem("Tâmaras Medjoul Deluxe 180 g", "1,79 €", "2,99 €", 40, "Snack doce em destaque", delicious = true),
                DealItem("Chocolate Lindt Lindor Leite 200 g", "6,99 €", "10,99 €", 36, "Poupança de 4 €", delicious = true),
            ),
        ),
        StoreDealSnapshot(
            id = "pingo_doce",
            label = "Pingo Doce",
            validity = "18 a 27 dez",
            items = listOf(
                DealItem("Bombons Merci 250 g", "4,99 €", "10,69 €", 53, "Mais de metade do preço", delicious = true),
                DealItem("Lareira Elétrica Kikasa 2000 W", "39,99 €", "69,99 €", 43, "Secção aquecimento"),
                DealItem("Couve Portuguesa a Granel", "0,99 €/kg", "1,49 €/kg", 34, "Corte nos legumes"),
                DealItem("Pastel de Nata Gourmet 70 g", "0,69 €/un", "0,89 €/un", 22, "Padaria quentinha", delicious = true),
                DealItem("Bacalhau Graúdo Noruega", "19,99 €/kg", "24,99 €/kg", 20, "Desce 5 €/kg"),
            ),
        ),
    )

    val RELEASE_NOTES: List<ReleaseNoteEntry> = listOf(
        ReleaseNoteEntry(
            version = "5.10",
            changes = listOf(
                "Swipe left and right to switch smoothly between Home, Radio, Chat, Lounge, and Rumble screens.",
                "Added persistent changelog visible before downloading updates, in a What's New popup after updating, and anytime in App Updates & Settings.",
                "Automated changelog generation bundled into every APK build and GitHub Release.",
            ),
        ),
        ReleaseNoteEntry(
            version = "5.9",
            changes = listOf(
                "Added Going Big Dick and I'm Pissed split soundboard buttons with clip pickers above the studio player.",
                "Synced live room-wide soundboard audio playback and toast banners across connected devices.",
            ),
        ),
        ReleaseNoteEntry(
            version = "5.8",
            changes = listOf(
                "Improved big-screen video playback synchronization, auto-advance handling, and one-tap resync controls.",
                "Hardened background room sync and notification delivery for soundboard and room updates.",
            ),
        ),
        ReleaseNoteEntry(
            version = "5.7",
            changes = listOf(
                "Added automatic in-app APK update checks, header update badges, download progress, and one-tap installation.",
                "Added notification inbox, snooze/mute controls, and persistent foreground room monitor protection.",
            ),
        ),
        ReleaseNoteEntry(
            version = "5.6",
            changes = listOf(
                "Native Android studio port of Big Dick Radio (Together On Air) built with Kotlin & Jetpack Compose.",
                "Live HTTPS radio streaming across 35 built-in stations (Portugal Live, Christmas FM, Japan & Anime, Deep Focus, Talk & News) with shuffle, favorites, sleep timer, and custom station support.",
                "Watch Queue with voting, sorting, reaction bursts (10+ hall of fame), Live Chat, Recommendations, Lounge status timers, Beer Cheers overlay, Water/Meals/Sleep tracking, Portugal Supermarket Deals, and Radio Rumble Arena.",
            ),
        ),
        ReleaseNoteEntry(
            version = "5.5",
            changes = listOf(
                "Mobile & tablet quick bar for Xmas, FFXIV & Party modes.",
                "Improved idle player slate, status play-by-play lines, and compact responsive cards.",
            ),
        ),
    )

    fun formatClock(totalSeconds: Long): String {
        val s = totalSeconds.coerceAtLeast(0)
        val hours = s / 3600
        val mins = (s % 3600) / 60
        val secs = s % 60
        return if (hours > 0) "%02d:%02d:%02d".format(hours, mins, secs)
        else "%02d:%02d".format(mins, secs)
    }

    fun formatFullClock(totalSeconds: Long): String {
        val s = totalSeconds.coerceAtLeast(0)
        val hours = s / 3600
        val mins = (s % 3600) / 60
        val secs = s % 60
        return "%02d:%02d:%02d".format(hours, mins, secs)
    }

    fun formatDuration(totalSeconds: Long): String {
        val s = totalSeconds.coerceAtLeast(0)
        val hours = s / 3600
        val mins = (s % 3600) / 60
        return when {
            hours > 0 -> "${hours}h ${"%02d".format(mins)}m"
            mins > 0 -> "${mins}m"
            else -> "${s}s"
        }
    }

    fun computeSleepMinutes(bedHhMm: String, wakeHhMm: String): Int? {
        val bed = parseClockMinutes(bedHhMm) ?: return null
        val wake = parseClockMinutes(wakeHhMm) ?: return null
        val raw = (wake - bed + 1440) % 1440
        return if (raw == 0) null else raw
    }

    private fun parseClockMinutes(text: String): Int? {
        val parts = text.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    fun sleepVerdict(rafaelMin: Int?, texasMin: Int?): String? {
        if (rafaelMin == null || texasMin == null) return null
        val diff = kotlin.math.abs(rafaelMin - texasMin)
        if (diff >= 90) {
            val winner = if (rafaelMin > texasMin) "rafael967" else "texas"
            val loser = if (rafaelMin > texasMin) "texas" else "rafael967"
            return "🏆 Sleep Gap: $winner slept ${diff / 60}h ${diff % 60}m more than $loser — one is hibernating, the other runs on fumes."
        }
        val rDef = REQUIRED_SLEEP_MINUTES - rafaelMin
        val tDef = REQUIRED_SLEEP_MINUTES - texasMin
        if (rDef >= 60 && tDef >= 60) {
            return "🧟 Synced Sleep Debt: both of you are running short today. Call it earlier tonight."
        }
        if (rDef <= -45 && tDef <= -45) {
            return "🐻 Hibernation Duo: both of you banked a proper sleep surplus."
        }
        return "🌙 Synced Schedules: practically matching sleep timers tonight."
    }
}
