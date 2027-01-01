package dev.vox

// Explicit forms only. Global e/i -> ije substitution would corrupt names and valid words.
private val standardForms = mapOf(
    "kae" to "kaže", "kaem" to "kažem", "kaeš" to "kažeš",
    "rek'o" to "rekao", "rek’o" to "rekao", "reko" to "rekao",
    "reka san" to "rekao sam", "reka sam" to "rekao sam", "vidio san" to "vidio sam",
    "vidjeo" to "vidio", "vidija sam" to "vidio sam", "vidila" to "vidjela",
    "videla" to "vidjela", "vidili" to "vidjeli", "videli" to "vidjeli",
    "videti" to "vidjeti", "htjeo" to "htio", "hteo" to "htio",
    "htela" to "htjela", "hteli" to "htjeli", "voljeo" to "volio",
    "voleo" to "volio", "volela" to "voljela", "voleti" to "voljeti",
    "razumim" to "razumijem", "razumem" to "razumijem", "razumeš" to "razumiješ",
    "razumiš" to "razumiješ", "razumeti" to "razumjeti", "razumeo" to "razumio",
    "triba" to "treba", "tribalo" to "trebalo", "tribam" to "trebam",
    "uvik" to "uvijek", "uvek" to "uvijek", "uvjek" to "uvijek",
    "nigdi" to "nigdje", "nigde" to "nigdje", "ovde" to "ovdje",
    "ovdi" to "ovdje", "gde" to "gdje", "gdi" to "gdje",
    "negde" to "negdje", "svugde" to "svugdje", "vreme" to "vrijeme",
    "vrime" to "vrijeme", "vrjeme" to "vrijeme", "lepo" to "lijepo",
    "lipo" to "lijepo", "ljepo" to "lijepo", "lepa" to "lijepa",
    "lep" to "lijep", "lepi" to "lijepi", "lepše" to "ljepše",
    "lijepše" to "ljepše", "djete" to "dijete", "dete" to "dijete",
    "dite" to "dijete", "deca" to "djeca", "dica su" to "djeca su",
    "decu" to "djecu", "mleko" to "mlijeko", "mliko" to "mlijeko",
    "mesto" to "mjesto", "mista su" to "mjesta su", "mesec" to "mjesec",
    "misec" to "mjesec", "meseca" to "mjeseca", "meseci" to "mjeseci",
    "reč" to "riječ", "rič" to "riječ", "reči" to "riječi",
    "riči" to "riječi", "cena" to "cijena", "rešenje" to "rješenje",
    "riješenje" to "rješenje", "rešiti" to "riješiti", "rješiti" to "riješiti",
    "sledeći" to "sljedeći", "sledeće" to "sljedeće", "sledeća" to "sljedeća",
    "posle" to "poslije", "pre svega" to "prije svega", "dve" to "dvije",
    "savet" to "savjet", "čovek" to "čovjek", "čovik" to "čovjek",
    "jel ima" to "ima li", "dali može" to "da li može", "dali si" to "da li si",
    "ja bi mogao" to "ja bih mogao", "ja bi mogla" to "ja bih mogla", "ja bi htio" to "ja bih htio",
    "ja bi htjela" to "ja bih htjela", "nebi trebalo" to "ne bi trebalo"
)
private val standardPattern=Regex(
    """(?<!\S)(?:${standardForms.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }})(?=$|\s|[.,!?:;…]+(?:\s|$))""",
    RegexOption.IGNORE_CASE
)

fun standardBosnian(text:String):String {
    val result=standardPattern.replace(text) { match ->
        val key=match.value.lowercase()
        val value=standardForms.getValue(key)
        when (match.value) {
            key -> value
            key.replaceFirstChar { it.uppercaseChar() } -> value.replaceFirstChar { it.uppercaseChar() }
            else -> match.value
        }
    }
    return proofread(result,"bs")
}
