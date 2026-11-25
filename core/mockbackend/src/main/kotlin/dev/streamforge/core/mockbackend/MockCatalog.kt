package dev.streamforge.core.mockbackend

/** Deterministic mock catalogue. Fictional titles are original; open movies carry CC attribution. */
internal data class MockTitle(
    val id: String,
    val type: String,
    val name: String,
    val year: Int,
    val rank: Int,
    val genres: List<String>,
    val runtime: Int?,
    val synopsis: String,
    val cast: List<String>,
    val stream: MockStream,
    val isDemo: Boolean = true,
    val seasons: Int = 0,
    val episodesPerSeason: Int = 0,
    val attribution: String? = null,
)

internal object MockCatalog {
    val genres = linkedMapOf(
        "scifi" to "Sci-Fi", "thriller" to "Thriller", "drama" to "Drama", "action" to "Action",
        "mystery" to "Mystery", "comedy" to "Comedy", "family" to "Family", "animation" to "Animation",
        "fantasy" to "Fantasy", "documentary" to "Documentary", "lab" to "Playback Lab",
    )

    private val maturity = listOf("U", "7+", "13+", "16+", "18+")
    fun maturityLabel(rank: Int) = maturity[rank.coerceIn(0, 4)]

    private val movieStreams = listOf(
        MockStream.APPLE_ADVANCED_HLS,
        MockStream.TOS_DASH,
        MockStream.BBB_HLS,
        MockStream.DASH_IF_SWITCHING,
        MockStream.TOS_HLS,
        MockStream.BBB_DASH,
    )

    private fun movie(i: Int, id: String, name: String, year: Int, rank: Int, genres: List<String>, runtime: Int, synopsis: String, cast: List<String>) = MockTitle(id, "MOVIE", name, year, rank, genres, runtime, synopsis, cast, movieStreams[i % movieStreams.size])

    private fun series(id: String, name: String, year: Int, rank: Int, genres: List<String>, seasons: Int, eps: Int, synopsis: String, cast: List<String>) = MockTitle(id, "SERIES", name, year, rank, genres, null, synopsis, cast, MockStream.BBB_HLS, seasons = seasons, episodesPerSeason = eps)

    val titles: List<MockTitle> = listOf(
        // ---- Open movies (Blender Foundation, Creative Commons Attribution) ----
        MockTitle(
            "big-buck-bunny", "MOVIE", "Big Buck Bunny", 2008, 0, listOf("animation", "comedy", "family"), 10,
            "A giant, gentle rabbit is pushed too far by three bullying rodents and plans a comically elaborate revenge.",
            listOf("Blender Foundation"), MockStream.BBB_DASH, isDemo = false,
            attribution = "Big Buck Bunny © 2008 Blender Foundation | www.bigbuckbunny.org · CC BY 3.0. Artwork in this app is generated, not from the film.",
        ),
        MockTitle(
            "sintel", "MOVIE", "Sintel", 2010, 2, listOf("animation", "fantasy"), 15,
            "A lone girl searches a harsh world for the baby dragon she raised — and the truth she is not ready to face.",
            listOf("Blender Foundation"), MockStream.SINTEL_DASH, isDemo = false,
            attribution = "Sintel © 2010 Blender Foundation | durian.blender.org · CC BY 3.0. Artwork in this app is generated, not from the film.",
        ),
        MockTitle(
            "tears-of-steel", "MOVIE", "Tears of Steel", 2012, 2, listOf("scifi", "action"), 12,
            "In a ruined Amsterdam, scientists attempt to rewrite one bad breakup to save the world from rogue robots.",
            listOf("Blender Foundation"), MockStream.TOS_HLS, isDemo = false,
            attribution = "Tears of Steel © 2012 Blender Foundation | mango.blender.org · CC BY 3.0. Artwork in this app is generated, not from the film.",
        ),
        MockTitle(
            "elephants-dream", "MOVIE", "Elephants Dream", 2006, 1, listOf("animation", "scifi"), 11,
            "Two men wander an endless machine-world, disagreeing about whether it is a marvel or a trap.",
            listOf("Blender Foundation"), MockStream.APPLE_ADVANCED_HLS,
            attribution = "Elephants Dream © 2006 Blender Foundation / Netherlands Media Art Institute · CC BY 2.5. Plays a demo stream.",
        ),

        // ---- Playback lab (DRM and format test content, clearly labelled) ----
        MockTitle(
            "lab-widevine-tos", "MOVIE", "Tears of Steel · Widevine", 2012, 2, listOf("lab", "scifi"), 12,
            "Widevine-protected DASH, licensed from Google's public UAT test server. Shows device security level in Stats for nerds.",
            emptyList(), MockStream.WIDEVINE_TOS, isDemo = false,
            attribution = "Tears of Steel © Blender Foundation · CC BY 3.0. Encrypted test asset hosted by Google for Widevine integration testing.",
        ),
        MockTitle(
            "lab-widevine-sintel", "MOVIE", "Sintel · Widevine (Shaka proxy)", 2010, 2, listOf("lab"), 15,
            "Second Widevine path via the Shaka test proxy. Offline licences are not offered for this asset.",
            emptyList(), MockStream.WIDEVINE_SINTEL, isDemo = false,
            attribution = "Sintel © Blender Foundation · CC BY 3.0. Test asset hosted by the Shaka Player project.",
        ),
        MockTitle(
            "lab-clearkey", "MOVIE", "ClearKey Lab · Tears of Steel", 2012, 0, listOf("lab"), 1,
            "CENC ClearKey content (DASH-IF/Axinom test vector); keys come from the entitlement API and are applied locally — works on emulators without Widevine.",
            emptyList(), MockStream.CLEARKEY_DASHIF, isDemo = false,
            attribution = "Tears of Steel © 2012 Blender Foundation · CC BY 3.0. Encrypted test vector published by Axinom for DASH-IF interoperability testing.",
        ),
        MockTitle(
            "lab-subtitles", "MOVIE", "Subtitles Lab", 2012, 2, listOf("lab"), 12,
            "Tears of Steel with multiple subtitle languages for track-selection testing.",
            emptyList(), MockStream.TOS_DASH, isDemo = false,
            attribution = "Tears of Steel © 2012 Blender Foundation | mango.blender.org · CC BY 3.0.",
        ),
        MockTitle(
            "lab-apple-hls", "MOVIE", "Apple HLS Lab", 2017, 0, listOf("lab"), 10,
            "Apple's synthetic test pattern: fMP4 HLS with alternate audio renditions, WebVTT subtitles and CEA-608 captions.",
            emptyList(), MockStream.APPLE_ADVANCED_HLS,
        ),
        MockTitle(
            "lab-progressive", "MOVIE", "Progressive MP4 Lab", 2019, 0, listOf("lab"), 1,
            "A 10-second progressive MP4 for fast end-of-stream and completion tests.",
            emptyList(), MockStream.PROGRESSIVE_MP4,
        ),

        // ---- Fictional catalogue (original names and synopses) ----
        movie(
            0, "cinder-protocol", "Cinder Protocol", 2024, 3, listOf("thriller", "action"), 118,
            "An arson investigator notices that a string of fires all burned at exactly the same temperature.", listOf("Mara Quill", "Dev Okonkwo"),
        ),
        movie(
            1, "quiet-meridian", "The Quiet Meridian", 2023, 2, listOf("drama", "mystery"), 104,
            "A lighthouse keeper's logbook begins forecasting storms over a city that sank a century ago.", listOf("Ines Calder", "Tomas Reyes"),
        ),
        movie(
            2, "lowlight", "Lowlight", 2022, 3, listOf("mystery", "thriller"), 97,
            "A night-shift photo editor finds the same stranger in the background of every crime-scene photo.", listOf("Hollis Grant"),
        ),
        movie(
            3, "paper-comets", "Paper Comets", 2021, 0, listOf("family", "animation"), 86,
            "Two siblings fold a paper comet that actually flies — straight to the edge of the map.", listOf("Juniper Vale", "Ottie Brandt"),
        ),
        movie(
            4, "kilnheart", "Kilnheart", 2025, 2, listOf("fantasy", "action"), 126,
            "A smith's apprentice discovers her forge can temper courage as well as steel.", listOf("Asha Varden", "Rook Ellison"),
        ),
        movie(
            5, "static-bloom", "Static Bloom", 2024, 2, listOf("scifi", "drama"), 109,
            "A radio astronomer hears a garden growing on the other side of a signal.", listOf("Lena Mirov"),
        ),
        movie(
            6, "long-exposure", "The Long Exposure", 2020, 3, listOf("drama"), 121,
            "A war photographer returns home and develops a roll of film she has no memory of shooting.", listOf("Celia Noor", "Bram Hollis"),
        ),
        movie(
            7, "overclocked", "Overclocked", 2023, 3, listOf("action", "scifi"), 112,
            "A courier with a neural accelerator has six hours before her implant burns out.", listOf("Kai Brenner", "Sol Imura"),
        ),
        movie(
            8, "saltwater-saints", "Saltwater Saints", 2019, 2, listOf("comedy", "drama"), 99,
            "A failing seaside choir enters a national contest with one song and no tenor.", listOf("Peg O'Hara", "Wilf Dunmore"),
        ),
        movie(
            9, "ninefold", "Ninefold", 2025, 4, listOf("thriller"), 131,
            "Nine strangers wake in a vault, each holding one digit of the code that opens it.", listOf("Viktor Saal", "Nadia Kessler"),
        ),
        movie(
            10, "hollow-orchard", "Hollow Orchard", 2021, 3, listOf("mystery", "thriller"), 101,
            "Every autumn, one tree in the orchard bears fruit nobody planted.", listOf("Greta Lind"),
        ),
        movie(
            11, "little-lanterns", "Little Lanterns", 2022, 0, listOf("family", "animation"), 78,
            "A shy firefly must light the way home for a village of lost paper lanterns.", listOf("Pip Arden"),
        ),
        movie(
            12, "borrowed-gravity", "Borrowed Gravity", 2024, 2, listOf("scifi", "drama"), 117,
            "An engineer on a failing station trades her memories for an extra hour of artificial gravity.", listOf("Yara Osei", "Linus Crane"),
        ),
        movie(
            13, "field-notes-mars", "Field Notes from Mars", 2023, 1, listOf("documentary", "scifi"), 92,
            "A year inside a desert analogue habitat where six volunteers rehearse life on Mars.", emptyList(),
        ),
        movie(
            14, "the-forge", "The Forge", 2025, 1, listOf("documentary"), 88,
            "Master smiths across four continents keep an ancient craft alive, one hammer strike at a time.", emptyList(),
        ),
        movie(
            15, "glass-harbor", "Glass Harbor", 2020, 2, listOf("drama"), 106,
            "A glassblower's family business survives one last winter on a frozen harbour.", listOf("Maren Holt"),
        ),
        movie(
            16, "redline-riviera", "Redline Riviera", 2022, 2, listOf("action", "comedy"), 103,
            "A retired getaway driver is pulled into one last job — driving her grandmother's book club.", listOf("Gia Santoro"),
        ),
        movie(
            17, "moth-and-marrow", "Moth & Marrow", 2024, 4, listOf("mystery", "fantasy"), 114,
            "A taxidermist in a fog-bound town finds that her specimens are rearranging themselves.", listOf("Odile Marchand"),
        ),
        movie(
            18, "tiny-titans", "Tiny Titans", 2023, 1, listOf("family", "comedy"), 84,
            "A robotics club of ten-year-olds builds a robot that is far too good at chores.", listOf("Benji Cole"),
        ),
        movie(
            19, "afterimage", "Afterimage", 2021, 3, listOf("scifi", "thriller"), 108,
            "A neuroscientist can replay the last thing anyone saw — and someone wants her to stop.", listOf("Rhea Lindqvist"),
        ),
        series(
            "ember-station", "Ember Station", 2024, 2, listOf("scifi", "drama"), 2, 6,
            "On a mining station orbiting a dying star, the crew must decide who gets the last ride home.", listOf("Ari Castell", "June Haddad"),
        ),
        series(
            "night-shift-detectives", "Night Shift Detectives", 2023, 2, listOf("mystery", "comedy"), 3, 5,
            "Two overnight security guards solve the museum's strangest cases before the morning shift arrives.", listOf("Theo Marsh", "Priya Lal"),
        ),
        series(
            "the-cartographers", "The Cartographers", 2022, 2, listOf("drama", "mystery"), 2, 6,
            "A family of mapmakers guards a map that shows places a few days before they exist.", listOf("Esme Rowan"),
        ),
        series(
            "sparks-and-sprockets", "Sparks & Sprockets", 2025, 0, listOf("family", "animation"), 2, 8,
            "A clockwork fox and a spark-powered robot fix things all over Gearwick Town.", listOf("Mo Talbot"),
        ),
        series(
            "undertow", "Undertow", 2021, 3, listOf("thriller", "drama"), 2, 6,
            "A coastguard officer suspects the drowning she investigated was a rehearsal.", listOf("Saoirse Keane"),
        ),
        series(
            "kitchen-alchemy", "Kitchen Alchemy", 2024, 1, listOf("documentary"), 1, 8,
            "The chemistry behind eight everyday dishes, from sourdough to soy sauce.", emptyList(),
        ),
        series(
            "signal-lost", "Signal Lost", 2025, 3, listOf("scifi", "thriller"), 1, 6,
            "When every satellite goes dark for nine minutes, one air-traffic controller notices what came back.", listOf("Idris Vale"),
        ),
        series(
            "wildwood-rangers", "Wildwood Rangers", 2023, 1, listOf("family"), 2, 6,
            "Junior rangers protect a forest where the animals keep leaving them clues.", listOf("Ada Fern"),
        ),
    )

    val byId: Map<String, MockTitle> = titles.associateBy { it.id }

    private val episodeWords = listOf(
        "Ignition", "The Long Night", "Static", "Undercurrent", "Fault Lines", "Half-Life",
        "Afterglow", "The Signal", "Crossing", "Embers", "Low Tide", "Northbound",
    )

    data class MockEpisode(val id: String, val titleId: String, val season: Int, val number: Int, val name: String, val synopsis: String)

    fun episodes(t: MockTitle): List<MockEpisode> = (1..t.seasons).flatMap { s ->
        (1..t.episodesPerSeason).map { e ->
            val word = episodeWords[(t.id.hashCode().ushr(1) + s * 7 + e) % episodeWords.size]
            MockEpisode("${t.id}-s${s}e$e", t.id, s, e, word, "Season $s, episode $e of ${t.name}.")
        }
    }

    fun episodeById(id: String): MockEpisode? {
        val titleId = id.substringBeforeLast("-s")
        val t = byId[titleId] ?: return null
        return episodes(t).firstOrNull { it.id == id }
    }
}
