package com.ashrdev.aznd.platform.json

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray as KJsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject as KJsonObject
import kotlinx.serialization.json.JsonPrimitive

// A multiplatform replacement for Android's org.json, with the same class and method names so the app's
// hand-written JSON code moves over by changing imports. Behaviour follows AOSP libcore org.json exactly:
//  - objects keep insertion order; put(name, null) removes the name; NaN/Infinity are rejected;
//  - opt*/get* coerce the same way (optInt("5") == 5, optString(5) == "5", optString(NULL) == "null");
//  - numbers parse to Int, then Long, then Double (with 0x hex and leading-0 octal like JSONTokener);
//  - output is byte-identical: no spaces, '/' escaped as "\/", whole doubles written without ".0",
//    and toString(indent) uses the same layout.
// Parsing is done by kotlinx.serialization (lenient), then converted to these value types.

/** Thrown for malformed JSON, missing values and type mismatches (org.json.JSONException). */
class JSONException(message: String?, cause: Throwable? = null) : RuntimeException(message, cause)

/** Writes [value] as JSON text into [out]; [indent] is null for compact output. */
private class Stringer(private val indent: String?) {
    val out = StringBuilder()
    private enum class Scope { EMPTY_ARRAY, NONEMPTY_ARRAY, EMPTY_OBJECT, DANGLING_KEY, NONEMPTY_OBJECT }
    private val stack = ArrayList<Scope>()

    private fun newline() {
        if (indent == null) return
        out.append('\n')
        repeat(stack.size) { out.append(indent) }
    }

    private fun beforeValue() {
        if (stack.isEmpty()) return
        when (stack.last()) {
            Scope.EMPTY_ARRAY -> { stack[stack.size - 1] = Scope.NONEMPTY_ARRAY; newline() }
            Scope.NONEMPTY_ARRAY -> { out.append(','); newline() }
            Scope.DANGLING_KEY -> { out.append(if (indent == null) ":" else ": "); stack[stack.size - 1] = Scope.NONEMPTY_OBJECT }
            else -> throw JSONException("Nesting problem")
        }
    }

    private fun open(empty: Scope, bracket: Char) { beforeValue(); stack.add(empty); out.append(bracket) }

    private fun close(nonempty: Scope, bracket: Char) {
        val context = stack.removeAt(stack.size - 1)
        if (context == nonempty) newline()
        out.append(bracket)
    }

    fun key(name: String) {
        when (stack.last()) {
            Scope.NONEMPTY_OBJECT -> out.append(',')
            Scope.EMPTY_OBJECT -> {}
            else -> throw JSONException("Nesting problem")
        }
        newline()
        stack[stack.size - 1] = Scope.DANGLING_KEY
        string(name)
    }

    fun value(value: Any?) {
        when (value) {
            is JSONArray -> { open(Scope.EMPTY_ARRAY, '['); for (v in value.values) value(v); close(Scope.NONEMPTY_ARRAY, ']') }
            is JSONObject -> { open(Scope.EMPTY_OBJECT, '{'); for ((k, v) in value.map) { key(k); value(v) }; close(Scope.NONEMPTY_OBJECT, '}') }
            else -> {
                beforeValue()
                when {
                    value == null || value === JSONObject.NULL -> out.append("null")
                    value is Boolean -> out.append(value)
                    value is Number -> out.append(JSONObject.numberToString(value))
                    else -> string(value.toString())
                }
            }
        }
    }

    fun string(s: String) {
        out.append('"')
        for (c in s) {
            when (c) {
                '"', '\\', '/' -> out.append('\\').append(c)
                '\t' -> out.append("\\t")
                '\b' -> out.append("\\b")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\u000C' -> out.append("\\f")
                else -> if (c.code <= 0x1F) out.append("\\u").append(c.code.toString(16).padStart(4, '0')) else out.append(c)
            }
        }
        out.append('"')
    }
}

/** Value coercions shared by JSONObject and JSONArray (libcore org.json.JSON). */
internal object JsonCoerce {
    fun checkDouble(d: Double): Double {
        if (d.isInfinite() || d.isNaN()) throw JSONException("Forbidden numeric value: $d")
        return d
    }

    fun toBoolean(v: Any?): Boolean? = when (v) {
        is Boolean -> v
        is String -> when {
            v.equals("true", ignoreCase = true) -> true
            v.equals("false", ignoreCase = true) -> false
            else -> null
        }
        else -> null
    }

    fun toDouble(v: Any?): Double? = when (v) {
        is Double -> v
        is Number -> v.toDouble()
        is String -> v.trim().toDoubleOrNull()
        else -> null
    }

    fun toInteger(v: Any?): Int? = when (v) {
        is Int -> v
        is Number -> v.toInt()
        is String -> v.trim().toDoubleOrNull()?.toInt()
        else -> null
    }

    fun toLong(v: Any?): Long? = when (v) {
        is Long -> v
        is Number -> v.toLong()
        is String -> v.trim().toDoubleOrNull()?.toLong()
        else -> null
    }

    fun toStr(v: Any?): String? = when (v) {
        is String -> v
        null -> null
        else -> v.toString()
    }

    fun typeMismatch(indexOrName: Any, actual: Any?, required: String): JSONException =
        if (actual == null) JSONException("Value at $indexOrName is null.")
        else JSONException("Value $actual at $indexOrName of type ${actual::class.simpleName} cannot be converted to $required")

    /** libcore JSONObject.wrap: collections and maps become JSON containers, everything else is kept or stringified. */
    fun wrap(o: Any?): Any? = when (o) {
        null -> JSONObject.NULL
        is JSONArray, is JSONObject -> o
        JSONObject.NULL -> o
        is Collection<*> -> JSONArray(o)
        is Array<*> -> JSONArray(o.toList())
        is Map<*, *> -> JSONObject(o)
        is Boolean, is Byte, is Char, is Double, is Float, is Int, is Long, is Short, is String -> o
        else -> o.toString()
    }

    private val parser = Json { isLenient = true }

    fun parse(text: String): Any? {
        val element = try {
            parser.parseToJsonElement(text)
        } catch (e: SerializationException) {
            throw JSONException(e.message, e)
        } catch (e: IllegalArgumentException) {
            throw JSONException(e.message, e)
        }
        return fromElement(element)
    }

    private fun fromElement(e: JsonElement): Any? = when (e) {
        is KJsonObject -> JSONObject().also { o -> for ((k, v) in e) o.map[k] = fromElement(v) }
        is KJsonArray -> JSONArray().also { a -> for (v in e) a.values.add(fromElement(v)) }
        JsonNull -> JSONObject.NULL
        is JsonPrimitive -> if (e.isString) e.content else literal(e.content)
    }

    /** JSONTokener.readLiteral for an unquoted token. */
    fun literal(text: String): Any {
        if (text.isEmpty()) throw JSONException("Expected literal value")
        if (text.equals("null", ignoreCase = true)) return JSONObject.NULL
        if (text.equals("true", ignoreCase = true)) return true
        if (text.equals("false", ignoreCase = true)) return false
        if (text.indexOf('.') == -1) {
            var number = text
            var base = 10
            if (number.startsWith("0x") || number.startsWith("0X")) { number = number.substring(2); base = 16 }
            else if (number.startsWith("0") && number.length > 1) { number = number.substring(1); base = 8 }
            val asLong = number.toLongOrNull(base)
            if (asLong != null) return if (asLong in Int.MIN_VALUE..Int.MAX_VALUE) asLong.toInt() else asLong
        }
        return text.toDoubleOrNull() ?: text
    }

    fun write(value: Any, indentSpaces: Int?): String {
        val s = Stringer(indentSpaces?.let { " ".repeat(it) })
        s.value(value)
        return s.out.toString()
    }
}

class JSONObject() {
    internal val map = LinkedHashMap<String, Any?>()

    /** Copies [copyFrom], wrapping nested collections and maps. */
    constructor(copyFrom: Map<*, *>) : this() {
        for ((k, v) in copyFrom) map[k as? String ?: throw NullPointerException("key == null")] = JsonCoerce.wrap(v)
    }

    /** Parses [json]; throws [JSONException] if it isn't a JSON object. */
    constructor(json: String) : this() {
        val v = JsonCoerce.parse(json)
        if (v !is JSONObject) throw JSONException("Value $v of type ${v?.let { it::class.simpleName }} cannot be converted to JSONObject")
        map.putAll(v.map)
    }

    fun length(): Int = map.size

    fun put(name: String, value: Boolean): JSONObject { map[name] = value; return this }
    fun put(name: String, value: Double): JSONObject { map[name] = JsonCoerce.checkDouble(value); return this }
    fun put(name: String, value: Int): JSONObject { map[name] = value; return this }
    fun put(name: String, value: Long): JSONObject { map[name] = value; return this }
    fun put(name: String, value: Any?): JSONObject {
        if (value == null) { map.remove(name); return this }
        if (value is Number) JsonCoerce.checkDouble(value.toDouble())
        map[name] = value
        return this
    }

    fun putOpt(name: String?, value: Any?): JSONObject = if (name == null || value == null) this else put(name, value)

    fun remove(name: String?): Any? = map.remove(name)
    fun isNull(name: String?): Boolean { val v = map[name]; return v == null || v === NULL }
    fun has(name: String?): Boolean = map.containsKey(name)

    fun get(name: String): Any = map[name] ?: throw JSONException("No value for $name")
    fun opt(name: String?): Any? = map[name]

    fun getBoolean(name: String): Boolean { val o = get(name); return JsonCoerce.toBoolean(o) ?: throw JsonCoerce.typeMismatch(name, o, "boolean") }
    fun optBoolean(name: String?): Boolean = optBoolean(name, false)
    fun optBoolean(name: String?, fallback: Boolean): Boolean = JsonCoerce.toBoolean(opt(name)) ?: fallback

    fun getDouble(name: String): Double { val o = get(name); return JsonCoerce.toDouble(o) ?: throw JsonCoerce.typeMismatch(name, o, "double") }
    fun optDouble(name: String?): Double = optDouble(name, Double.NaN)
    fun optDouble(name: String?, fallback: Double): Double = JsonCoerce.toDouble(opt(name)) ?: fallback

    fun getInt(name: String): Int { val o = get(name); return JsonCoerce.toInteger(o) ?: throw JsonCoerce.typeMismatch(name, o, "int") }
    fun optInt(name: String?): Int = optInt(name, 0)
    fun optInt(name: String?, fallback: Int): Int = JsonCoerce.toInteger(opt(name)) ?: fallback

    fun getLong(name: String): Long { val o = get(name); return JsonCoerce.toLong(o) ?: throw JsonCoerce.typeMismatch(name, o, "long") }
    fun optLong(name: String?): Long = optLong(name, 0L)
    fun optLong(name: String?, fallback: Long): Long = JsonCoerce.toLong(opt(name)) ?: fallback

    fun getString(name: String): String = JsonCoerce.toStr(get(name))!!
    fun optString(name: String?): String = optString(name, "")
    fun optString(name: String?, fallback: String): String = JsonCoerce.toStr(opt(name)) ?: fallback

    fun getJSONArray(name: String): JSONArray { val o = get(name); return o as? JSONArray ?: throw JsonCoerce.typeMismatch(name, o, "JSONArray") }
    fun optJSONArray(name: String?): JSONArray? = opt(name) as? JSONArray

    fun getJSONObject(name: String): JSONObject { val o = get(name); return o as? JSONObject ?: throw JsonCoerce.typeMismatch(name, o, "JSONObject") }
    fun optJSONObject(name: String?): JSONObject? = opt(name) as? JSONObject

    fun keys(): Iterator<String> = map.keys.iterator()
    fun names(): JSONArray? = if (map.isEmpty()) null else JSONArray(map.keys.toList())

    override fun toString(): String = JsonCoerce.write(this, null)
    fun toString(indentSpaces: Int): String = JsonCoerce.write(this, indentSpaces)

    companion object {
        /** The JSON null value (a sentinel distinct from a missing name). Equal to itself and to Kotlin null. */
        val NULL: Any = object {
            override fun equals(other: Any?): Boolean = other === this || other == null
            override fun hashCode(): Int = 0
            override fun toString(): String = "null"
        }

        /** [data] as a quoted, escaped JSON string. */
        fun quote(data: String?): String {
            if (data == null) return "\"\""
            return JsonCoerce.write(data, null)
        }

        fun wrap(o: Any?): Any? = JsonCoerce.wrap(o)

        /** libcore JSONObject.numberToString: whole values print without ".0"; -0.0 prints "-0". */
        fun numberToString(number: Number): String {
            val d = number.toDouble()
            JsonCoerce.checkDouble(d)
            if (number is Double && number == -0.0 && 1.0 / number < 0) return "-0"
            val l = number.toLong()
            if (d == l.toDouble()) return l.toString()
            return number.toString()
        }
    }
}

class JSONArray() {
    internal val values = ArrayList<Any?>()

    /** Copies [copyFrom], wrapping nested collections and maps. */
    constructor(copyFrom: Collection<*>) : this() {
        for (v in copyFrom) values.add(JsonCoerce.wrap(v))
    }

    /** Parses [json]; throws [JSONException] if it isn't a JSON array. */
    constructor(json: String) : this() {
        val v = JsonCoerce.parse(json)
        if (v !is JSONArray) throw JSONException("Value $v of type ${v?.let { it::class.simpleName }} cannot be converted to JSONArray")
        values.addAll(v.values)
    }

    fun length(): Int = values.size

    fun put(value: Boolean): JSONArray { values.add(value); return this }
    fun put(value: Double): JSONArray { values.add(JsonCoerce.checkDouble(value)); return this }
    fun put(value: Int): JSONArray { values.add(value); return this }
    fun put(value: Long): JSONArray { values.add(value); return this }
    fun put(value: Any?): JSONArray { values.add(value); return this }

    fun put(index: Int, value: Any?): JSONArray {
        if (value is Number) JsonCoerce.checkDouble(value.toDouble())
        while (values.size <= index) values.add(null)
        values[index] = value
        return this
    }

    fun isNull(index: Int): Boolean { val v = opt(index); return v == null || v === JSONObject.NULL }

    fun get(index: Int): Any {
        if (index < 0 || index >= values.size) throw JSONException("Index $index out of range [0..${values.size})")
        return values[index] ?: throw JSONException("Value at $index is null.")
    }

    fun opt(index: Int): Any? = if (index < 0 || index >= values.size) null else values[index]

    fun remove(index: Int): Any? = if (index < 0 || index >= values.size) null else values.removeAt(index)

    fun getBoolean(index: Int): Boolean { val o = get(index); return JsonCoerce.toBoolean(o) ?: throw JsonCoerce.typeMismatch(index, o, "boolean") }
    fun optBoolean(index: Int): Boolean = optBoolean(index, false)
    fun optBoolean(index: Int, fallback: Boolean): Boolean = JsonCoerce.toBoolean(opt(index)) ?: fallback

    fun getDouble(index: Int): Double { val o = get(index); return JsonCoerce.toDouble(o) ?: throw JsonCoerce.typeMismatch(index, o, "double") }
    fun optDouble(index: Int): Double = optDouble(index, Double.NaN)
    fun optDouble(index: Int, fallback: Double): Double = JsonCoerce.toDouble(opt(index)) ?: fallback

    fun getInt(index: Int): Int { val o = get(index); return JsonCoerce.toInteger(o) ?: throw JsonCoerce.typeMismatch(index, o, "int") }
    fun optInt(index: Int): Int = optInt(index, 0)
    fun optInt(index: Int, fallback: Int): Int = JsonCoerce.toInteger(opt(index)) ?: fallback

    fun getLong(index: Int): Long { val o = get(index); return JsonCoerce.toLong(o) ?: throw JsonCoerce.typeMismatch(index, o, "long") }
    fun optLong(index: Int): Long = optLong(index, 0L)
    fun optLong(index: Int, fallback: Long): Long = JsonCoerce.toLong(opt(index)) ?: fallback

    fun getString(index: Int): String = JsonCoerce.toStr(get(index))!!
    fun optString(index: Int): String = optString(index, "")
    fun optString(index: Int, fallback: String): String = JsonCoerce.toStr(opt(index)) ?: fallback

    fun getJSONArray(index: Int): JSONArray { val o = get(index); return o as? JSONArray ?: throw JsonCoerce.typeMismatch(index, o, "JSONArray") }
    fun optJSONArray(index: Int): JSONArray? = opt(index) as? JSONArray

    fun getJSONObject(index: Int): JSONObject { val o = get(index); return o as? JSONObject ?: throw JsonCoerce.typeMismatch(index, o, "JSONObject") }
    fun optJSONObject(index: Int): JSONObject? = opt(index) as? JSONObject

    override fun toString(): String = JsonCoerce.write(this, null)
    fun toString(indentSpaces: Int): String = JsonCoerce.write(this, indentSpaces)
}
