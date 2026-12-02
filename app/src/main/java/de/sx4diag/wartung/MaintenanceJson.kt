package de.sx4diag.wartung

import org.json.JSONArray
import org.json.JSONObject

/**
 * JSON-Form des Wartungsbuchs (Datei lokal und in Google Drive), aus der T4-App übernommen und um die
 * SX4-Angaben ergänzt (Fahrbedingungen, Ausführung, Erstzulassung).
 * Unbekannte Felder werden beim Lesen ignoriert, fehlende bekommen ihre Vorgabe.
 */
object MaintenanceJson {
    const val FORMAT = "sx4diag-wartungsbuch"
    const val VERSION = 1

    fun write(book: MaintenanceBook): String {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", VERSION)
        root.put("aktuellerKm", book.currentKm ?: JSONObject.NULL)
        root.put("mailAn", book.mailTo)
        root.put("erstzulassung", book.firstRegistration.iso())
        root.put("bedingungen", JSONArray(book.conditions.map { it.name }.sorted()))
        root.put("zuendkerzen", book.sparkPlugs.name)
        root.put("kuehlmittel", book.coolant.name)
        root.put("getriebeoel", book.gearOil.name)
        root.put("trommelbremsen", book.drumBrakes)
        val iv = JSONObject()
        book.intervals.toSortedMap().forEach { (id, o) ->
            iv.put(id, JSONObject().put("km", o.km ?: JSONObject.NULL).put("monate", o.months ?: JSONObject.NULL))
        }
        root.put("intervalle", iv)
        val arr = JSONArray()
        book.entries.forEach { arr.put(entryToJson(it)) }
        root.put("eintraege", arr)
        return root.toString(2)
    }

    fun read(json: String): MaintenanceBook {
        val root = JSONObject(json)
        val d = MaintenanceBook()
        val entries = root.optJSONArray("eintraege")?.let { a -> (0 until a.length()).map { entryFromJson(a.getJSONObject(it)) } }
            ?: emptyList()
        val intervals = root.optJSONObject("intervalle")?.let { o ->
            o.keys().asSequence().associateWith { k ->
                val v = o.getJSONObject(k)
                IntervalOverride(optInt(v, "km"), optInt(v, "monate"))
            }
        } ?: emptyMap()
        val conditions = root.optJSONArray("bedingungen")?.let { a ->
            (0 until a.length()).mapNotNull { Condition.parse(a.optString(it)) }.toSet()
        } ?: emptySet()
        return MaintenanceBook(
            entries = entries,
            intervals = intervals,
            currentKm = optInt(root, "aktuellerKm"),
            mailTo = root.optString("mailAn", d.mailTo),
            conditions = conditions,
            sparkPlugs = enumOr(optString(root, "zuendkerzen"), d.sparkPlugs),
            coolant = enumOr(optString(root, "kuehlmittel"), d.coolant),
            gearOil = enumOr(optString(root, "getriebeoel"), d.gearOil),
            drumBrakes = if (root.has("trommelbremsen")) root.optBoolean("trommelbremsen", d.drumBrakes) else d.drumBrakes,
            firstRegistration = PartDate.parseIso(optString(root, "erstzulassung")) ?: d.firstRegistration,
        )
    }

    /**
     * Für Dateien, die die App-Daten ersetzen sollen (Drive): nur ein echtes SX4-Wartungsbuch mit mindestens
     * einem Eintrag, sonst [IllegalArgumentException]. So ersetzt nie ein leeres oder fremdes JSON
     * (z. B. das T4-Wartungsbuch) alle Daten.
     */
    fun readStrict(json: String): MaintenanceBook {
        val root = runCatching { JSONObject(json) }.getOrElse { throw IllegalArgumentException("kein gültiges JSON", it) }
        require(root.optString("format") == FORMAT) {
            if (root.optString("format") == "t4diag-wartungsbuch") "das ist das Wartungsbuch des T4, nicht des SX4"
            else "keine SX4-Wartungsbuch-Datei"
        }
        require(root.optJSONArray("eintraege") != null) { "keine Einträge in der Datei" }
        val book = read(json)
        require(book.entries.isNotEmpty()) { "keine Einträge in der Datei" }
        return book
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    private fun entryToJson(e: Entry) = JSONObject().apply {
        put("id", e.id)
        put("datum", e.date?.iso() ?: JSONObject.NULL)
        put("km", e.km ?: JSONObject.NULL)
        put("art", e.kind.name)
        put("titel", e.title)
        put("text", e.text)
        put("kosten", e.cost ?: JSONObject.NULL)
        put("werkstatt", e.workshop)
        put("erledigt", JSONArray(e.done.sorted()))
    }

    private fun entryFromJson(o: JSONObject): Entry = Entry(
        id = o.getString("id"),
        date = PartDate.parseIso(optString(o, "datum")),
        km = optInt(o, "km"),
        kind = EntryKind.parse(optString(o, "art")),
        title = o.optString("titel", ""),
        text = o.optString("text", ""),
        cost = if (o.isNull("kosten")) null else o.optDouble("kosten").takeUnless { it.isNaN() },
        workshop = o.optString("werkstatt", ""),
        done = o.optJSONArray("erledigt")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet(),
    )

    private fun optInt(o: JSONObject, key: String): Int? =
        if (!o.has(key) || o.isNull(key)) null else o.optInt(key, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }

    private fun optString(o: JSONObject, key: String): String? =
        if (!o.has(key) || o.isNull(key)) null else o.optString(key)
}
