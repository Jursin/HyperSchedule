package top.jursin.hyperschedule.data.backup

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.local.AppLog
import top.jursin.hyperschedule.data.remote.readCapped
import top.jursin.hyperschedule.ui.util.L10n
import java.io.IOException

data class BackupEntry(
    val name: String,
    val size: Long,
)

/** 备份文件位置，只走 SAF，写进所选目录的 [BACKUP_FOLDER] 子目录 */
interface BackupDir {
    /** 展示给用户的位置说明 */
    val label: String

    /** 存进设置的位置，content:// 树 uri */
    val location: String

    /** 目录是否仍然可读，权限被回收或目录被删都返回 false */
    fun isAccessible(): Boolean

    fun list(): List<BackupEntry>

    /** 覆盖同名文件 */
    fun write(name: String, text: String)

    fun read(name: String): String

    fun delete(name: String)
}

/** 本地子目录与远端备份路径的默认名 */
const val BACKUP_FOLDER = "HyperSchedule"

/** URL 里的分隔与转义符号，以及各平台文件系统不认的字符 */
private const val PATH_FORBIDDEN = "\\?#%*:\"<>|"

/** 远端备份路径校验，空串不算错误，返回可直接显示的提示 */
internal fun backupFolderError(path: String): String? {
    if (path.isBlank()) return null
    val segments = path.trim('/').split('/')
    if (segments.any { it.isEmpty() }) return L10n.get(R.string.backup_path_consecutive_slash)
    if (segments.any { it == "." || it == ".." }) return L10n.get(R.string.backup_path_dot_segment)
    if (path.any { it in PATH_FORBIDDEN || it.isISOControl() }) return L10n.get(R.string.backup_path_forbidden_chars)
    return null
}

/** 失焦时清掉每一级前后的空格 */
internal fun trimBackupFolderSpaces(folder: String): String =
    folder.split('/').joinToString("/") { it.trim() }

/** 备份路径入库前去掉头尾斜杠、空格与空级 */
internal fun normalizeBackupFolder(folder: String): String =
    folder.split('/').map { it.trim() }.filter { it.isNotBlank() }.joinToString("/")

/** 拆成路径层级，空路径回落到默认名 */
internal fun backupFolderSegments(folder: String): List<String> =
    if (folder.isBlank()) listOf(BACKUP_FOLDER) else folder.split('/')

/** 外部存储提供者与内部存储卷的标识，用来把 document id 还原成看得懂的路径 */
private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
private const val INTERNAL_VOLUME = "primary:"

object BackupDirs {

    /** 所选目录的展示名，取不到路径时只返回文件夹名 */
    fun labelOf(context: Context, treeUri: Uri): String? {
        val name =
            runCatching {
                    val documentId = DocumentsContract.getTreeDocumentId(treeUri)
                    val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
                    context.contentResolver
                        .query(uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
                        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                }
                .getOrNull()
        // 英文系统下内部存储根名为 sdcard，统一改成本地化标签
        val internalLabel = L10n.get(R.string.internal_storage)
        val shownName = if (name == "sdcard" || name == "内部存储" || name == internalLabel) internalLabel else name
        val path = pathOf(treeUri)
        return when {
            path != null -> if (shownName == BACKUP_FOLDER) path else "$path/$BACKUP_FOLDER"
            shownName.isNullOrBlank() -> null
            shownName == BACKUP_FOLDER -> shownName
            else -> "$shownName/$BACKUP_FOLDER"
        }
    }

    private fun pathOf(treeUri: Uri): String? {
        if (treeUri.authority != EXTERNAL_STORAGE_AUTHORITY) return null
        val documentId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
        if (!documentId.startsWith(INTERNAL_VOLUME)) return null
        val relative = documentId.removePrefix(INTERNAL_VOLUME)
        val label = L10n.get(R.string.internal_storage)
        return if (relative.isBlank()) label else "$label/$relative"
    }

    @Volatile private var lastInvalidReason: String? = null

    private fun warnOnce(reason: String, error: Throwable? = null) {
        if (lastInvalidReason == reason) return
        lastInvalidReason = reason
        if (error == null) AppLog.w("Backup", reason) else AppLog.w("Backup", reason, error)
    }

    /** 按存下来的位置字符串还原目录，返回 null 表示没有配置或位置已无法解析 */
    fun from(context: Context, location: String?, label: String): BackupDir? {
        if (location.isNullOrBlank()) {
            lastInvalidReason = null
            return null
        }
        val uri =
            runCatching { location.toUri() }
                .onFailure { warnOnce("Cannot resolve backup directory location", it) }
                .getOrNull() ?: return null
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) {
            warnOnce("Unsupported backup directory scheme: ${uri.scheme}")
            return null
        }
        // 展示名每次现算，存下来的旧值可能已不合适
        val shown = labelOf(context, uri) ?: label.ifBlank { L10n.get(R.string.selected_folder) }
        return runCatching { SafBackupDir(context, uri, shown) }
            .onFailure { warnOnce("Backup directory is no longer valid, skipping auto backup", it) }
            .getOrNull().also { if (it != null) lastInvalidReason = null }
    }
}

/** SAF 目录，文件落在所选目录下的 HyperSchedule */
class SafBackupDir(
    private val context: Context,
    private val treeUri: Uri,
    override val label: String,
) : BackupDir {

    override val location: String get() = treeUri.toString()

    private val resolver: ContentResolver get() = context.contentResolver

    private val rootDocId: String = DocumentsContract.getTreeDocumentId(treeUri)

    /** 子目录的 document id，首次访问时按需创建 */
    private var folderDocId: String? = null

    private fun childrenUri(documentId: String) =
        DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)

    private fun documentUri(documentId: String) =
        DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)

    private fun query(documentId: String, columns: Array<String>): List<Row> {
        val rows = mutableListOf<Row>()
        resolver
            .query(childrenUri(documentId), columns, null, null, null)
            ?.use { cursor ->
                val idIndex = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIndex = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIndex = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                while (cursor.moveToNext()) {
                    rows +=
                        Row(
                            id = cursor.getString(idIndex),
                            name = cursor.getString(nameIndex).orEmpty(),
                            isFolder = cursor.getString(mimeIndex) == DocumentsContract.Document.MIME_TYPE_DIR,
                            size = if (sizeIndex >= 0) cursor.getLong(sizeIndex) else 0L,
                        )
                }
            }
        return rows
    }

    /** 定位或创建存放备份的子目录 */
    private fun folderDocId(): String {
        folderDocId?.let { return it }
        if (displayNameOf(rootDocId) == BACKUP_FOLDER) {
            // 用户选的正好是 HyperSchedule，直接用
            return rootDocId.also { folderDocId = it }
        }
        val existing = query(rootDocId, NAME_COLUMNS).firstOrNull { it.isFolder && it.name == BACKUP_FOLDER }
        val id =
            existing?.id
                ?: run {
                    val created =
                        DocumentsContract.createDocument(
                            resolver,
                            documentUri(rootDocId),
                            DocumentsContract.Document.MIME_TYPE_DIR,
                            BACKUP_FOLDER,
                        ) ?: throw IOException(L10n.get(R.string.cannot_create_in_selected_dir_arg, BACKUP_FOLDER))
                    DocumentsContract.getDocumentId(created)
                }
        return id.also { folderDocId = it }
    }

    private fun displayNameOf(documentId: String): String? {
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        resolver.query(documentUri(documentId), columns, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getString(0)
        }
        return null
    }

    private fun files(): List<Row> = query(folderDocId(), FULL_COLUMNS).filter { !it.isFolder }

    private fun fileId(name: String): String? = files().firstOrNull { it.name == name }?.id

    override fun isAccessible(): Boolean =
        runCatching {
                // 父目录被删时 provider 会返回空列表，先确认所选的根文档本身还在
                displayNameOf(rootDocId) != null
            }
            .getOrDefault(false)

    override fun list(): List<BackupEntry> =
        files().map { BackupEntry(name = it.name, size = it.size) }

    override fun write(name: String, text: String) {
        val folder = folderDocId()
        val tempName = "$name.part"
        // 清掉上次失败留下的临时文件
        fileId(tempName)?.let { runCatching { DocumentsContract.deleteDocument(resolver, documentUri(it)) } }
        val created =
            DocumentsContract.createDocument(resolver, documentUri(folder), "application/json", tempName)
                ?: throw IOException(L10n.get(R.string.cannot_create_arg, name))
        var written = false
        try {
            resolver.openOutputStream(created)?.use { output ->
                output.write(text.toByteArray(Charsets.UTF_8))
                output.flush()
            } ?: throw IOException(L10n.get(R.string.cannot_write_arg, name))
            written = true
            // 新文件写完后再删旧备份，最后改成正式文件名
            fileId(name)?.let { DocumentsContract.deleteDocument(resolver, documentUri(it)) }
            if (DocumentsContract.renameDocument(resolver, created, name) == null) {
                throw IOException(L10n.get(R.string.cannot_save_temp_kept_arg, name))
            }
        } catch (e: Exception) {
            // 新文件还没写完才删临时文件，写完后就留着方便恢复
            if (!written) runCatching { DocumentsContract.deleteDocument(resolver, created) }
            throw e
        }
    }

    override fun read(name: String): String {
        val id = fileId(name) ?: throw IOException(L10n.get(R.string.cannot_find_arg, name))
        return resolver.openInputStream(documentUri(id))?.use { input ->
            input.readCapped().toString(Charsets.UTF_8)
        } ?: throw IOException(L10n.get(R.string.cannot_read_arg, name))
    }

    override fun delete(name: String) {
        val id = fileId(name) ?: return
        DocumentsContract.deleteDocument(resolver, documentUri(id))
    }

    private class Row(
        val id: String,
        val name: String,
        val isFolder: Boolean,
        val size: Long,
    )

    private companion object {
        val NAME_COLUMNS =
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            )

        val FULL_COLUMNS =
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
            )
    }
}
