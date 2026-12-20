package com.livingbuddy.launcher

import androidx.compose.ui.graphics.Color

enum class Lang(val tag: String, val label: String) {
    MR("mr-IN", "मराठी"), HI("hi-IN", "हिन्दी"), EN("en-IN", "English")
}

enum class Mood { Happy, Angry, Sad, Sleepy, Naughty, Curious, Jealous, Excited, Lazy, Shy, Confused, Dramatic }

enum class Rel(val label: String) {
    BestFriends("Best Friends"), Friends("Friends"), Rivals("Rivals"),
    Jealous("Jealous"), Angry("Angry"), Playful("Playful")
}

class Relation(var affinity: Float, var playful: Boolean = false, var jealous: Boolean = false) {
    fun rel(): Rel = when {
        jealous -> Rel.Jealous
        affinity < -0.5f -> Rel.Angry
        affinity < -0.15f -> Rel.Rivals
        affinity > 0.7f -> Rel.BestFriends
        playful -> Rel.Playful
        else -> Rel.Friends
    }
}

data class Traits(
    val mischief: Float, val curiosity: Float, val humor: Float,
    val swagger: Float, val bravery: Float, val energy: Float,
)

data class BuddyProfile(
    val id: String, val name: String, val tagline: String, val personality: String,
    val skin: Color, val hair: Color, val shirt: Color, val pants: Color,
    val heightMul: Float, val widthMul: Float, val pitch: Float, val rate: Float,
    val traits: Traits, val baseMood: Mood,
    val defaultHair: Int = 0, val defaultAcc: Int = 0, val female: Boolean = false, val cost: Int = 0,
)

/** hair: 0 short, 1 spiky, 2 long, 3 bun. shirt: -1 = default, else Palette.shirts index. accessory: 0 none, 1 cap, 2 glasses, 3 headband */
data class Look(val hair: Int, val shirt: Int, val accessory: Int)

object Palette {
    val shirts = listOf(
        Color(0xFF3E8EDE), Color(0xFFE05555), Color(0xFF4CAF50),
        Color(0xFFFFB300), Color(0xFF9C5CD6), Color(0xFF263238),
        Color(0xFFF06292), Color(0xFF00ACC1),
    )
    val hairStyles = listOf("Short", "Spiky", "Long", "Bun", "Mohawk", "Bald")
    val accessories = listOf("None", "Cap", "Glasses", "Headband", "Sunglasses", "Crown")
}

enum class Gadget(val label: String, val icon: String, val implemented: Boolean) {
    AnywhereDoor("Anywhere Door", "🚪", true),
    BambooComputer("Holo Computer", "💻", true),
    MiniFlyingCar("Mini Flying Car", "🚗", true),
    Jetpack("Jetpack", "🚀", true),
    CloneMachine("Clone Machine", "👯", true),
    InvisibilityCloak("Invisibility Cloak", "🫥", true),
    LaserBlaster("Laser Blaster", "🔫", true),
    ShrinkRay("Shrink Ray", "🔬", true),
    PortalGun("Portal Gun", "🌀", true),
    GiantHammer("Giant Hammer", "🔨", true),
    HologramProjector("Hologram Projector", "📽", true),
    MagneticGloves("Magnetic Gloves", "🧲", true),
    MagicUmbrella("Magic Umbrella", "☂", true),
    TimeMachine("Time Machine", "⏳", true),
    MiniDrone("Mini Drone", "🛸", true),
    BubbleGun("Bubble Gun", "🫧", true),
    FreezeRay("Freeze Ray", "❄", true),
    SuperJumpShoes("Super Jump Shoes", "👟", true),
    TeleportWatch("Teleport Watch", "⌚", true),
    MagicPencil("Magic Pencil", "✏", true),
}

object Buddies {
    val all = listOf(
        BuddyProfile(
            "naughty", "Tinku", "Naughty Buddy – टवाळ", "very mischievous prankster who teases the user and runs away after a joke",
            Color(0xFFE8B48A), Color(0xFF2A1B12), Color(0xFFF28C28), Color(0xFF3A3A5A),
            0.95f, 1.0f, 1.3f, 1.15f, Traits(0.95f, 0.6f, 0.6f, 0.4f, 0.6f, 0.9f), Mood.Naughty, defaultHair = 1,
        ),
        BuddyProfile(
            "genius", "Vinu", "Genius Buddy – हुशार", "intelligent, curious inventor who loves technology and explains things",
            Color(0xFFF0C9A0), Color(0xFF555555), Color(0xFFDDE6F0), Color(0xFF2E3B4E),
            1.05f, 0.9f, 1.0f, 0.95f, Traits(0.2f, 0.95f, 0.3f, 0.2f, 0.3f, 0.6f), Mood.Curious, defaultAcc = 2,
        ),
        BuddyProfile(
            "funny", "Gotya", "Funny Buddy – विनोदी", "comedian who falls dramatically, makes faces and pretends to cry",
            Color(0xFFD9A074), Color(0xFF1A1A1A), Color(0xFFE05555), Color(0xFF6B4E2E),
            0.9f, 1.2f, 1.1f, 1.0f, Traits(0.6f, 0.5f, 1.0f, 0.3f, 0.4f, 0.8f), Mood.Dramatic,
        ),
        BuddyProfile(
            "cool", "Raka", "Cool Buddy – स्टायलिश", "confident superstar with attitude who loves dancing and sometimes ignores the user",
            Color(0xFFB98863), Color(0xFF0E0E0E), Color(0xFF263238), Color(0xFF7A2020),
            1.1f, 0.95f, 0.8f, 0.9f, Traits(0.4f, 0.4f, 0.4f, 1.0f, 0.7f, 0.7f), Mood.Happy, defaultAcc = 2,
        ),
        BuddyProfile(
            "girl", "Mithu", "Girl Buddy – खट्याळ", "smart, playful and sweet girl who loves selfies and teases other buddies",
            Color(0xFFF2C29B), Color(0xFF5A2E1F), Color(0xFFE86AA6), Color(0xFF4A4A8A),
            0.97f, 0.9f, 1.5f, 1.05f, Traits(0.6f, 0.7f, 0.6f, 0.6f, 0.5f, 0.8f), Mood.Happy, defaultHair = 2, female = true,
        ),
        BuddyProfile(
            "adventure", "Veer", "Adventure Buddy – धाडसी", "brave explorer who loves jetpacks, stunts and rockets",
            Color(0xFFC98F66), Color(0xFF5B3A1E), Color(0xFF3C8D5A), Color(0xFF5B4B2E),
            1.08f, 1.05f, 0.9f, 1.05f, Traits(0.5f, 0.8f, 0.4f, 0.5f, 1.0f, 1.0f), Mood.Excited, defaultAcc = 3,
        ),
        BuddyProfile(
            "foodie", "Bablu", "Foodie Buddy – खवय्या", "lazy food lover who dreams about snacks and naps a lot",
            Color(0xFFE0AE84), Color(0xFF3A2A1A), Color(0xFFF4B400), Color(0xFF4E342E),
            0.92f, 1.3f, 0.95f, 0.9f, Traits(0.4f, 0.5f, 0.7f, 0.2f, 0.3f, 0.4f), Mood.Lazy, cost = 50,
        ),
        BuddyProfile(
            "shy", "Sonu", "Shy Buddy – लाजरा", "shy and sweet buddy who hides behind icons and peeks out",
            Color(0xFFF3CDA6), Color(0xFF6D4C41), Color(0xFF80CBC4), Color(0xFF455A64),
            0.88f, 0.85f, 1.35f, 1.0f, Traits(0.15f, 0.6f, 0.3f, 0.1f, 0.2f, 0.6f), Mood.Shy, cost = 80,
        ),
        BuddyProfile(
            "wise", "Baba", "Wise Buddy – ज्ञानी", "calm wise elder who tells old stories and gives funny advice",
            Color(0xFFC9946B), Color(0xFFCFCFCF), Color(0xFFFF8F00), Color(0xFFEEEEEE),
            1.12f, 1.0f, 0.7f, 0.85f, Traits(0.2f, 0.8f, 0.5f, 0.4f, 0.6f, 0.3f), Mood.Curious, defaultHair = 5, cost = 120,
        ),
        BuddyProfile(
            "diva", "Rani", "Diva Buddy – नखरेल", "dramatic superstar diva who wants all the attention",
            Color(0xFFEBB78F), Color(0xFF1B1B1B), Color(0xFF7E57C2), Color(0xFFAD1457),
            1.0f, 0.88f, 1.55f, 1.1f, Traits(0.5f, 0.4f, 0.8f, 1.0f, 0.4f, 0.8f), Mood.Dramatic,
            defaultHair = 3, defaultAcc = 5, female = true, cost = 200,
        ),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }

    fun initialRelation(a: String, b: String): Relation {
        val k = setOf(a, b)
        return when (k) {
            setOf("naughty", "cool") -> Relation(-0.4f)
            setOf("adventure", "cool") -> Relation(-0.3f)
            setOf("naughty", "funny") -> Relation(0.5f, playful = true)
            setOf("naughty", "girl") -> Relation(0.2f, playful = true)
            setOf("genius", "girl") -> Relation(0.75f)
            setOf("funny", "girl") -> Relation(0.4f)
            else -> Relation(0.3f)
        }
    }
}
