package com.linuxacme.voiletpan.data.api

import com.linuxacme.voiletpan.data.auth.LocateSign
import com.linuxacme.voiletpan.data.model.AppSettings
import com.linuxacme.voiletpan.data.model.BaiduAuthCredentials
import com.linuxacme.voiletpan.data.model.BaiduFriend
import com.linuxacme.voiletpan.data.model.BaiduGroup
import com.linuxacme.voiletpan.data.model.MboxSharedEntry
import com.linuxacme.voiletpan.data.model.ShareListResult
import com.linuxacme.voiletpan.data.model.CreateFileResponse
import com.linuxacme.voiletpan.data.model.FileItem
import com.linuxacme.voiletpan.data.model.FileListResponse
import com.linuxacme.voiletpan.data.model.PrecreateResponse
import com.linuxacme.voiletpan.data.model.QuotaInfo
import com.linuxacme.voiletpan.data.model.SortField
import com.linuxacme.voiletpan.data.model.UploadChunkResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class DownloadCandidate(
    val url: String,
    val userAgent: String,
    val cookie: String,
    val useChunkedRange: Boolean = true,
    val sourceLabel: String = "locatedownload"
)

class BaiduPanApiClient {

    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val downloadClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private fun executeJson(request: Request): String {
        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}: ${body.take(200)}")
            }
            return body
        }
    }

    suspend fun verifyAndFetchAccount(
        creds: BaiduAuthCredentials,
        webUa: String = AppSettings.DEFAULT_WEB_UA
    ): BaiduAuthCredentials = withContext(Dispatchers.IO) {
        val cookie = creds.cookieHeader()
        val loginUrl = "https://pan.baidu.com/api/loginStatus?clienttype=0&app_id=250528&web=1"
        val loginReq = Request.Builder()
            .url(loginUrl)
            .header("Cookie", cookie)
            .header("User-Agent", webUa)
            .header("Referer", "https://pan.baidu.com/disk/home")
            .get()
            .build()

        val loginBody = executeJson(loginReq)
        val loginRoot = json.parseToJsonElement(loginBody).jsonObject
        val errno = loginRoot["errno"]?.jsonPrimitive?.intOrNull ?: -1
        if (errno != 0) {
            throw IOException("登录凭证无效或已过期 (errno=$errno)")
        }

        val loginInfo = loginRoot["login_info"]?.jsonObject
        var uid = loginInfo?.get("uk")?.jsonPrimitive?.longOrNull
            ?: loginInfo?.get("uid")?.jsonPrimitive?.longOrNull
            ?: creds.uid
        var username = loginInfo?.get("username")?.jsonPrimitive?.content
            ?: loginInfo?.get("display_name")?.jsonPrimitive?.content
            ?: creds.username
        var avatar = loginInfo?.get("photo")?.jsonPrimitive?.content ?: creds.avatarUrl
        var bdstoken = loginInfo?.get("bdstoken")?.jsonPrimitive?.content.orEmpty()

        if (bdstoken.isBlank()) {
            bdstoken = runCatching { fetchBdsToken(creds, webUa) }.getOrDefault(creds.bdstoken)
        }

        val loginVip = com.linuxacme.voiletpan.data.auth.VipInfoParser.parseLoginInfoVip(loginInfo)
        val xpanUinfo = runCatching { fetchXpanUinfo(creds, webUa) }.getOrNull()
        if (xpanUinfo != null) {
            if (uid == 0L && xpanUinfo.uk > 0L) uid = xpanUinfo.uk
            if (username.isBlank() && xpanUinfo.username.isNotBlank()) username = xpanUinfo.username
            if (avatar.isBlank() && xpanUinfo.avatarUrl.isNotBlank()) avatar = xpanUinfo.avatarUrl
        }
        val membershipVip = runCatching { fetchMembershipVipType(creds, webUa) }.getOrDefault(0)
        val vipType = maxOf(loginVip, xpanUinfo?.vipType ?: 0, membershipVip)

        creds.copy(
            uid = uid,
            username = username.ifBlank { "百度网盘用户" },
            avatarUrl = avatar,
            bdstoken = bdstoken,
            vipType = vipType
        )
    }

    private fun fetchBdsToken(creds: BaiduAuthCredentials, webUa: String): String {
        val url = "https://pan.baidu.com/api/gettemplatevariable".toHttpUrl().newBuilder()
            .addQueryParameter("clienttype", "0")
            .addQueryParameter("app_id", "250528")
            .addQueryParameter("web", "1")
            .addQueryParameter("fields", """["bdstoken"]""")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Cookie", creds.cookieHeader())
            .header("User-Agent", webUa)
            .header("Referer", "https://pan.baidu.com/disk/home")
            .get()
            .build()
        val body = executeJson(req)
        val root = json.parseToJsonElement(body).jsonObject
        return root["result"]?.jsonObject?.get("bdstoken")?.jsonPrimitive?.content.orEmpty()
    }

    private fun fetchXpanUinfo(
        creds: BaiduAuthCredentials,
        webUa: String
    ): com.linuxacme.voiletpan.data.auth.XpanUinfoResult {
        val url = "https://pan.baidu.com/rest/2.0/xpan/nas?method=uinfo&clienttype=0&app_id=250528&web=1"
        val req = Request.Builder()
            .url(url)
            .header("Cookie", creds.cookieHeader())
            .header("User-Agent", webUa)
            .header("Referer", "https://pan.baidu.com/disk/home")
            .get()
            .build()
        val body = executeJson(req)
        return com.linuxacme.voiletpan.data.auth.VipInfoParser.parseXpanUinfo(body)
    }

    private fun fetchMembershipVipType(creds: BaiduAuthCredentials, webUa: String): Int {
        val url = "https://pan.baidu.com/rest/2.0/membership/user?method=query&clienttype=0&app_id=250528&web=1"
        val req = Request.Builder()
            .url(url)
            .header("Cookie", creds.cookieHeader())
            .header("User-Agent", webUa)
            .header("Referer", "https://pan.baidu.com/disk/home")
            .get()
            .build()
        val body = executeJson(req)
        return com.linuxacme.voiletpan.data.auth.VipInfoParser.parseMembershipQuery(body)
    }

    suspend fun getQuota(
        creds: BaiduAuthCredentials,
        webUa: String = AppSettings.DEFAULT_WEB_UA
    ): QuotaInfo = withContext(Dispatchers.IO) {
        val url = "https://pan.baidu.com/api/quota?checkfree=1&checkexpire=1"
        val req = Request.Builder()
            .url(url)
            .header("Cookie", creds.cookieHeader())
            .header("User-Agent", webUa)
            .get()
            .build()
        val body = executeJson(req)
        val quota = json.decodeFromString(QuotaInfo.serializer(), body)
        if (quota.errno != 0) throw IOException("获取空间配额失败 (errno=${quota.errno})")
        quota
    }

    suspend fun listFiles(
        creds: BaiduAuthCredentials,
        dir: String,
        order: SortField = SortField.NAME,
        desc: Boolean = false,
        page: Int = 1,
        num: Int = 200,
        mobileUa: String = AppSettings.DEFAULT_MOBILE_UA
    ): List<FileItem> = withContext(Dispatchers.IO) {
        val url = "https://pan.baidu.com/rest/2.0/xpan/file".toHttpUrl().newBuilder()
            .addQueryParameter("method", "list")
            .addQueryParameter("order", order.apiValue)
            .addQueryParameter("desc", if (desc) "1" else "0")
            .addQueryParameter("showempty", "0")
            .addQueryParameter("web", "1")
            .addQueryParameter("page", page.toString())
            .addQueryParameter("num", num.toString())
            .addQueryParameter("dir", dir)
            .addQueryParameter("t", System.currentTimeMillis().toString())
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Cookie", creds.cookieHeader())
            .header("User-Agent", mobileUa)
            .get()
            .build()
        val body = executeJson(req)
        val resp = json.decodeFromString(FileListResponse.serializer(), body)
        if (resp.errno != 0) throw IOException("获取目录失败 (errno=${resp.errno}): ${resp.errmsg}")
        resp.list
    }

    /**
     * Recursively walks a remote folder with pagination and returns pairs of (fileItem, relativeSubDir).
     * For example, downloading folder "/Photos" with file "/Photos/2026/a.jpg" yields relativeSubDir = "Photos/2026".
     */
    suspend fun listFilesRecursive(
        creds: BaiduAuthCredentials,
        folderItem: FileItem,
        mobileUa: String = AppSettings.DEFAULT_MOBILE_UA
    ): List<Pair<FileItem, String>> = withContext(Dispatchers.IO) {
        val results = mutableListOf<Pair<FileItem, String>>()
        val queue = ArrayDeque<Pair<String, String>>()
        val rootFolderName = folderItem.serverFilename.ifBlank {
            folderItem.path.trimEnd('/').substringAfterLast('/').ifBlank { "Folder" }
        }
        queue.add(folderItem.path to rootFolderName)

        val pageSize = 500
        while (queue.isNotEmpty()) {
            val (dirPath, relDir) = queue.removeFirst()
            var page = 1
            while (true) {
                val items = listFiles(
                    creds = creds,
                    dir = dirPath,
                    order = SortField.NAME,
                    desc = false,
                    page = page,
                    num = pageSize,
                    mobileUa = mobileUa
                )
                for (child in items) {
                    if (child.isDir) {
                        val childRel = if (relDir.isBlank()) child.serverFilename else "$relDir/${child.serverFilename}"
                        queue.add(child.path to childRel)
                    } else {
                        results += child to relDir
                    }
                }
                if (items.size < pageSize) break
                page++
            }
        }
        results
    }

    suspend fun listCategory(
        creds: BaiduAuthCredentials,
        category: Int,
        order: SortField = SortField.TIME,
        desc: Boolean = true,
        page: Int = 1,
        num: Int = 200,
        webUa: String = AppSettings.DEFAULT_WEB_UA
    ): List<FileItem> = withContext(Dispatchers.IO) {
        val url = "https://pan.baidu.com/api/categorylist".toHttpUrl().newBuilder()
            .addQueryParameter("category", category.toString())
            .addQueryParameter("order", order.apiValue)
            .addQueryParameter("desc", if (desc) "1" else "0")
            .addQueryParameter("page", page.toString())
            .addQueryParameter("num", num.toString())
            .addQueryParameter("web", "1")
            .addQueryParameter("clienttype", "0")
            .addQueryParameter("app_id", "250528")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Cookie", creds.cookieHeader())
            .header("User-Agent", webUa)
            .get()
            .build()
        val body = executeJson(req)
        val resp = json.decodeFromString(FileListResponse.serializer(), body)
        if (resp.errno != 0) throw IOException("获取分类文件失败 (errno=${resp.errno})")
        resp.list
    }

    suspend fun searchFiles(
        creds: BaiduAuthCredentials,
        keyword: String,
        page: Int = 1,
        num: Int = 100,
        webUa: String = AppSettings.DEFAULT_WEB_UA
    ): List<FileItem> = withContext(Dispatchers.IO) {
        val url = "https://pan.baidu.com/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("clienttype", "0")
            .addQueryParameter("app_id", "250528")
            .addQueryParameter("web", "1")
            .addQueryParameter("order", "time")
            .addQueryParameter("desc", "1")
            .addQueryParameter("num", num.toString())
            .addQueryParameter("page", page.toString())
            .addQueryParameter("recursion", "1")
            .addQueryParameter("key", keyword)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Cookie", creds.cookieHeader())
            .header("User-Agent", webUa)
            .get()
            .build()
        val body = executeJson(req)
        val resp = json.decodeFromString(FileListResponse.serializer(), body)
        if (resp.errno != 0) throw IOException("搜索失败 (errno=${resp.errno})")
        resp.list
    }

    suspend fun createFolder(
        creds: BaiduAuthCredentials,
        remotePath: String,
        webUa: String = AppSettings.DEFAULT_WEB_UA
    ): CreateFileResponse = withContext(Dispatchers.IO) {
        val url = "https://pan.baidu.com/api/create".toHttpUrl().newBuilder()
            .addQueryParameter("a", "commit")
            .addQueryParameter("clienttype", "0")
            .addQueryParameter("app_id", "250528")
            .addQueryParameter("web", "1")
            .addQueryParameter("bdstoken", creds.bdstoken)
            .build()
        val form = FormBody.Builder()
            .add("path", remotePath)
            .add("isdir", "1")
            .add("block_list", "[]")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Cookie", creds.cookieHeader())
            .header("User-Agent", webUa)
            .header("Referer", "https://pan.baidu.com/disk/home")
            .post(form)
            .build()
        val body = executeJson(req)
        val resp = json.decodeFromString(CreateFileResponse.serializer(), body)
        if (resp.errno != 0) throw IOException("新建文件夹失败 (errno=${resp.errno}): ${resp.errmsg}")
        resp
    }

    private fun postFileManager(
        creds: BaiduAuthCredentials,
        opera: String,
        fileListJson: String,
        webUa: String
    ) {
        val url = "https://pan.baidu.com/api/filemanager".toHttpUrl().newBuilder()
            .addQueryParameter("opera", opera)
            .addQueryParameter("async", "2")
            .addQueryParameter("onnest", "fail")
            .addQueryParameter("bdstoken", creds.bdstoken)
            .addQueryParameter("newVerify", "1")
            .addQueryParameter("clienttype", "0")
            .addQueryParameter("app_id", "250528")
            .addQueryParameter("web", "1")
            .build()
        val form = FormBody.Builder()
            .add("filelist", fileListJson)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Cookie", creds.cookieHeader())
            .header("User-Agent", webUa)
            .header("Referer", "https://pan.baidu.com/disk/home")
            .post(form)
            .build()
        val body = executeJson(req)
        val root = json.parseToJsonElement(body).jsonObject
        val errno = root["errno"]?.jsonPrimitive?.intOrNull ?: -1
        if (errno != 0) {
            throw IOException("文件操作 ($opera) 失败 (errno=$errno)")
        }
    }

    suspend fun deleteFiles(
        creds: BaiduAuthCredentials,
        paths: List<String>,
        webUa: String = AppSettings.DEFAULT_WEB_UA
    ) = withContext(Dispatchers.IO) {
        val arr = buildJsonArray { paths.forEach { add(JsonPrimitive(it)) } }
        postFileManager(creds, "delete", arr.toString(), webUa)
    }

    suspend fun renameFile(
        creds: BaiduAuthCredentials,
        path: String,
        newName: String,
        webUa: String = AppSettings.DEFAULT_WEB_UA
    ) = withContext(Dispatchers.IO) {
        val arr = buildJsonArray {
            add(buildJsonObject {
                put("path", path)
                put("newname", newName)
            })
        }
        postFileManager(creds, "rename", arr.toString(), webUa)
    }

    suspend fun moveOrCopyFiles(
        creds: BaiduAuthCredentials,
        items: List<FileItem>,
        destDir: String,
        isCopy: Boolean,
        webUa: String = AppSettings.DEFAULT_WEB_UA
    ) = withContext(Dispatchers.IO) {
        val normalizedDest = if (destDir.endsWith("/") && destDir.length > 1) {
            destDir.dropLast(1)
        } else {
            destDir
        }
        val arr = buildJsonArray {
            items.forEach { item ->
                add(buildJsonObject {
                    put("path", item.path)
                    put("dest", normalizedDest)
                    put("newname", item.serverFilename)
                    put("ondup", "newcopy")
                })
            }
        }
        postFileManager(creds, if (isCopy) "copy" else "move", arr.toString(), webUa)
    }

    /**
     * Resolves prioritized download candidates:
     * 1. PCS locatedownload URLs (non-nb.cache first, matching BaiduPCS-Rust exact raw query + BDUSS cookie + mobile UA)
     * 2. PCS direct download endpoint fallback (d.pcs.baidu.com/rest/2.0/pcs/file?method=download)
     * 3. xpan/multimedia filemetas dlink fallback (when fsId > 0)
     */
    suspend fun resolveDownloadCandidates(
        creds: BaiduAuthCredentials,
        remotePath: String,
        fsId: Long = 0L,
        mobileUa: String = AppSettings.DEFAULT_MOBILE_UA
    ): List<DownloadCandidate> = withContext(Dispatchers.IO) {
        val candidates = mutableListOf<DownloadCandidate>()
        val bdussCookie = creds.bdussOnlyCookie()

        // 1. Primary: PCS locatedownload (exact BaiduPCS-Rust parameters & signature)
        val locateUrls = runCatching {
            getLocateDownloadUrls(creds, remotePath, mobileUa)
        }.getOrDefault(emptyList())

        // Deprioritize nb.cache URLs (often 403) just like BaiduPCS-Rust
        val (nbCacheUrls, preferredUrls) = locateUrls.partition {
            it.startsWith("http://nb.cache") || it.startsWith("https://nb.cache")
        }
        (preferredUrls + nbCacheUrls).forEach { url ->
            candidates += DownloadCandidate(
                url = url,
                userAgent = mobileUa,
                cookie = bdussCookie,
                useChunkedRange = true,
                sourceLabel = "locatedownload"
            )
        }

        // 2. Fallback: PCS direct download endpoint
        val encodedPath = URLEncoder.encode(remotePath, "UTF-8").replace("+", "%20")
        val pcsDirectUrl =
            "https://d.pcs.baidu.com/rest/2.0/pcs/file?method=download&app_id=250528&path=$encodedPath"
        candidates += DownloadCandidate(
            url = pcsDirectUrl,
            userAgent = mobileUa,
            cookie = bdussCookie,
            useChunkedRange = true,
            sourceLabel = "pcs-direct"
        )

        // 3. Fallback: xpan/multimedia filemetas dlink (requires fsId)
        if (fsId > 0L) {
            runCatching { fetchFileMetaDlink(creds, fsId) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?.let { dlink ->
                    candidates += DownloadCandidate(
                        url = dlink,
                        userAgent = "pan.baidu.com",
                        cookie = creds.cookieHeader(),
                        useChunkedRange = true,
                        sourceLabel = "filemetas-dlink"
                    )
                }
        }

        candidates
    }

    suspend fun getLocateDownloadUrls(
        creds: BaiduAuthCredentials,
        remotePath: String,
        mobileUa: String = AppSettings.DEFAULT_MOBILE_UA
    ): List<String> = withContext(Dispatchers.IO) {
        if (creds.uid == 0L) throw IOException("用户 UID 未知，请先刷新账号信息或重新登录")
        val sign = LocateSign.create(uid = creds.uid, bduss = creds.bduss)
        val encodedPath = URLEncoder.encode(remotePath, "UTF-8").replace("+", "%20")
        // Match BaiduPCS-Rust exact raw query format (devuid/cuid keep literal "|0")
        val rawUrl = buildString {
            append("https://pcs.baidu.com/rest/2.0/pcs/file?")
            append("ant=1&check_blue=1&es=1&esl=1&app_id=250528&method=locatedownload")
            append("&path=").append(encodedPath)
            append("&ver=4.0&clienttype=17&channel=0&apn_id=1_0&freeisp=0&queryfree=0&use=0")
            append("&time=").append(sign.time)
            append("&rand=").append(sign.rand)
            append("&devuid=").append(sign.devUid)
            append("&cuid=").append(sign.devUid)
        }

        val req = Request.Builder()
            .url(rawUrl)
            .header("Cookie", creds.bdussOnlyCookie())
            .header("User-Agent", mobileUa)
            .post(ByteArray(0).toRequestBody(null))
            .build()

        val body = executeJson(req)
        val root = json.parseToJsonElement(body).jsonObject
        val errno = root["errno"]?.jsonPrimitive?.intOrNull ?: 0
        if (errno != 0) {
            val errmsg = root["errmsg"]?.jsonPrimitive?.content ?: "未知错误"
            throw IOException("获取下载链接失败 (errno=$errno): $errmsg")
        }
        val urls = root["urls"]?.jsonArray?.mapNotNull { elem ->
            val obj = elem.jsonObject
            val encrypt = obj["encrypt"]?.jsonPrimitive?.intOrNull ?: 0
            if (encrypt == 0) obj["url"]?.jsonPrimitive?.content else null
        }.orEmpty()

        if (urls.isEmpty()) throw IOException("未获取到可用下载链接")
        urls
    }

    private fun fetchFileMetaDlink(creds: BaiduAuthCredentials, fsId: Long): String? {
        val url = "https://pan.baidu.com/rest/2.0/xpan/multimedia".toHttpUrl().newBuilder()
            .addQueryParameter("method", "filemetas")
            .addQueryParameter("dlink", "1")
            .addQueryParameter("fsids", "[$fsId]")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Cookie", creds.cookieHeader())
            .header("User-Agent", "pan.baidu.com")
            .get()
            .build()
        val body = executeJson(req)
        val root = json.parseToJsonElement(body).jsonObject
        val errno = root["errno"]?.jsonPrimitive?.intOrNull ?: -1
        if (errno != 0) return null
        val list = root["list"]?.jsonArray ?: return null
        return list.firstOrNull()?.jsonObject?.get("dlink")?.jsonPrimitive?.content
    }

    suspend fun precreate(
        creds: BaiduAuthCredentials,
        remotePath: String,
        fileSize: Long,
        blockListJson: String,
        mobileUa: String = AppSettings.DEFAULT_MOBILE_UA
    ): PrecreateResponse = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("path", remotePath)
            .add("size", fileSize.toString())
            .add("isdir", "0")
            .add("autoinit", "1")
            .add("rtype", "1")
            .add("block_list", blockListJson)
            .build()
        val req = Request.Builder()
            .url("https://pan.baidu.com/api/precreate")
            .header("Cookie", creds.cookieHeader())
            .header("User-Agent", mobileUa)
            .post(form)
            .build()
        val body = executeJson(req)
        val resp = json.decodeFromString(PrecreateResponse.serializer(), body)
        if (resp.errno != 0) throw IOException("预上传失败 (errno=${resp.errno}): ${resp.errmsg}")
        resp
    }

    suspend fun uploadChunk(
        creds: BaiduAuthCredentials,
        remotePath: String,
        uploadId: String,
        partSeq: Int,
        data: ByteArray,
        mobileUa: String = AppSettings.DEFAULT_MOBILE_UA
    ): UploadChunkResponse = withContext(Dispatchers.IO) {
        val url = "https://d.pcs.baidu.com/rest/2.0/pcs/superfile2".toHttpUrl().newBuilder()
            .addQueryParameter("method", "upload")
            .addQueryParameter("app_id", "250528")
            .addQueryParameter("type", "tmpfile")
            .addQueryParameter("path", remotePath)
            .addQueryParameter("uploadid", uploadId)
            .addQueryParameter("partseq", partSeq.toString())
            .build()

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                "chunk_$partSeq",
                data.toRequestBody("application/octet-stream".toMediaType())
            )
            .build()

        val req = Request.Builder()
            .url(url)
            .header("Cookie", creds.cookieHeader())
            .header("User-Agent", mobileUa)
            .post(multipart)
            .build()

        val body = executeJson(req)
        val resp = json.decodeFromString(UploadChunkResponse.serializer(), body)
        if (resp.errorCode != 0) {
            throw IOException("分片上传失败 (code=${resp.errorCode}): ${resp.errorMsg}")
        }
        resp
    }

    suspend fun createUploadedFile(
        creds: BaiduAuthCredentials,
        remotePath: String,
        fileSize: Long,
        uploadId: String,
        blockListJson: String,
        mobileUa: String = AppSettings.DEFAULT_MOBILE_UA
    ): CreateFileResponse = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("path", remotePath)
            .add("size", fileSize.toString())
            .add("isdir", "0")
            .add("uploadid", uploadId)
            .add("rtype", "1")
            .add("block_list", blockListJson)
            .build()
        val req = Request.Builder()
            .url("https://pan.baidu.com/api/create")
            .header("Cookie", creds.cookieHeader())
            .header("User-Agent", mobileUa)
            .post(form)
            .build()
        val body = executeJson(req)
        val resp = json.decodeFromString(CreateFileResponse.serializer(), body)
        if (resp.errno != 0) throw IOException("合并文件失败 (errno=${resp.errno}): ${resp.errmsg}")
        resp
    }

    // ========================================================================
    // Baidu Pan Share Link APIs (access -> verify -> list -> transfer)
    // ========================================================================

    private fun shareCookieHeader(creds: BaiduAuthCredentials, randsk: String): String {
        val base = creds.cookieHeader()
        if (randsk.isBlank()) return base
        val encoded = URLEncoder.encode(randsk, "UTF-8")
        return "$base; BDCLND=$encoded; randsk=$encoded"
    }

    suspend fun resolveShareAndList(
        creds: BaiduAuthCredentials,
        surl: String,
        pwd: String = "",
        dir: String? = null,
        existingShareId: String = "",
        existingUk: String = "",
        existingRandsk: String = "",
        webUa: String = AppSettings.DEFAULT_WEB_UA
    ): ShareListResult = withContext(Dispatchers.IO) {
        val shortKey = if (surl.startsWith("1")) surl else "1$surl"
        val cleanSurl = if (surl.startsWith("1") && surl.length > 1) surl.substring(1) else surl

        var shareId = existingShareId
        var uk = existingUk
        var randsk = existingRandsk

        // Step 1: If we don't yet have shareId/uk or randsk, access share page & verify pwd if needed
        if (randsk.isBlank() && pwd.isNotBlank()) {
            // Try accessing share page first to grab shareid/uk (BaiduPCS-Rust style)
            runCatching {
                val pageInfo = fetchSharePageIds(creds, shortKey, webUa)
                if (shareId.isBlank()) shareId = pageInfo.first
                if (uk.isBlank()) uk = pageInfo.second
            }
            randsk = verifySharePassword(creds, cleanSurl, shareId, uk, pwd, webUa)
        }

        // Step 2: Call /share/list (root=1 for root, root=0&dir=... for subfolder)
        val urlBuilder = "https://pan.baidu.com/share/list".toHttpUrl().newBuilder()
            .addQueryParameter("shorturl", cleanSurl)
            .addQueryParameter("order", "time")
            .addQueryParameter("desc", "1")
            .addQueryParameter("showempty", "0")
            .addQueryParameter("web", "1")
            .addQueryParameter("page", "1")
            .addQueryParameter("num", "200")
            .addQueryParameter("view_mode", "1")
            .addQueryParameter("channel", "chunlei")
            .addQueryParameter("app_id", "250528")
            .addQueryParameter("bdstoken", creds.bdstoken)
            .addQueryParameter("clienttype", "0")

        if (dir.isNullOrBlank()) {
            urlBuilder.addQueryParameter("root", "1")
        } else {
            urlBuilder.addQueryParameter("root", "0")
            urlBuilder.addQueryParameter("dir", dir)
            if (uk.isNotBlank()) urlBuilder.addQueryParameter("uk", uk)
            if (shareId.isNotBlank()) urlBuilder.addQueryParameter("shareid", shareId)
        }

        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("Cookie", shareCookieHeader(creds, randsk))
            .header("User-Agent", webUa)
            .header("Referer", "https://pan.baidu.com/s/$shortKey")
            .get()
            .build()

        val body = executeJson(req)
        val root = json.parseToJsonElement(body).jsonObject
        val errno = root["errno"]?.jsonPrimitive?.intOrNull ?: -1
        if (errno != 0) {
            val msg = when (errno) {
                -7 -> "该分享已删除或已取消"
                -9 -> "分享链接已失效或提取码错误"
                -12 -> "需要提取码或提取码错误"
                -19, -62, 8001 -> "触发安全验证，请稍后重试"
                132 -> "账号存在安全风险提示，请先在网页端完成验证"
                else -> root["errmsg"]?.jsonPrimitive?.content ?: "解析分享失败 (errno=$errno)"
            }
            throw IOException(msg)
        }

        val respUk = root["uk"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: uk
        val respShareId = root["share_id"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            ?: root["shareid"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            ?: shareId
        val title = root["title"]?.jsonPrimitive?.content.orEmpty()
        val listArr = root["list"]?.jsonArray ?: JsonArray(emptyList())
        val files = listArr.mapNotNull { elem ->
            runCatching { json.decodeFromString(FileItem.serializer(), elem.toString()) }.getOrNull()
        }

        ShareListResult(
            shareId = respShareId,
            uk = respUk,
            title = title.ifBlank { files.firstOrNull()?.serverFilename ?: "分享 $cleanSurl" },
            randsk = randsk,
            files = files
        )
    }

    private fun fetchSharePageIds(
        creds: BaiduAuthCredentials,
        shortKey: String,
        webUa: String
    ): Pair<String, String> {
        val req = Request.Builder()
            .url("https://pan.baidu.com/s/$shortKey")
            .header("Cookie", creds.cookieHeader())
            .header("User-Agent", webUa)
            .header("Referer", "https://pan.baidu.com/disk/home")
            .get()
            .build()
        val body = executeJson(req)
        if (body.contains("platform-non-found") || body.contains("error-404") || body.contains(""" "share_page_type":"error" """.trim())) {
            throw IOException("分享链接不存在或已失效")
        }
        val shareId = Regex(""" "shareid"\s*:\s*"?(\d+)"? """.trim()).find(body)?.groupValues?.getOrNull(1).orEmpty()
        val shareUk = Regex(""" "share_uk"\s*:\s*"?(\d+)"? """.trim()).find(body)?.groupValues?.getOrNull(1)
            ?: Regex(""" "uk"\s*:\s*"?(\d+)"? """.trim()).find(body)?.groupValues?.getOrNull(1).orEmpty()
        return shareId to shareUk
    }

    private fun verifySharePassword(
        creds: BaiduAuthCredentials,
        cleanSurl: String,
        shareId: String,
        uk: String,
        pwd: String,
        webUa: String
    ): String {
        val ts = System.currentTimeMillis()
        val url = if (shareId.isNotBlank() && uk.isNotBlank()) {
            "https://pan.baidu.com/share/verify?shareid=$shareId&uk=$uk&t=$ts&clienttype=1"
        } else {
            "https://pan.baidu.com/share/verify?surl=$cleanSurl&t=$ts&clienttype=0&app_id=250528&web=1"
        }
        val form = FormBody.Builder()
            .add("pwd", pwd)
            .add("vcode", "")
            .add("vcode_str", "")
            .add("bdstoken", creds.bdstoken)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Cookie", creds.cookieHeader())
            .header("User-Agent", webUa)
            .header("Referer", "https://pan.baidu.com/share/init?surl=$cleanSurl")
            .post(form)
            .build()
        val body = executeJson(req)
        val root = json.parseToJsonElement(body).jsonObject
        val errno = root["errno"]?.jsonPrimitive?.intOrNull ?: -1
        if (errno != 0) {
            if (errno == -9 || errno == -12) throw IOException("提取码错误")
            throw IOException("提取码验证失败 (errno=$errno)")
        }
        return root["randsk"]?.jsonPrimitive?.content.orEmpty()
    }

    suspend fun transferShareFiles(
        creds: BaiduAuthCredentials,
        surl: String,
        shareId: String,
        uk: String,
        randsk: String,
        fsIds: List<Long>,
        targetPath: String,
        webUa: String = AppSettings.DEFAULT_WEB_UA
    ) = withContext(Dispatchers.IO) {
        if (fsIds.isEmpty()) throw IOException("未选择要保存的文件")
        val shortKey = if (surl.startsWith("1")) surl else "1$surl"
        val url = "https://pan.baidu.com/share/transfer".toHttpUrl().newBuilder()
            .addQueryParameter("shareid", shareId)
            .addQueryParameter("from", uk)
            .addQueryParameter("bdstoken", creds.bdstoken)
            .addQueryParameter("app_id", "250528")
            .addQueryParameter("channel", "chunlei")
            .addQueryParameter("clienttype", "0")
            .addQueryParameter("web", "1")
            .addQueryParameter("ondup", "newcopy")
            .build()

        val fsidListStr = fsIds.joinToString(prefix = "[", postfix = "]")
        val form = FormBody.Builder()
            .add("fsidlist", fsidListStr)
            .add("path", targetPath.ifBlank { "/" })
            .build()

        val req = Request.Builder()
            .url(url)
            .header("Cookie", shareCookieHeader(creds, randsk))
            .header("User-Agent", webUa)
            .header("Referer", "https://pan.baidu.com/s/$shortKey")
            .post(form)
            .build()

        val body = executeJson(req)
        val root = json.parseToJsonElement(body).jsonObject
        val errno = root["errno"]?.jsonPrimitive?.intOrNull ?: -1
        if (errno != 0 && errno != 12) {
            val msg = when (errno) {
                4 -> "目标目录已存在同名文件"
                -33 -> "一次保存文件数量超出上限"
                111 -> "保存权限受限或需要重新验证"
                else -> root["show_msg"]?.jsonPrimitive?.content
                    ?: root["errmsg"]?.jsonPrimitive?.content
                    ?: "转存失败 (errno=$errno)"
            }
            throw IOException(msg)
        }
    }

    // ========================================================================
    // Baidu Pan Groups & Friends (mbox) APIs
    // ========================================================================

    suspend fun listGroups(
        creds: BaiduAuthCredentials,
        webUa: String = AppSettings.DEFAULT_WEB_UA
    ): List<BaiduGroup> = withContext(Dispatchers.IO) {
        val url = "https://pan.baidu.com/mbox/group/list".toHttpUrl().newBuilder()
            .addQueryParameter("start", "0")
            .addQueryParameter("limit", "50")
            .addQueryParameter("clienttype", "0")
            .addQueryParameter("app_id", "250528")
            .addQueryParameter("web", "1")
            .apply { if (creds.bdstoken.isNotBlank()) addQueryParameter("bdstoken", creds.bdstoken) }
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Cookie", creds.cookieHeader())
            .header("User-Agent", webUa)
            .header("Referer", "https://pan.baidu.com/disk/home")
            .get()
            .build()
        val body = executeJson(req)
        val root = json.parseToJsonElement(body).jsonObject
        val errno = root["errno"]?.jsonPrimitive?.intOrNull ?: -1
        if (errno != 0) throw IOException("获取群组列表失败 (errno=$errno)")

        val records = (root["records"] as? JsonArray)
            ?: ((root["records"] as? JsonObject)?.get("group_list") as? JsonArray)
            ?: (root["group_list"] as? JsonArray)
            ?: return@withContext emptyList()
        records.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val gid = obj["gid"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                ?: obj["gname"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                ?: obj["uname"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                ?: "群组 $gid"
            val avatar = obj["avatar"]?.jsonPrimitive?.content
                ?: (obj["photo_info"] as? JsonArray)?.firstOrNull()?.let { (it as? JsonObject)?.get("avatar_url")?.jsonPrimitive?.content }
                ?: ""
            val count = obj["member_count"]?.jsonPrimitive?.intOrNull
                ?: obj["user_num"]?.jsonPrimitive?.intOrNull
                ?: (obj["photo_info"] as? JsonArray)?.size
                ?: 0
            BaiduGroup(gid = gid, name = name, avatarUrl = avatar, memberCount = count)
        }
    }

    suspend fun listFriends(
        creds: BaiduAuthCredentials,
        webUa: String = AppSettings.DEFAULT_WEB_UA
    ): List<BaiduFriend> = withContext(Dispatchers.IO) {
        val url = "https://pan.baidu.com/mbox/relation/getfollowlist".toHttpUrl().newBuilder()
            .addQueryParameter("start", "0")
            .addQueryParameter("limit", "100")
            .addQueryParameter("clienttype", "0")
            .addQueryParameter("app_id", "250528")
            .addQueryParameter("web", "1")
            .apply { if (creds.bdstoken.isNotBlank()) addQueryParameter("bdstoken", creds.bdstoken) }
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Cookie", creds.cookieHeader())
            .header("User-Agent", webUa)
            .header("Referer", "https://pan.baidu.com/disk/home")
            .get()
            .build()
        val body = executeJson(req)
        val root = json.parseToJsonElement(body).jsonObject
        val errno = root["errno"]?.jsonPrimitive?.intOrNull ?: -1
        if (errno != 0) throw IOException("获取好友列表失败 (errno=$errno)")

        val records = (root["records"] as? JsonArray)
            ?: ((root["records"] as? JsonObject)?.get("follow_list") as? JsonArray)
            ?: (root["follow_list"] as? JsonArray)
            ?: return@withContext emptyList()
        records.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val uk = obj["uk"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            BaiduFriend(
                uk = uk,
                uname = obj["uname"]?.jsonPrimitive?.content.orEmpty(),
                nickName = obj["nick_name"]?.jsonPrimitive?.content.orEmpty(),
                remark = obj["remark"]?.jsonPrimitive?.content.orEmpty(),
                avatarUrl = obj["avatar_url"]?.jsonPrimitive?.content.orEmpty()
            )
        }
    }

    suspend fun listGroupShares(
        creds: BaiduAuthCredentials,
        gid: String,
        webUa: String = AppSettings.DEFAULT_WEB_UA
    ): List<MboxSharedEntry> = withContext(Dispatchers.IO) {
        val url = "https://pan.baidu.com/mbox/group/listshare".toHttpUrl().newBuilder()
            .addQueryParameter("gid", gid)
            .addQueryParameter("type", "2")
            .addQueryParameter("limit", "50")
            .addQueryParameter("desc", "1")
            .addQueryParameter("clienttype", "0")
            .addQueryParameter("app_id", "250528")
            .addQueryParameter("web", "1")
            .build()
        fetchMboxShareEntries(creds, url.toString(), webUa)
    }

    suspend fun listFriendShares(
        creds: BaiduAuthCredentials,
        friendUk: Long,
        webUa: String = AppSettings.DEFAULT_WEB_UA
    ): List<MboxSharedEntry> = withContext(Dispatchers.IO) {
        val url = "https://pan.baidu.com/mbox/msg/listshare".toHttpUrl().newBuilder()
            .addQueryParameter("type", "1")
            .addQueryParameter("to_uk", friendUk.toString())
            .addQueryParameter("limit", "50")
            .addQueryParameter("desc", "1")
            .addQueryParameter("clienttype", "0")
            .addQueryParameter("app_id", "250528")
            .addQueryParameter("web", "1")
            .build()
        fetchMboxShareEntries(creds, url.toString(), webUa)
    }

    private fun fetchMboxShareEntries(
        creds: BaiduAuthCredentials,
        url: String,
        webUa: String
    ): List<MboxSharedEntry> {
        val req = Request.Builder()
            .url(url)
            .header("Cookie", creds.cookieHeader())
            .header("User-Agent", webUa)
            .header("Referer", "https://pan.baidu.com/disk/home")
            .get()
            .build()
        val body = executeJson(req)
        val root = json.parseToJsonElement(body).jsonObject
        val errno = root["errno"]?.jsonPrimitive?.intOrNull ?: -1
        if (errno != 0) throw IOException("获取分享文件失败 (errno=$errno)")

        val recordsObj = root["records"] as? JsonObject
        val msgList = recordsObj?.get("msg_list") as? JsonArray
            ?: root["records"] as? JsonArray
            ?: return emptyList()

        val entries = mutableListOf<MboxSharedEntry>()
        for (elem in msgList) {
            val msg = elem as? JsonObject ?: continue
            val msgId = msg["msg_id"]?.jsonPrimitive?.content.orEmpty()
            val fromUk = msg["uk"]?.jsonPrimitive?.longOrNull
                ?: msg["from_uk"]?.jsonPrimitive?.longOrNull
                ?: 0L
            val fromName = msg["uname"]?.jsonPrimitive?.content
                ?: msg["nick_name"]?.jsonPrimitive?.content
                ?: ""
            val ctime = msg["msg_ctime"]?.jsonPrimitive?.longOrNull
                ?: msg["ctime"]?.jsonPrimitive?.longOrNull
                ?: 0L
            val fileList = msg["file_list"] as? JsonArray ?: continue
            for (fElem in fileList) {
                val file = runCatching {
                    json.decodeFromString(FileItem.serializer(), fElem.toString())
                }.getOrNull() ?: continue
                entries += MboxSharedEntry(
                    msgId = msgId,
                    fromUk = fromUk,
                    fromName = fromName,
                    ctime = ctime,
                    file = file
                )
            }
        }
        return entries
    }

    suspend fun listMboxSubfolder(
        creds: BaiduAuthCredentials,
        fromUk: Long,
        msgId: String,
        fsId: Long,
        type: Int,
        gid: String = "",
        webUa: String = AppSettings.DEFAULT_WEB_UA
    ): List<FileItem> = withContext(Dispatchers.IO) {
        val urlBuilder = "https://pan.baidu.com/mbox/msg/shareinfo".toHttpUrl().newBuilder()
            .addQueryParameter("from_uk", fromUk.toString())
            .addQueryParameter("msg_id", msgId)
            .addQueryParameter("type", type.toString())
            .addQueryParameter("num", "100")
            .addQueryParameter("page", "1")
            .addQueryParameter("fs_id", fsId.toString())
            .addQueryParameter("limit", "100")
            .addQueryParameter("desc", "1")
            .addQueryParameter("clienttype", "0")
            .addQueryParameter("app_id", "250528")
            .addQueryParameter("web", "1")
        if (gid.isNotBlank()) urlBuilder.addQueryParameter("gid", gid)

        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("Cookie", creds.cookieHeader())
            .header("User-Agent", webUa)
            .header("Referer", "https://pan.baidu.com/disk/home")
            .get()
            .build()
        val body = executeJson(req)
        val root = json.parseToJsonElement(body).jsonObject
        val errno = root["errno"]?.jsonPrimitive?.intOrNull ?: -1
        if (errno != 0) throw IOException("打开分享子目录失败 (errno=$errno)")

        val records = root["records"] as? JsonArray ?: return@withContext emptyList()
        records.mapNotNull { elem ->
            runCatching { json.decodeFromString(FileItem.serializer(), elem.toString()) }.getOrNull()
        }
    }

    suspend fun transferMboxFiles(
        creds: BaiduAuthCredentials,
        fromUk: Long,
        msgId: String,
        fsIds: List<Long>,
        targetPath: String,
        type: Int,
        gid: String = "",
        webUa: String = AppSettings.DEFAULT_WEB_UA
    ) = withContext(Dispatchers.IO) {
        if (fsIds.isEmpty()) throw IOException("未选择要保存的文件")
        val url = "https://pan.baidu.com/mbox/msg/transfer".toHttpUrl().newBuilder()
            .addQueryParameter("bdstoken", creds.bdstoken)
            .addQueryParameter("clienttype", "0")
            .addQueryParameter("app_id", "250528")
            .addQueryParameter("web", "1")
            .build()

        val formBuilder = FormBody.Builder()
            .add("from_uk", fromUk.toString())
            .add("msg_id", msgId)
            .add("path", targetPath.ifBlank { "/" })
            .add("ondup", "newcopy")
            .add("async", "1")
            .add("type", type.toString())
            .add("fs_ids", fsIds.joinToString(prefix = "[", postfix = "]"))
        if (type == 2 && gid.isNotBlank()) {
            formBuilder.add("gid", gid)
        }

        val req = Request.Builder()
            .url(url)
            .header("Cookie", creds.cookieHeader())
            .header("User-Agent", webUa)
            .header("Referer", "https://pan.baidu.com/disk/home")
            .post(formBuilder.build())
            .build()

        val body = executeJson(req)
        val root = json.parseToJsonElement(body).jsonObject
        val errno = root["errno"]?.jsonPrimitive?.intOrNull ?: -1
        if (errno != 0 && errno != 12) {
            throw IOException(root["show_msg"]?.jsonPrimitive?.content ?: "转存失败 (errno=$errno)")
        }
    }

}
