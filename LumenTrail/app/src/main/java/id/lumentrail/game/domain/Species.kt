package id.lumentrail.game.domain

enum class Element(val label: String, val color: Long, val fastMove: String, val chargedMove: String) {
    FIRE("Fire", 0xFFEF7D57, "Ember", "Flame Burst"),
    WATER("Water", 0xFF41A6F6, "Water Jet", "Tidal Crash"),
    NATURE("Nature", 0xFF38B764, "Leaf Cut", "Bloom Storm"),
    ELECTRIC("Spark", 0xFFFFCD75, "Zap", "Thunder Lance"),
    EARTH("Earth", 0xFFC28E5C, "Mud Shot", "Quake"),
    FROST("Frost", 0xFF73EFF7, "Ice Shard", "Blizzard"),
    SKY("Sky", 0xFF94B0C2, "Gust", "Sky Dive"),
    SHADOW("Shadow", 0xFFA05BC8, "Hex", "Night Terror");

    /** Each element beats two others; the reverse matchup is resisted. */
    val beats: Set<Element> get() = when (this) {
        FIRE -> setOf(NATURE, FROST)
        WATER -> setOf(FIRE, EARTH)
        NATURE -> setOf(WATER, EARTH)
        ELECTRIC -> setOf(WATER, SKY)
        EARTH -> setOf(ELECTRIC, FIRE)
        FROST -> setOf(NATURE, SKY)
        SKY -> setOf(NATURE, SHADOW)
        SHADOW -> setOf(ELECTRIC, FROST)
    }

    fun against(defender: Element): Double = when {
        defender in beats -> 1.6
        this in defender.beats -> 0.625
        else -> 1.0
    }
}

enum class Rarity(val label: String, val spawnWeight: Int, val catchRate: Double, val fleeRate: Double, val dust: Int) {
    COMMON("Common", 60, .50, .06, 100),
    UNCOMMON("Uncommon", 26, .30, .12, 150),
    RARE("Rare", 10, .14, .20, 250),
    EPIC("Epic", 4, .06, .28, 400),
    LEGENDARY("Legendary", 0, .025, .35, 800);

    /** 1..5 stars shown in encounters. */
    val difficulty get() = ordinal + 1

    /** Every rarity brings its own battle skill. */
    val trait get() = Trait.entries[ordinal]
}

/** Passive battle skills, one per rarity, so rarer cards play differently and not just hit harder. */
enum class Trait(val label: String, val description: String) {
    GRIT("Grit", "Once per battle, survives a knockout blow with 1 HP."),
    QUICK_CHARGE("Quick Charge", "Quick attacks build 50% more energy."),
    KEEN_EYE("Keen Eye", "Attacks never miss and land critical hits far more often."),
    OVERDRIVE("Overdrive", "Special moves hit 40% harder."),
    MYTHIC_AURA("Mythic Aura", "Takes 20% less damage and slowly regenerates HP."),
}

data class Species(
    val id: String, val dex: Int, val name: String, val element: Element, val rarity: Rarity,
    val attack: Int, val defense: Int, val stamina: Int, val evolvesTo: String?, val description: String
)

object Dex {
    private var counter = 0
    private fun s(id: String, name: String, element: Element, rarity: Rarity, atk: Int, def: Int, sta: Int,
                  evolvesTo: String?, description: String) =
        Species(id, ++counter, name, element, rarity, atk, def, sta, evolvesTo, description)

    val all: List<Species> = listOf(
        s("agnite", "Agnite", Element.FIRE, Rarity.UNCOMMON, 118, 96, 110, "agnidon", "A lizard whose tail flame flickers with its mood."),
        s("agnidon", "Agnidon", Element.FIRE, Rarity.RARE, 165, 135, 150, "agnigon", "Its back plates glow red-hot just before it charges."),
        s("agnigon", "Agnigon", Element.FIRE, Rarity.EPIC, 226, 182, 200, null, "A towering drake said to set the dusk sky alight."),
        s("wrougon", "Wrougon", Element.WATER, Rarity.UNCOMMON, 112, 104, 112, "allagon", "A pup dragon that naps in cold mountain streams."),
        s("allagon", "Allagon", Element.WATER, Rarity.RARE, 160, 142, 152, "ferricran", "It rides river currents to reach new hunting grounds."),
        s("ferricran", "Ferricran", Element.WATER, Rarity.EPIC, 218, 192, 204, null, "Its roar echoes like a waterfall through deep valleys."),
        s("anoleaf", "Anoleaf", Element.NATURE, Rarity.UNCOMMON, 108, 108, 114, "gectile", "It basks on warm leaves and changes hue with the seasons."),
        s("gectile", "Gectile", Element.NATURE, Rarity.RARE, 156, 146, 154, "velocitile", "The leaf on its head twitches toward any danger."),
        s("velocitile", "Velocitile", Element.NATURE, Rarity.EPIC, 214, 190, 206, null, "So quick that only the rustle of grass gives it away."),
        s("cardiling", "Cardiling", Element.FIRE, Rarity.COMMON, 96, 80, 90, "cardiwing", "A fledgling that sings sparks at sunrise."),
        s("cardiwing", "Cardiwing", Element.FIRE, Rarity.UNCOMMON, 140, 118, 128, "cardinale", "Its crest burns brighter the higher it flies."),
        s("cardinale", "Cardinale", Element.FIRE, Rarity.RARE, 196, 160, 172, null, "A proud bird whose wings leave trails of embers."),
        s("foxfire", "Foxfire", Element.FIRE, Rarity.UNCOMMON, 150, 112, 120, null, "It vanishes in a puff of smoke when startled."),
        s("teddisun", "Teddisun", Element.FIRE, Rarity.RARE, 170, 150, 190, null, "Hugging it feels like sitting by a summer campfire."),
        s("djinnbo", "Djinnbo", Element.FIRE, Rarity.LEGENDARY, 246, 200, 214, null, "A legendary flame spirit that guards ancient arenas."),
        s("dollfin", "Dollfin", Element.WATER, Rarity.COMMON, 100, 92, 118, "bigfin", "A playful swimmer that splashes anyone nearby."),
        s("bigfin", "Bigfin", Element.WATER, Rarity.RARE, 172, 150, 210, null, "Gentle and huge, it ferries small beasts across lakes."),
        s("sharpfin", "Sharpfin", Element.WATER, Rarity.RARE, 204, 130, 150, null, "It cuts through waves faster than any boat."),
        s("axolightl", "Axolightl", Element.WATER, Rarity.UNCOMMON, 128, 120, 140, null, "Its frilled gills shimmer in moonlit ponds."),
        s("nostray", "Nostray", Element.WATER, Rarity.COMMON, 104, 110, 96, null, "It glides along canals hunting for shiny pebbles."),
        s("chloragon", "Chloragon", Element.NATURE, Rarity.UNCOMMON, 120, 100, 108, "sapragon", "A sprout dragon that drinks morning dew."),
        s("sapragon", "Sapragon", Element.NATURE, Rarity.RARE, 166, 140, 150, "dragarbor", "Sweet sap oozes from its claws when it is happy."),
        s("dragarbor", "Dragarbor", Element.NATURE, Rarity.EPIC, 224, 186, 204, null, "Flowers bloom wherever this great dragon rests."),
        s("fruitera", "Fruitera", Element.NATURE, Rarity.COMMON, 92, 100, 120, null, "It shakes fruit from trees with its big ears."),
        s("dandylion", "Dandylion", Element.NATURE, Rarity.UNCOMMON, 144, 118, 130, null, "Its mane of petals scatters seeds on the wind."),
        s("bamboon", "Bamboon", Element.NATURE, Rarity.UNCOMMON, 150, 124, 136, null, "It swings through bamboo groves at dizzying speed."),
        s("spycozeus", "Spycozeus", Element.NATURE, Rarity.RARE, 180, 150, 140, null, "It hides in bushes and watches with glowing eyes."),
        s("tumbleworm", "Tumbleworm", Element.NATURE, Rarity.COMMON, 84, 90, 96, null, "A striped grub that rolls downhill for fun."),
        s("merlicun", "Merlicun", Element.ELECTRIC, Rarity.COMMON, 96, 88, 92, "firomenis", "A tiny bug that buzzes with static."),
        s("firomenis", "Firomenis", Element.ELECTRIC, Rarity.RARE, 184, 140, 148, null, "Its wings crackle with lightning during storms."),
        s("hydrone", "Hydrone", Element.ELECTRIC, Rarity.UNCOMMON, 146, 130, 120, null, "A curious machine beast that hums near power lines."),
        s("pigabyte", "Pigabyte", Element.ELECTRIC, Rarity.UNCOMMON, 130, 134, 150, null, "It snacks on stray electricity from old gadgets."),
        s("arthrobolt", "Arthrobolt", Element.ELECTRIC, Rarity.LEGENDARY, 250, 190, 206, null, "A legendary thunder beast forged in a storm."),
        s("lambert", "Lambert", Element.EARTH, Rarity.COMMON, 98, 104, 102, "legko", "It digs cozy burrows under park benches."),
        s("legko", "Legko", Element.EARTH, Rarity.UNCOMMON, 142, 140, 140, "moloch", "Its tough hide is the color of desert sand."),
        s("moloch", "Moloch", Element.EARTH, Rarity.RARE, 200, 196, 190, null, "Spikes along its body can split boulders."),
        s("selket", "Selket", Element.EARTH, Rarity.COMMON, 104, 120, 96, "selmatek", "It scuttles across hot sand without a care."),
        s("selmatek", "Selmatek", Element.EARTH, Rarity.RARE, 176, 200, 170, null, "An armored giant that sleeps under dunes."),
        s("sludgehog", "Sludgehog", Element.EARTH, Rarity.UNCOMMON, 138, 150, 150, null, "It rolls in mud to keep its spines clean."),
        s("pilthropus", "Pilthropus", Element.EARTH, Rarity.RARE, 188, 160, 170, null, "An ancient beast that carves tools from stone."),
        s("aardorn", "Aardorn", Element.EARTH, Rarity.COMMON, 100, 98, 110, null, "It sniffs out buried treasure with its long snout."),
        s("capiti", "Capiti", Element.EARTH, Rarity.COMMON, 92, 96, 124, null, "A friendly beast that shares its snacks."),
        s("tweesher", "Tweesher", Element.FROST, Rarity.COMMON, 94, 84, 92, "heronquak", "A small bird with frosty feathers."),
        s("heronquak", "Heronquak", Element.FROST, Rarity.UNCOMMON, 146, 124, 136, "eaglace", "It stands still for hours on frozen ponds."),
        s("eaglace", "Eaglace", Element.FROST, Rarity.EPIC, 212, 176, 190, null, "Its wingbeats bring sudden snowfall."),
        s("chillimp", "Chillimp", Element.FROST, Rarity.UNCOMMON, 120, 116, 130, "snowrilla", "A mischievous imp that throws snowballs."),
        s("snowrilla", "Snowrilla", Element.FROST, Rarity.RARE, 206, 170, 220, null, "A mighty ape whose fur never melts."),
        s("conifrost", "Conifrost", Element.FROST, Rarity.UNCOMMON, 128, 150, 140, null, "It looks like a snowy pine until it starts walking."),
        s("noctula", "Noctula", Element.SKY, Rarity.COMMON, 102, 86, 94, "noctalo", "It flutters around streetlights at night."),
        s("noctalo", "Noctalo", Element.SKY, Rarity.UNCOMMON, 158, 128, 140, null, "Its wide wings let it glide over whole towns."),
        s("corvix", "Corvix", Element.SKY, Rarity.RARE, 182, 150, 160, null, "A wise bird that collects shiny trinkets."),
        s("propellercat", "Propellercat", Element.SKY, Rarity.UNCOMMON, 140, 120, 134, null, "It spins its tail to hover above rooftops."),
        s("vamporm", "Vamporm", Element.SHADOW, Rarity.COMMON, 96, 90, 100, "dracune", "A wriggly grub that only comes out at dusk."),
        s("dracune", "Dracune", Element.SHADOW, Rarity.UNCOMMON, 120, 160, 140, "fluttaflap", "It hangs upside down dreaming of wings."),
        s("fluttaflap", "Fluttaflap", Element.SKY, Rarity.RARE, 196, 156, 170, null, "Its silent wings carry it through the night."),
        s("cairfrey", "Cairfrey", Element.SHADOW, Rarity.COMMON, 100, 96, 110, "possessun", "A blobby spirit that giggles in empty rooms."),
        s("possessun", "Possessun", Element.SHADOW, Rarity.RARE, 180, 150, 168, null, "It drifts through walls in search of company."),
        s("eyenemy", "Eyenemy", Element.SHADOW, Rarity.UNCOMMON, 126, 110, 112, "eyesore", "A floating eye that never blinks."),
        s("eyesore", "Eyesore", Element.SHADOW, Rarity.RARE, 182, 146, 150, null, "Its stare is said to freeze anyone in place."),
        s("cateye", "Cateye", Element.SHADOW, Rarity.EPIC, 206, 170, 180, null, "It appears only when the moon is bright."),
        s("zunna", "Zunna", Element.SHADOW, Rarity.LEGENDARY, 240, 206, 214, null, "A legendary trickster that rules the night sky.")
    )

    private val byId = all.associateBy { it.id }
    private val parent: Map<String, String> = all.mapNotNull { s -> s.evolvesTo?.let { it to s.id } }.toMap()

    operator fun get(id: String): Species = byId[id] ?: error("Unknown species $id")
    fun find(id: String): Species? = byId[id]
    val starters: List<Species> get() = listOf(get("agnite"), get("wrougon"), get("anoleaf"))

    /** Candy is shared by an evolution family and named after its first stage. */
    fun family(id: String): String {
        var current = id
        while (true) current = parent[current] ?: return current
    }

    fun isBasic(id: String) = id !in parent

    fun evolveCost(id: String): Int? {
        val next = get(id).evolvesTo ?: return null
        return when {
            get(next).evolvesTo != null -> 25
            isBasic(id) -> 50
            else -> 75
        }
    }
}
