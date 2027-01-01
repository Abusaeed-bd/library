package io.github.abusaeedbd.library

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class Me(val role: String?, val email: String, val name: String?) { val owner get() = role == "owner" }
class Member(val id: String, val email: String, val name: String?, val role: String)
class Found(val title: String?, val author: String?, val publisher: String?, val year: String?, val cover: String?)
class ApiError(message: String, val code: Int = 0) : Exception(message)
class NeedLogin : Exception()

interface Api {
    fun hasSession(): Boolean
    suspend fun login(email: String, password: String)
    suspend fun logout()
    suspend fun me(): Me
    suspend fun books(owner: Boolean): List<JSONObject>
    suspend fun insert(row: JSONObject): JSONObject
    suspend fun update(id: String, row: JSONObject): JSONObject
    suspend fun delete(id: String)
    suspend fun upload(id: String, jpeg: ByteArray): String
    suspend fun members(): List<Member>
    suspend fun addMember(email: String, name: String)
    suspend fun removeMember(id: String)
    suspend fun byIsbn(isbn: String): Found?
    suspend fun covers(words: String): List<Pair<Int, String>>
    /* Tables added by setup/upgrade-2.sql. [where] is a filter such as "id=eq.5"; build values with [eq]. */
    suspend fun all(table: String, order: String): List<JSONObject>
    suspend fun put(table: String, row: JSONObject, unique: String? = null): JSONObject
    suspend fun patch(table: String, where: String, row: JSONObject): List<JSONObject>
    suspend fun erase(table: String, where: String)
    suspend fun call(name: String, args: JSONObject = JSONObject()): String
}
fun eq(column: String, value: String) = "$column=eq." + java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

/** Tests replace this with a stand-in. */
object Deps { var api: (Context) -> Api = { SupabaseApi(it.applicationContext) } }

class SupabaseApi(ctx: Context) : Api {
    private val base = "https://gpacvbihlozcwwkckpgd.supabase.co"
    private val key = "sb_publishable_Tfmoe6iKEY4JEBCpuax5iA_0f_FvDQp" // public by design; access rules live in the database
    private val http = OkHttpClient.Builder().connectTimeout(12, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).build()
    private val prefs = ctx.getSharedPreferences("session", Context.MODE_PRIVATE)
    private val lock = Mutex()
    private val json = "application/json".toMediaType()

    override fun hasSession() = prefs.contains("refresh")

    private suspend fun send(method: String, url: String, body: RequestBody? = null, token: String? = null, prefer: String? = null): String = withContext(Dispatchers.IO) {
        val b = Request.Builder().url(url).method(method, body ?: if (method == "POST" || method == "PATCH") "".toRequestBody(json) else null)
        if (url.startsWith(base)) b.header("apikey", key)
        if (token != null) b.header("Authorization", "Bearer $token")
        if (prefer != null) b.header("Prefer", prefer)
        http.newCall(b.build()).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) {
                val j = try { JSONObject(text) } catch (e: Exception) { JSONObject() }
                throw ApiError(listOfNotNull(j.str("code"), j.str("msg") ?: j.str("message") ?: j.str("error_description") ?: "HTTP ${r.code}").joinToString(": "), r.code)
            }
            text
        }
    }

    private fun keep(text: String) {
        val j = JSONObject(text); val user = j.getJSONObject("user")
        prefs.edit().putString("access", j.getString("access_token")).putString("refresh", j.getString("refresh_token"))
            .putLong("until", System.currentTimeMillis() + j.getLong("expires_in") * 1000)
            .putString("uid", user.getString("id")).putString("email", user.str("email")).apply()
    }

    private suspend fun token(force: Boolean = false): String = lock.withLock {
        val refresh = prefs.getString("refresh", null) ?: throw NeedLogin()
        if (force || prefs.getLong("until", 0) - 60_000 < System.currentTimeMillis()) {
            try {
                keep(send("POST", "$base/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", refresh).toString().toRequestBody(json)))
            } catch (e: ApiError) {
                if (e.code in 400..403) { prefs.edit().clear().apply(); throw NeedLogin() }
                throw e
            }
        }
        prefs.getString("access", null) ?: throw NeedLogin()
    }

    private suspend fun rest(method: String, path: String, body: RequestBody? = null, prefer: String? = null): String =
        try { send(method, "$base/$path", body, token(), prefer) }
        catch (e: ApiError) { if (e.code != 401) throw e; send(method, "$base/$path", body, token(force = true), prefer) }

    private fun rows(text: String) = JSONArray(text).let { a -> List(a.length()) { a.getJSONObject(it) } }

    override suspend fun login(email: String, password: String) =
        keep(send("POST", "$base/auth/v1/token?grant_type=password", JSONObject().put("email", email).put("password", password).toString().toRequestBody(json)))

    override suspend fun logout() {
        try { rest("POST", "auth/v1/logout?scope=local") } catch (e: Exception) { /* the phone forgets the session either way */ }
        prefs.edit().clear().apply()
    }

    override suspend fun me(): Me {
        val access = token()
        check(access.isNotEmpty())
        val row = rows(rest("GET", "rest/v1/library_members?select=role,name&user_id=eq.${prefs.getString("uid", "")}")).firstOrNull()
        return Me(row?.str("role"), prefs.getString("email", "").orEmpty(), row?.str("name"))
    }

    override suspend fun books(owner: Boolean): List<JSONObject> {
        val all = ArrayList<JSONObject>()
        while (true) {
            val page = rows(rest("GET", "rest/v1/${if (owner) "books" else "family_books"}?select=*&order=created_at.desc,id&limit=1000&offset=${all.size}"))
            all += page
            if (page.size < 1000) return all
        }
    }

    override suspend fun insert(row: JSONObject): JSONObject = try {
        rows(rest("POST", "rest/v1/books", row.toString().toRequestBody(json), "return=representation")).first()
    } catch (e: ApiError) {
        // The same book arrived earlier, but the answer was lost on the way
        if (e.code != 409) throw e
        rows(rest("GET", "rest/v1/books?select=*&id=eq.${row.getString("id")}")).firstOrNull() ?: throw e
    }

    override suspend fun update(id: String, row: JSONObject): JSONObject =
        rows(rest("PATCH", "rest/v1/books?id=eq.$id", row.toString().toRequestBody(json), "return=representation")).firstOrNull() ?: throw ApiError("404", 404)

    override suspend fun delete(id: String) { rest("DELETE", "rest/v1/books?id=eq.$id") }

    override suspend fun upload(id: String, jpeg: ByteArray): String {
        val path = "book-covers/$id/${System.currentTimeMillis()}.jpg"
        rest("POST", "storage/v1/object/$path", jpeg.toRequestBody("image/jpeg".toMediaType()))
        return "$base/storage/v1/object/public/$path"
    }

    override suspend fun all(table: String, order: String): List<JSONObject> {
        val all = ArrayList<JSONObject>()
        while (true) { val page = rows(rest("GET", "rest/v1/$table?${if ("select=" in order) "" else "select=*&"}order=$order&limit=1000&offset=${all.size}")); all += page; if (page.size < 1000) return all }
    }
    override suspend fun put(table: String, row: JSONObject, unique: String?): JSONObject =
        rows(rest("POST", "rest/v1/$table" + if (unique == null) "" else "?on_conflict=$unique", row.toString().toRequestBody(json), if (unique == null) "return=representation" else "return=representation,resolution=merge-duplicates")).first()
    override suspend fun patch(table: String, where: String, row: JSONObject) = rows(rest("PATCH", "rest/v1/$table?$where", row.toString().toRequestBody(json), "return=representation"))
    override suspend fun erase(table: String, where: String) { rest("DELETE", "rest/v1/$table?$where") }
    override suspend fun call(name: String, args: JSONObject) = rest("POST", "rest/v1/rpc/$name", args.toString().toRequestBody(json))

    override suspend fun members() = rows(rest("GET", "rest/v1/library_members?select=*&order=role.desc")).map { Member(it.getString("user_id"), it.str("email").orEmpty(), it.str("name"), it.getString("role")) }
    override suspend fun addMember(email: String, name: String) { rest("POST", "rest/v1/rpc/add_library_member", JSONObject().put("member_email", email).put("member_name", name).toString().toRequestBody(json)) }
    override suspend fun removeMember(id: String) { rest("DELETE", "rest/v1/library_members?user_id=eq.$id") }

    /* Open Library: details and real covers */
    override suspend fun byIsbn(isbn: String): Found? {
        val a = JSONObject(send("GET", "https://openlibrary.org/api/books?bibkeys=ISBN:$isbn&jscmd=data&format=json")).optJSONObject("ISBN:$isbn") ?: return null
        fun names(k: String) = a.optJSONArray(k)?.let { l -> List(l.length()) { l.getJSONObject(it).str("name") }.filterNotNull() }.orEmpty()
        val cover = a.optJSONObject("cover")
        return Found(a.str("title"), names("authors").joinToString(", ").ifBlank { null }, names("publishers").firstOrNull(),
            a.str("publish_date")?.let { Regex("\\d{4}").find(it)?.value }, (cover?.str("large") ?: cover?.str("medium"))?.replace("http://", "https://"))
    }

    override suspend fun covers(words: String): List<Pair<Int, String>> {
        val url = "https://openlibrary.org/search.json".toHttpUrl().newBuilder().addQueryParameter("q", words).addQueryParameter("limit", "40").addQueryParameter("fields", "title,cover_i").build()
        val docs = JSONObject(send("GET", url.toString())).optJSONArray("docs") ?: return emptyList()
        return List(docs.length()) { docs.getJSONObject(it) }.filter { it.optInt("cover_i") > 0 }.take(12).map { it.getInt("cover_i") to it.str("title").orEmpty() }
    }
}
