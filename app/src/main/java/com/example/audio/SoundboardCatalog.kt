package com.example.audio

import kotlin.random.Random

enum class SoundboardKind(val key: String) {
    BIG_DICK("big_dick"),
    IM_PISSED("im_pissed"),
    GOOD_MORNING("good_morning"),
}

data class SoundboardClip(
    val id: String,
    val label: String,
    val quote: String,
    val emoji: String,
    val assetPath: String,
    val kind: SoundboardKind,
)

/**
 * 1:1 mirror of the web app's "Going Big Dick" (13 clips), "I'm Pissed" (22 clips),
 * and "Good Morning" Howard Stern (9 clips) soundboard catalogs, backed by the bundled
 * MP3s in `assets/sounds/`.
 */
object SoundboardCatalog {
    const val BIG_DICK_VOLUME = 0.82f
    const val IM_PISSED_VOLUME = 0.85f
    const val GOOD_MORNING_VOLUME = 0.85f

    val BIG_DICK_CLIPS: List<SoundboardClip> = listOf(
        SoundboardClip(
            id = "never-stop-going-big-dick",
            label = "Never Stop Going Big Dick",
            quote = "You never stop going big dick.",
            emoji = "⚔️",
            assetPath = "sounds/big-dick/never-stop-going-big-dick.mp3",
            kind = SoundboardKind.BIG_DICK,
        ),
        SoundboardClip(
            id = "going-big-dick",
            label = "Going Big Dick",
            quote = "Going big dick!",
            emoji = "🔥",
            assetPath = "sounds/big-dick/going-big-dick.mp3",
            kind = SoundboardKind.BIG_DICK,
        ),
        SoundboardClip(
            id = "big-dick",
            label = "Big Dick!",
            quote = "Big dick!",
            emoji = "💥",
            assetPath = "sounds/big-dick/big-dick.mp3",
            kind = SoundboardKind.BIG_DICK,
        ),
        SoundboardClip(
            id = "ya-boy-big-dick",
            label = "Ya Boy Asmongold",
            quote = "Sup y'all, it's me, it's ya boy Asmongold — you never stop going big dick.",
            emoji = "👑",
            assetPath = "sounds/big-dick/ya-boy-big-dick.mp3",
            kind = SoundboardKind.BIG_DICK,
        ),
        SoundboardClip(
            id = "big-dick-arena",
            label = "Bloodlust Arena Echo",
            quote = "You never stop going BIG DICK!",
            emoji = "🏟️",
            assetPath = "sounds/big-dick/big-dick-arena.mp3",
            kind = SoundboardKind.BIG_DICK,
        ),
        SoundboardClip(
            id = "big-dick-stutter",
            label = "DJ Stutter Drop",
            quote = "Big— Big— Going big dick!",
            emoji = "🎛️",
            assetPath = "sounds/big-dick/big-dick-stutter.mp3",
            kind = SoundboardKind.BIG_DICK,
        ),
        SoundboardClip(
            id = "big-dick-serious",
            label = "Dead Serious Cut",
            quote = "You never stop going... BIG DICK.",
            emoji = "🗿",
            assetPath = "sounds/big-dick/big-dick-serious.mp3",
            kind = SoundboardKind.BIG_DICK,
        ),
        SoundboardClip(
            id = "lets-go-big-dick",
            label = "Okay, Let's Go Big Dick",
            quote = "Okay, let's go, big dick.",
            emoji = "🚀",
            assetPath = "sounds/big-dick/lets-go-big-dick.mp3",
            kind = SoundboardKind.BIG_DICK,
        ),
        SoundboardClip(
            id = "big-dick-double",
            label = "Big Dick, Big Dick",
            quote = "Big dick, big dick.",
            emoji = "⚡",
            assetPath = "sounds/big-dick/big-dick-double.mp3",
            kind = SoundboardKind.BIG_DICK,
        ),
        SoundboardClip(
            id = "big-dick-lets-go-kill",
            label = "Let's Go Guys!",
            quote = "Big dick! Let's go, let's go guys, let's go kill!",
            emoji = "🏆",
            assetPath = "sounds/big-dick/big-dick-lets-go-kill.mp3",
            kind = SoundboardKind.BIG_DICK,
        ),
        SoundboardClip(
            id = "big-dicking-time",
            label = "It's Big-Dicking Time",
            quote = "It's big-dicking time! Let's go!",
            emoji = "🛡️",
            assetPath = "sounds/big-dick/big-dicking-time.mp3",
            kind = SoundboardKind.BIG_DICK,
        ),
        SoundboardClip(
            id = "big-dick-full-chant",
            label = "Big Dick Chant (Full)",
            quote = "Okay, let's go big dick, big dick, big dick, big dick! Let's go!",
            emoji = "📣",
            assetPath = "sounds/big-dick/big-dick-full-chant.mp3",
            kind = SoundboardKind.BIG_DICK,
        ),
        SoundboardClip(
            id = "everybody-move-in-big-dick",
            label = "Everybody Move In!",
            quote = "Everybody move in! It's big-dicking time!",
            emoji = "🪖",
            assetPath = "sounds/big-dick/everybody-move-in-big-dick.mp3",
            kind = SoundboardKind.BIG_DICK,
        ),
    )

    val IM_PISSED_CLIPS: List<SoundboardClip> = listOf(
        SoundboardClip(
            id = "are-you-crazy",
            label = "Are You Crazy?",
            quote = "Are you crazy?",
            emoji = "🤪",
            assetPath = "sounds/im-pissed/are-you-crazy.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "you-are-fucking",
            label = "You Are Fucking!",
            quote = "You fucking — you are fucking!",
            emoji = "😤",
            assetPath = "sounds/im-pissed/you-are-fucking.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "you-fucking-fucking-you-bloody",
            label = "Fucking You, Bloody!",
            quote = "You fucking, fucking you, bloody!",
            emoji = "🤬",
            assetPath = "sounds/im-pissed/you-fucking-fucking-you-bloody.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "fuck-you-bloody",
            label = "Fuck You Bloody!",
            quote = "Fuck you bloody!",
            emoji = "💢",
            assetPath = "sounds/im-pissed/fuck-you-bloody.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "bastard-bitch",
            label = "Bastard Bitch!",
            quote = "Bastard bitch!",
            emoji = "🔥",
            assetPath = "sounds/im-pissed/bastard-bitch.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "fuck-you-fuck-you",
            label = "Fuck You, Fuck You!",
            quote = "Fuck you! Fuck you!",
            emoji = "🖕",
            assetPath = "sounds/im-pissed/fuck-you-fuck-you.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "bloody-fuck-you-bloody",
            label = "Bloody Fuck You Bloody!",
            quote = "Bloody fuck you bloody!",
            emoji = "💥",
            assetPath = "sounds/im-pissed/bloody-fuck-you-bloody.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "fucking-mother-bloody-fuck-bitch",
            label = "Mother Bloody Fuck Bitch!",
            quote = "Fucking mother bloody fuck bitch!",
            emoji = "🌋",
            assetPath = "sounds/im-pissed/fucking-mother-bloody-fuck-bitch.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "bitch-you-bloody-fuck-you",
            label = "Bitch You, Bloody Fuck You!",
            quote = "Bitch you! Bloody fuck you, you!",
            emoji = "😡",
            assetPath = "sounds/im-pissed/bitch-you-bloody-fuck-you.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "fucking-bloody-bastard",
            label = "Fucking Bloody Bastard!",
            quote = "Fucking bloody bastard!",
            emoji = "⚡",
            assetPath = "sounds/im-pissed/fucking-bloody-bastard.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "bhenchod-bloody",
            label = "Bhenchod Bloody!",
            quote = "Bhenchod bloody!",
            emoji = "🌶️",
            assetPath = "sounds/im-pissed/bhenchod-bloody.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "bhenchod-you",
            label = "Bhenchod You!",
            quote = "Bhenchod you!",
            emoji = "🧨",
            assetPath = "sounds/im-pissed/bhenchod-you.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "you-blunder",
            label = "You Blunder!",
            quote = "You blunder!",
            emoji = "🤡",
            assetPath = "sounds/im-pissed/you-blunder.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "bloody-no",
            label = "Bloody NO!",
            quote = "Bloody NO!",
            emoji = "🚫",
            assetPath = "sounds/im-pissed/bloody-no.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "bloody-fucking",
            label = "Bloody Fucking!",
            quote = "Bloody fucking!",
            emoji = "💨",
            assetPath = "sounds/im-pissed/bloody-fucking.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "why-you-fuck-me",
            label = "Why You Fuck Me?!",
            quote = "Why you fuck me, I fuck you bloody!",
            emoji = "🫵",
            assetPath = "sounds/im-pissed/why-you-fuck-me.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "bloody-bastard",
            label = "Bloody Bastard!",
            quote = "Bloody bastard!",
            emoji = "😠",
            assetPath = "sounds/im-pissed/bloody-bastard.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "fucking-running-like-lady",
            label = "Running Like Lady, Eh?!",
            quote = "Fucking running like lady, eh?!",
            emoji = "🏃",
            assetPath = "sounds/im-pissed/fucking-running-like-lady.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "bloody",
            label = "Bloody!",
            quote = "Bloody!",
            emoji = "🩸",
            assetPath = "sounds/im-pissed/bloody.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "what-the-fuck-man",
            label = "What The Fuck, Man?!",
            quote = "What the fuck, man?!",
            emoji = "🤯",
            assetPath = "sounds/im-pissed/what-the-fuck-man.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "fucking-no-shout-at-me",
            label = "No Shout At Me, Innit!",
            quote = "Fucking! Fucking no shout at me, innit!",
            emoji = "📢",
            assetPath = "sounds/im-pissed/fucking-no-shout-at-me.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
        SoundboardClip(
            id = "you-kinda-fucking-fall",
            label = "You Kinda Fucking Fall!",
            quote = "You kinda fucking fall, innit!",
            emoji = "🤕",
            assetPath = "sounds/im-pissed/you-kinda-fucking-fall.mp3",
            kind = SoundboardKind.IM_PISSED,
        ),
    )

    val GOOD_MORNING_CLIPS: List<SoundboardClip> = listOf(
        SoundboardClip(
            id = "hey-now-classic",
            label = "Hey Now! (Classic)",
            quote = "Hey now.",
            emoji = "☀️",
            assetPath = "sounds/good-morning/hey-now-classic.mp3",
            kind = SoundboardKind.GOOD_MORNING,
        ),
        SoundboardClip(
            id = "hey-now-smooth",
            label = "Hey Now! (Smooth)",
            quote = "Hey now!",
            emoji = "🎙️",
            assetPath = "sounds/good-morning/hey-now-smooth.mp3",
            kind = SoundboardKind.GOOD_MORNING,
        ),
        SoundboardClip(
            id = "hey-now-everybody",
            label = "Hey Now, Everybody!",
            quote = "Hey now, everybody!",
            emoji = "👋",
            assetPath = "sounds/good-morning/hey-now-everybody.mp3",
            kind = SoundboardKind.GOOD_MORNING,
        ),
        SoundboardClip(
            id = "hey-now-triple",
            label = "Hey Now! (x3)",
            quote = "Hey now! Hey now, hey now!",
            emoji = "🔥",
            assetPath = "sounds/good-morning/hey-now-triple.mp3",
            kind = SoundboardKind.GOOD_MORNING,
        ),
        SoundboardClip(
            id = "hey-now-deep",
            label = "Hey Naaaow! (Deep)",
            quote = "Hey now!",
            emoji = "😎",
            assetPath = "sounds/good-morning/hey-now-deep.mp3",
            kind = SoundboardKind.GOOD_MORNING,
        ),
        SoundboardClip(
            id = "hey-now-drawn-out",
            label = "Hey Nooooowww!",
            quote = "Hey nooooowww!",
            emoji = "🤘",
            assetPath = "sounds/good-morning/hey-now-drawn-out.mp3",
            kind = SoundboardKind.GOOD_MORNING,
        ),
        SoundboardClip(
            id = "good-morning-yes",
            label = "Good Morning Everybody, Yes!",
            quote = "Good morning everybody, yes!",
            emoji = "🌅",
            assetPath = "sounds/good-morning/good-morning-yes.mp3",
            kind = SoundboardKind.GOOD_MORNING,
        ),
        SoundboardClip(
            id = "good-morning-everybody",
            label = "Let's Go! Good Morning!",
            quote = "And let's go! Good morning everybody!",
            emoji = "⚡",
            assetPath = "sounds/good-morning/good-morning-everybody.mp3",
            kind = SoundboardKind.GOOD_MORNING,
        ),
        SoundboardClip(
            id = "good-morning-yeah",
            label = "Yeah! Good Morning Everybody!",
            quote = "Yeah! Good morning everybody!",
            emoji = "☕",
            assetPath = "sounds/good-morning/good-morning-yeah.mp3",
            kind = SoundboardKind.GOOD_MORNING,
        ),
    )

    fun clipsFor(kind: SoundboardKind): List<SoundboardClip> = when (kind) {
        SoundboardKind.BIG_DICK -> BIG_DICK_CLIPS
        SoundboardKind.IM_PISSED -> IM_PISSED_CLIPS
        SoundboardKind.GOOD_MORNING -> GOOD_MORNING_CLIPS
    }

    fun findClip(kind: SoundboardKind, id: String?): SoundboardClip {
        val list = clipsFor(kind)
        if (id.isNullOrBlank()) return list.first()
        return list.find { it.id == id } ?: list.first()
    }

    /** Picks a random clip without repeating [lastClipId] back-to-back. */
    fun pickNextClip(
        kind: SoundboardKind,
        lastClipId: String? = null,
        random: Random = Random.Default,
    ): SoundboardClip {
        val list = clipsFor(kind)
        val candidates = if (list.size > 1 && !lastClipId.isNullOrBlank()) {
            list.filter { it.id != lastClipId }
        } else {
            list
        }
        return candidates[random.nextInt(candidates.size)]
    }
}
