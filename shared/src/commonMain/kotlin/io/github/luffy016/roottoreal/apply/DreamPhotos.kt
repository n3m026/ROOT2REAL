package io.github.luffy016.roottoreal.apply

import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.dream_de
import io.github.luffy016.roottoreal.res.dream_us
import io.github.luffy016.roottoreal.res.dream_uk
import io.github.luffy016.roottoreal.res.dream_ca
import io.github.luffy016.roottoreal.res.dream_au
import io.github.luffy016.roottoreal.res.dream_ie
import io.github.luffy016.roottoreal.res.dream_fr
import io.github.luffy016.roottoreal.res.dream_nl
import io.github.luffy016.roottoreal.res.dream_it
import io.github.luffy016.roottoreal.res.dream_se
import io.github.luffy016.roottoreal.res.dream_jp
import io.github.luffy016.roottoreal.res.dream_kr
import io.github.luffy016.roottoreal.res.dream_sg
import io.github.luffy016.roottoreal.res.dream_nz
import org.jetbrains.compose.resources.DrawableResource

/**
 * A place students dream of studying in, with one photo that ships inside the app (nothing is downloaded).
 * Photos: Wikimedia Commons under free licences; the photographer and licence are shown in the app
 * and listed in docs/PHOTO-CREDITS.md. [focus] is where the landmark sits across the photo (-1 left, 1 right),
 * so portrait crops keep it in frame. [lat]/[lon] (degrees) are where the globe's pin lands.
 */
internal class Destination(val code: String, val country: String, val place: String, val line: String,
                           val photo: DrawableResource, val credit: String, val focus: Float,
                           val lat: Float, val lon: Float)

/** The most popular study destinations, roughly by how many international students they take in. */
internal val DESTINATIONS = listOf(
    Destination("DE", "Germany", "Berlin · Brandenburg Gate", "Your lecture hall in Germany is waiting.", Res.drawable.dream_de, "Thomas Wolf, www.foto-tw.de, CC BY-SA 3.0", 0.0f, 52.52f, 13.4f),
    Destination("US", "United States", "New York · Lower Manhattan", "Big campuses, bigger dreams.", Res.drawable.dream_us, "Rhododendrites, CC BY-SA 4.0", -0.5f, 40.71f, -74.01f),
    Destination("UK", "United Kingdom", "London · Westminster", "Centuries of learning. Your chapter next.", Res.drawable.dream_uk, "Christian David, CC BY-SA 4.0", 0.6f, 51.5f, -0.13f),
    Destination("CA", "Canada", "Toronto · CN Tower", "A new start, a whole new country.", Res.drawable.dream_ca, "Wladyslaw, CC BY-SA 3.0", 0.0f, 43.65f, -79.38f),
    Destination("AU", "Australia", "Sydney · Opera House", "Study by the harbour.", Res.drawable.dream_au, "Bernard Spragg, CC0", 0.1f, -33.86f, 151.21f),
    Destination("IE", "Ireland", "Dublin · Trinity College Library", "Every great library was once a dream too.", Res.drawable.dream_ie, "Diliff, CC BY-SA 4.0", 0.0f, 53.34f, -6.26f),
    Destination("FR", "France", "Paris · Eiffel Tower", "Bonne chance. You can do this.", Res.drawable.dream_fr, "Getfunky Paris, CC BY 2.0", -0.6f, 48.86f, 2.29f),
    Destination("NL", "Netherlands", "Amsterdam · Keizersgracht", "Cycle to class along the canals.", Res.drawable.dream_nl, "Massimo Catarinella, CC BY-SA 3.0", 0.0f, 52.37f, 4.88f),
    Destination("IT", "Italy", "Florence · Duomo", "Where the Renaissance began. Yours too.", Res.drawable.dream_it, "Dllu, CC BY-SA 4.0", 0.35f, 43.77f, 11.26f),
    Destination("SE", "Sweden", "Stockholm · Gamla stan", "Fika between lectures.", Res.drawable.dream_se, "Julian Herzog, CC BY 4.0", 0.2f, 59.33f, 18.07f),
    Destination("JP", "Japan", "Mount Fuji · Shinkansen", "One step at a time, all the way up.", Res.drawable.dream_jp, "MaedaAkihiko, CC BY-SA 4.0", -0.1f, 35.36f, 138.73f),
    Destination("KR", "South Korea", "Seoul · Gyeongbokgung", "Old palaces, new beginnings.", Res.drawable.dream_kr, "Frank Schulenburg, CC BY-SA 4.0", 0.0f, 37.58f, 126.98f),
    Destination("SG", "Singapore", "Marina Bay", "Celebrate every step that gets you there.", Res.drawable.dream_sg, "chensiyuan, CC BY-SA 4.0", 0.0f, 1.28f, 103.86f),
    Destination("NZ", "New Zealand", "Fiordland · Milford Sound", "Somewhere this beautiful is worth the work.", Res.drawable.dream_nz, "Krzysztof Golik, CC BY-SA 4.0", -0.1f, -44.64f, 167.9f),
)
