package com.montajpro.media.stock

import android.content.Context
import android.util.Log
import com.montajpro.core.library.StockCredit
import com.montajpro.core.library.StockCredits
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Remembers the author and license of every downloaded file, in the app's own space. */
@Singleton
class CreditStore @Inject constructor(@ApplicationContext private val context: Context) {

    private val lock = Mutex()

    private val file get() = File(context.filesDir, "library-credits.json")

    suspend fun all(): List<StockCredit> = lock.withLock { withContext(Dispatchers.IO) { read() } }

    suspend fun add(credit: StockCredit) = lock.withLock {
        withContext(Dispatchers.IO) {
            val next = read().filterNot { it.uri == credit.uri } + credit
            val temporary = File(file.path + ".tmp")
            temporary.writeText(StockCredits.write(next))
            if (!temporary.renameTo(file)) throw IOException("Cannot save the credits")
        }
    }

    private fun read(): List<StockCredit> = try {
        if (file.exists()) StockCredits.read(file.readText()) else emptyList()
    } catch (e: IOException) {
        Log.w("CreditStore", "Cannot read the credits", e)
        emptyList()
    }
}
