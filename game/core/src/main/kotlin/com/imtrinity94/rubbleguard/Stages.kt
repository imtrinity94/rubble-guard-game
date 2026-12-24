package com.imtrinity94.rubbleguard

/**
 * A stage added after the first 16. [pieces] are its set pieces: angel (an ally for the first 30 seconds), sheds (five prisoner sheds), dam, mines,
 * arty (artillery), ghosts, trucks (bomb trucks), boss (enemy monsters), fortress, twins (two Fortresses, one after the other).
 * Rows of 7 letters are a mirrored half, as in the first maps. Rows of 13 letters are the whole width and don't have to be the same on both sides.
 */
class Stage(val name: String, val line: String, val pieces: String, rows: String) { val rows = rows.split(" ") }

/** The parts of the campaign: the last stage of each, its name, and what is said when it is won. */
class Act(val name: String, val last: Int, val title: String, val text: String)
val ACTS = listOf(
    Act("The Last Relay", 8, "THE VALLEY HOLDS", "Reinforcements have reached the relay. Now we take the fight to them."),
    Act("The Counterattack", 16, "THE COLOSSUS FALLS", "The Iron Colossus is scrap and the valley is free. But someone built it, and the road east leads to them."),
    Act("The Long Road", 28, "THE ROAD IS OPEN", "Outpost Zero is gone, and they won't build another Fortress there. The coast is next."),
    Act("The Drowned City", 40, "THE CITY IS FREE", "People are coming out of the cellars. The ships are in the harbour. One place is left: their capital."),
    Act("The Iron Capital", 50, "VICTORY", "The last Fortress has fallen and the Iron Pact has surrendered. The 7th Rubble Guard will be remembered."))
fun actOf(map: Int) = ACTS.indexOfFirst { map <= it.last }.let { if (it < 0) ACTS.size - 1 else it }

private val FIRST = mapOf(9 to "angel", 11 to "sheds", 12 to "dam", 13 to "mines", 14 to "dark", 15 to "arty", 16 to "colossus")
/** The set pieces of a map, by its number. */
val PIECES: List<Set<String>> by lazy { (1..MAPS.size).map { n -> (FIRST[n] ?: STAGES.getOrNull(n - 17)?.pieces ?: "").split(" ").filter { it.isNotEmpty() }.toSet() } }
val PIECE_TEXT = mapOf("angel" to "Angel crew helps at the start", "sheds" to "Five prisoner sheds", "dam" to "The dam will burst", "mines" to "Mines on the road", "dark" to "The lights will fail", "arty" to "Artillery",
    "colossus" to "The Iron Colossus", "ghosts" to "Ghost tanks", "trucks" to "Bomb trucks", "boss" to "Enemy monsters", "fortress" to "A Fortress", "twins" to "Two Fortresses")

val STAGES = listOf(
    // act three: the long road
    Stage("The Open Road", "The valley is safe. The road east is not.", "angel",
        "....... .T.#.#. .T.#.#. .T..... .T.S.#. .T.#.#. ...#... ##...S. ...#... .T.#.#. .T.S.#. .T..... .T.#.#. ....... ......."),
    Stage("Flooded Fields", "The rain took the crops. Don't let it take you.", "",
        "....... .~~.#.. .~~.#.T ....#.. .#.~~.# .#.~~.. T#...#. ..~~.#. #.~~.#. ....... .~~.#.S .~~.#.. ....#.- .#..... ......."),
    Stage("Dune Fort", "An old fort in the sand. They got there first.", "arty",
        "....... .#...#. ....... ..S###. ..#.... ..#.##. T.#.#.. T...#.S ..#.#.. ..#.##. ..S.... .....#. .#.#... .#..... ......."),
    Stage("The Rail Yard", "Nothing has left this yard in years. Something is moving in it.", "ghosts",
        "....... .#.#.#. .#.#.#. .S.#.S. .#.#.#. ....... #.#.#.# #.#.#.# S.#.S.# #.#.#.# ....... .#.#.#. .#.#... ....... ......."),
    Stage("Twin Rivers", "Two rivers, a few bridges. Don't lose the bridges.", "",
        "....... ..~~.#. #.~~.#. ....... T.~~.S. T.~~.#. #.~~... ..~~.## ....... .#~~.#. ..~~.#. T.~~... T.~~..- ....... ......."),
    Stage("Landslide", "Half the hill came down last night. The trucks are still coming.", "trucks",
        "............. .##......T.#. .###....TT.#. ..###..TT.... ...###.T..S.. #...###...#.. #....###..#.S .TT...###.... TT.S...###..# ...#....###.# .S.#..T..##.. ...#.TT...... .#...T..-..#. .#.........#. ............."),
    Stage("The Oasis", "The only water for fifty miles. Everyone wants it.", "",
        "....... .#.S.#. ...#... #.....T ...TT~~ .#T~~~~ ..T~~~~ S.T~~~~ ..T~~~~ .#.TT~~ ......T #.#.... ...#.#. .#..... ......."),
    Stage("Ghost Town", "No lights, no voices. Fresh tracks.", "ghosts",
        "....... .##.### .#...#. ....... ##.#.#. #..#.#T ...###. .T..... .##.#.# .#..#.# ....#.. T.#.... ..##.#. ....... ......."),
    Stage("The Convoy", "Their supplies move at noon. So do their bomb trucks.", "trucks",
        "............. .####.###.##. ............. S.###.####.#. ............. .##.####.###S ....T...T.... ###.##.###.#. ............. .#.####.##.## ...T......T.. .##.##S##.##. ............. .#.........#. ............."),
    Stage("Stormgate", "Thunder, or artillery? Keep moving either way.", "arty",
        "....... .S.#... .#.#.#. ....... ###S... ~~~S.#. ~~~S... ...S.#. .#..... .#.##.S ...#... ##.#.#. ......- .#..... ......."),
    Stage("The Labyrinth", "They keep our people in the middle of this.", "sheds",
        "............. .#####.####.# .#...#....#.# .#.#.####.#.. ...#....#.##. ####.##.#.... .....#..####. .###.#.##.... .#...#....##. .#.###.##.#.. .#.....#..#.# .###.#.#.##.. .....#....... .#.........#. ............."),
    Stage("Outpost Zero", "This is where the Fortresses are built. One is ready.", "fortress",
        "....... .##.S.. .#..... .#.#.#. .....#. S##..#. ....... .TT.S.S .T..... .#.#.#. ...#.#. #S..... ...#.#. .#..... ......."),
    // act four: the drowned city
    Stage("City Limits", "The coast at last. Block by block from here.", "",
        "....... .##.##. .##.##. ....... S##.##. .##.#S. ....... .##.##. .S#.##. ....... .##.##. .##.#T. ......- ....... ......."),
    Stage("Canal Street", "Every street here is a river now.", "boss",
        "............. .#.#.#.#.#.#. ............. ~~~~~.~~~~~~~ ............. .##.S.##.S.#. ............. ~~~~~~~~~.~~~ ............. .#.S.##.#..#. .#....#....#. ~~.~~~~~~~~~~ ............. .#.........#. ............."),
    Stage("Market Square", "The stalls are thin cover. Use them while they last.", "sheds",
        "....... .[.[.[. ....... .-.-.-. T.....S ._._._. ....... .].].]. S.....T .-.-.-. ....... .[.[.[. ....... .#..... ......."),
    Stage("Blackwater", "Black water, no moon. Stay on the islands.", "",
        "....... ~~~.~~~ ~~~.~~~ ...#... .~~~~.# .~~~~.. ...S... ~~~.~~~ ~~~.~~~ ...#... .~~~~.# .~~~~.. ....#.. .#..... ......."),
    Stage("The Stadium", "Sixty thousand seats. Only one match today.", "boss",
        "....... ...S### ..##... .##.... .#..TTT ##.TTTT #..TTTT #..TTT. #..TTTT ##.TTTT .#..TTT .##.... ..##... ...-... ......."),
    Stage("Burst Mains", "The old reservoir is right above you. It won't hold.", "dam",
        "............. .~~~~~.~~~~~. .~~~~~.~~~~~. .SS.SS.SS.SS. ......#...... .##.#...#.##. .#..#.S.#..#. ...##...##... #...........# .#.##.#.##.#. .#.........#. ...#.S.S.#... .#....-....#. .#.........#. ............."),
    Stage("Cinder Alley", "Narrow streets and long shadows. Check every corner.", "trucks",
        "............. .#..#..#..#.. .##..#..#..#. ..##..S..#..# #..##..#..#.. .#..##..#..#. ..#..##..S..# S..#..##..#.. .#..#..##..#. ..#..#..##..# #..S..#..##.. .#..#..#..#.. ............. .#.........#. ............."),
    Stage("The Hospital", "They left the wounded behind. We won't.", "sheds",
        "....... .S.#... ...#.## .#.#.#. .#...#. .#.###. ...#... .S.#..S ...#... .#.###. .#...#. ...#.## .#.#... .#..... ......."),
    Stage("The Harbour", "If we hold the docks, the ships can come in.", "angel",
        "....... .#.#.#. ....... S..#..# ....... ~~~~~.~ .~..~.~ .~..~.~ .~..~.~ .~..~.~ ....... .#S.#.. ...#.#. .#..... ......."),
    Stage("Tramlines", "The trams stopped running. The mines are new.", "mines",
        "....... .#.#.#. .#.#.#. ....... S#.##.. ....... #.#.S.# ....... .##.#.. ....#.S .#..... .#.##.. ......- .#..... ......."),
    Stage("The Two Keeps", "Two towers, one street between them. Guess who's in it.", "boss",
        "....... .####.T .#..#.T .#..... .####.. ....... S..#..# ....... .S##S.. .#..#.T ....#.T .####.. ....... .#..... ......."),
    Stage("City Hall", "Take the hall and the city is free. They know it too.", "fortress",
        "....... .#.#.#. ....... .S##### .#..... .#.#.#. .#.#.#. ....... .#.#.#. .#..... .S##.## ....... .#.#.#. ....... ......."),
    // act five: the iron capital
    Stage("The Steel Gate", "Their capital. Nobody has ever driven in.", "",
        "....... .#.S.#. ....... SS.SS.S ....... .##.#.. ....... S.SS.SS ....... .#..##. ....... SS.S..S ...#.#. .#..... ......."),
    Stage("The Foundry", "This is where the shells come from. Shut it down.", "arty",
        "....... .S~~S#. .#~~#.. .#..#.# ....... ##.S~~S ...#~~# T..#... ....... .S~~S.# .#~~#.. ....#.. .#..... .#..... ......."),
    Stage("No Man's Land", "Trenches, mines and guns. Don't stop out there.", "mines arty",
        "....... ....... ##_##_# ....... .T...T. -##-##. ....... ...S... #_##_## ....... .T...T. ##.##-. ....... .#..... ......."),
    Stage("Searchlights", "They're looking for you. Look back.", "ghosts",
        "....... .#...#. ..#.#.. ...S... ..#.#.# .#...#. S.....# .#...#. ..#.#.# ...S... ..#.#.. .#...#. ......- .#..... ......."),
    Stage("The Funnel", "Every road here leads down to you.", "boss",
        "....... #..#... ##..#.. .##..#. ..##..# T..##.. TT..##. S....## #.....S .#..... ..#..#. ...#... T...#.- .#..... ......."),
    Stage("The Moat", "Water on three sides. Good. Fewer ways in.", "trucks",
        "....... .#.#.#. .#...#. ...S... .#...## .#.#... ....... .~~~~~~ .~..... .~.#.#. .~..... .~.S.#. .~..... .~..... ......."),
    Stage("The Crossroads", "Four roads, four armies. One of them is ours.", "angel arty",
        "....... #S...#. .##...# ..##... ...##.. T...##. TT...S# TT...S# T...##. ...##.. ..##... .##...# #S...#. ....... ......."),
    Stage("The Longest Night", "They'll throw everything at us before dawn.", "ghosts boss",
        "............. .#.##.T.#.#S. .#....T...#.. ...#S...#...# ##.#..#.##.T. .......#...T. .S.##.....##. .#..#.S.#.#.. ....#...#...T T##...#...S.T T...#.#.#.#.. .#.S....#...# ...#.....#... .#.........#. ............."),
    Stage("The Iron Door", "One door left. They've put everything behind it.", "arty boss",
        "....... .#..... .#.SSSS ...S### .#.S#S# ...S### .#.S#S# ...S### ##.S#S# ...S### .#.SS.. .....#. .#.#... .#..... ......."),
    Stage("The Last Guard", "One relay. One crew. Everything they have left.", "angel arty twins",
        "....... .S.#.S. .#...#. ...#... #~~.~~# .~~.~~. ...S... S.#.#.S ...#... .#~~.#. .#~~.S. ...#... .#.#.#- .#..... .......")
)
