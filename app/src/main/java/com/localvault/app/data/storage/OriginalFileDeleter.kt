package com.localvault.app.data.storage

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed class OriginalDeleteResult {
    data object Deleted : OriginalDeleteResult()
    data object PermissionDenied : OriginalDeleteResult()
    data object Unsupported : OriginalDeleteResult()
}

class OriginalFileDeleter(private val context: Context) {
    suspend fun deleteOriginal(uri: Uri): OriginalDeleteResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        try {
            if (DocumentsContract.isDocumentUri(context, uri)) {
                val deleted = runCatching {
                    DocumentsContract.deleteDocument(resolver, uri)
                }.getOrElse { error ->
                    if (error is SecurityException) return@withContext OriginalDeleteResult.PermissionDenied
                    false
                }
                if (deleted) return@withContext OriginalDeleteResult.Deleted
            }

            val rows = runCatching {
                resolver.delete(uri, null, null)
            }.getOrElse { error ->
                if (error is SecurityException) return@withContext OriginalDeleteResult.PermissionDenied
                return@withContext OriginalDeleteResult.Unsupported
            }
            if (rows > 0) OriginalDeleteResult.Deleted else OriginalDeleteResult.Unsupported
        } catch (_: SecurityException) {
            OriginalDeleteResult.PermissionDenied
        } catch (_: UnsupportedOperationException) {
            OriginalDeleteResult.Unsupported
        } catch (_: IllegalArgumentException) {
            OriginalDeleteResult.Unsupported
        } catch (_: Exception) {
            OriginalDeleteResult.Unsupported
        }
    }
}
