package com.imtrinity94.rubbleguard

/** Everything fixed about the game: sizes, maps, tanks, difficulty, texts. Positions are in game units, 64 to a tile, with y pointing down. */
const val T = 64
const val Q = 16
const val SZ = 60f
const val BRICK = 1
const val STEEL = 2
const val WATER = 3
const val STONE = 4
const val BASE = 5
const val TITAN = 6
const val BRIDGE = 7
/** Ground under the on-screen buttons: it looks like the rest of the yard, but tanks can't enter and nothing appears there. Shells fly over it. */
const val CORNER = 8
const val TITAN_TIME = 3000
const val MONSTER_HP = 6
const val FAST = 3.6f
const val EXTREME_TIME = 5400
const val ICE = 1
const val MUD = 2
val DX = intArrayOf(0, 1, 0, -1)
val DY = intArrayOf(-1, 0, 1, 0)

// Each row lists columns 0-6; columns 7-12 are the mirror image.
// # brick  - top half  _ bottom half  [ left half  ] right half  S steel  ~ water  T trees
private val FIRST_MAPS = listOf(
    listOf(".......",".##.T.#",".#..T.#","....T..","S.###.-","..#....",".-#.~~.","....~~#","#.-....","#...##.","..S.#..",".##...-",".#..T..","...#T..","......."),
    listOf("..T....",".TT.##.",".T..#..","...S#.#","~~....#","~~.##..","...#..S",".#...#.",".##.T#.","....TT.","S.#..T.","..##...",".#..-.-",".#.....","......."),
    listOf(".......","#S#.#[.","#...#..","#.#...S","..#~~~.","T......","TT.###.","T..#..#","..S#...","#....~~","##.#.~~","...#...",".#..#.-",".#.....","......."),
    listOf("...#...",".#.#.S.",".#...#.",".~~~.#.",".~....#","...#...","S#.#TT.","...STTT",".#..TT.",".#.#...","...#.##","~~.....","..##.-.",".#.....","......."),
    listOf("....T..",".STT.#.",".#T..#.",".#..#..","...##.S","##.....","...~~.#",".#.~~.#",".#.....","...#S#.","TT.....","TT##.#-",".....#.",".##....","......."),
    listOf(".......",".#-#-#.",".#...#.","...S...","~~.#.##","...#...",".##..~~","..S..~~",".#..#..",".#.##.S","...T...","#.TT.#.","#..T.-.","..#....","......."),
    listOf("..#....","S.#.~.#","....~..","##.#~.#","...#...",".T...S.","TT##...","T..#.##",".S.....","...~~~.",".#.....",".#.#.#-","...#...",".#.....","......."),
    listOf("...S...",".#...#.",".#~~.#.","..~~...","#....S.","#.##..#","....T.#",".S#TT..","..#T..S",".....#.","~~.#.#.","...#...",".##..--",".......","......."),
    // act two: the counterattack
    listOf("...#...",".S.#.#.",".#...#.","...##..","T.....S","TT.#...","...#.~~",".#....~","S#.##..","...#...",".~~..#.",".~~.##.","..#..-.",".#.....","......."),
    listOf(".......",".#.#.#.","~~~~.~~","~~~~.~~",".......","#.#S#.#",".......","~~.~~~~","~~.~~~~",".#...#.","...S...","~~~.~~~",".#..#.-",".#.....","......."),
    listOf("..T.T..",".TT#TT.","...#...","T#...#T",".#.S.#.","...#...","TT...TT",".#.#.#.",".......","S.#.#.S","..T.T..","#.....#","..#.#.-",".#.....","......."),
    listOf(".......",".~~~~..",".~~~~..",".SS.SS.","...#...",".#...#.",".#.#.#.","...#...","#.....#",".##.##.","...#...",".#.S.#.","..#..-.",".#.....","......."),
    listOf("...#...",".#.#.#.",".......","S.....S",".......","..#.#..",".......","S.....S",".......",".#...#.","...#...",".#...#.","..#..-.",".#.....","......."),
    listOf("..#....",".#..#S.",".#.##..","...#..#","S......","..#.##.","#....#.","..T....",".TT.#.#","..#....","S..#..#",".#...#.","...#.-.",".#.....","......."),
    listOf(".......",".S.S.S.",".......","#.#.#.#",".......",".#...#.","...#...","T.#.#.T","TT...TT",".#.S.#.","...#...","#.....#","..#.#.-",".#.....","......."),
    listOf("...S...",".#...#.",".#.S.#.","...#...","S#...#S","...~...",".#.~.#.","...~...","S.#.#.S","...#...",".#...#.","#..S..#","..#..-.",".#.....",".......")
)
/** Every map of the campaign. A row has 7 letters (half, mirrored) or 13 (the whole width). */
val MAPS = FIRST_MAPS + STAGES.map { it.rows }
/** The daily challenge draws from the first 16, the same maps as on the website. */
const val DAILY_MAPS = 16
val HORDE_MAP = listOf(".......",".......",".##..T.",".#..TT.","....T..","..S...#",".......","~~..##.","~~.....","....S..",".##....",".#...#.","...T...","..TT...",".......")

class Kind(val speed: Float, val hp: Int, val shell: Float, val points: Int, val special: Boolean = false)
val KINDS = mapOf(
    "hero" to Kind(2.5f, 1, 11f, 0), "angel" to Kind(2.4f, 6, 13.5f, 0), "boss" to Kind(1.5f, 6, 10.5f, 2500),
    "arty" to Kind(0f, 2, 0f, 500, true), "miner" to Kind(2.5f, 1, 0f, 400, true), "bomb" to Kind(2.3f, 2, 0f, 400, true),
    "ghost" to Kind(2.1f, 1, 8f, 350), "scout" to Kind(3.1f, 1, 7f, 200), "line" to Kind(1.6f, 1, 7f, 100),
    "gunner" to Kind(1.9f, 1, 11.5f, 300), "heavy" to Kind(1.3f, 4, 7f, 400))

val DROPS = listOf("upgrade", "strike", "armour", "fortify", "jam", "tank", "speed", "angel", "hover")
val DROP_TEXT = mapOf("upgrade" to "Gun upgraded", "strike" to "Air strike", "armour" to "Armour", "fortify" to "Relay walls reinforced", "jam" to "Enemies jammed",
    "tank" to "Extra tank", "extreme" to "Extreme god mode", "speed" to "Speed boost", "angel" to "Angel tank", "hover" to "Hover tank")

class Difficulty(val name: String, val speed: Float, val fire: Float, val shell: Float, val count: Float, val cap: Int, val gap: Float, val lives: Int, val drop: Int, val points: Float)
val DIFFICULTY = mapOf(
    "easy" to Difficulty("Easy", .82f, .6f, .85f, .75f, -1, 1.3f, 5, 3, .75f),
    "medium" to Difficulty("Medium", 1f, 1f, 1f, 1f, 0, 1f, 3, 4, 1f),
    "hard" to Difficulty("Hard", 1.15f, 1.5f, 1.15f, 1.25f, 1, .8f, 2, 5, 1.5f))

/** Paint colours for the player's tank: name, sprite name, price in medals. Gold is hidden until it is found. */
class Paint(val name: String, val sprite: String, val price: Int, val secret: Boolean = false)
val PAINTS = listOf(Paint("Gold", "gold", 0, true), Paint("Olive", "olive", 0), Paint("Desert", "desert", 2), Paint("Arctic", "arctic", 2),
    Paint("Navy", "navy", 2), Paint("Crimson", "crimson", 2), Paint("Black ops", "black", 2))

class Upgrade(val key: String, val name: String, val text: String, val prices: List<Int>)
val UPGRADES = listOf(
    Upgrade("armour", "Armour plating", "Start every tank with extra armour: 5, 10 then 15 seconds.", listOf(3, 5, 8)),
    Upgrade("engine", "Engine", "Drive 6% faster per level.", listOf(4, 7)),
    Upgrade("powder", "Gunpowder", "Your shells fly 8% faster per level.", listOf(4, 7)),
    Upgrade("spare", "Spare tank", "Start every game with one more tank.", listOf(10)))

private val FIRST_STORY = listOf("The Yard" to "They took the bridge at dawn. Hold here.", "Rain Line" to "The storm hides them. Listen for their engines.", "Sand and Steel" to "Our scouts are in those sheds. Bring them back.",
    "Blackout" to "The power's cut. Fight by the light of your guns.", "The Crossing" to "The river is theirs. Take it back.", "Iron Rain" to "They've brought artillery. Keep moving.",
    "The Long Night" to "No one is coming tonight. It's just us.", "Last Relay" to "If the relay falls, the valley falls. Hold.",
    "Counterattack" to "Reinforcements are here. Now we push.", "Broken Bridges" to "They blew the bridges behind them. Find a way across.", "Camp Seven" to "Our people are held here. Every shed. Every one.",
    "The Dam" to "Quiet up there. Too quiet.", "Minefield" to "They mined the road. Watch where you drive.", "Floodlights" to "Keep the floodlights on. Whatever happens.",
    "Artillery Ridge" to "Their guns are on the ridge. Keep moving.", "The Colossus" to "This is where it ends.")
val STORY = FIRST_STORY + STAGES.map { it.name to it.line }
