package com.finansio.app.ui.transaction.form

import com.finansio.app.data.local.dao.CategoryDao
import com.finansio.app.data.local.dao.TransactionDao
import com.finansio.app.data.local.entity.CategoryEntity
import com.finansio.app.data.local.entity.TransactionEntity
import com.finansio.app.data.local.entity.TransactionType
import com.finansio.app.data.repository.CategoryRepository
import com.finansio.app.data.repository.TransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Memastikan mengedit tidak menghilangkan transaksi lama saat disimpan sebagai transaksi baru. */
@OptIn(ExperimentalCoroutinesApi::class)
class TransactionFormViewModelTest {

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val freelance = CategoryEntity(2, "Freelance", TransactionType.INCOME, "#B7B4F0")
    private val usaha = CategoryEntity(10, "Usaha", TransactionType.INCOME, "#4CAF50")
    private val lama = TransactionEntity(26, 500_000, TransactionType.INCOME, 2, "Freelance", "proyek desain", 1_000L)
    private val table = linkedMapOf(lama.id to lama)

    private inline fun <reified T> fake(crossinline handler: (String, Array<Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
            handler(method.name, args ?: emptyArray())
        } as T

    private val transactionDao = fake<TransactionDao> { name, args ->
        when (name) {
            "getById" -> table[args[0] as Int]
            "insert" -> (args[0] as TransactionEntity).let { tx ->
                val id = if (tx.id == 0) table.keys.max() + 1 else tx.id
                table[id] = tx.copy(id = id)
            }
            "update" -> (args[0] as TransactionEntity).let { table[it.id] = it }
            else -> error("tidak dipakai: $name")
        }
    }
    private val categoryDao = fake<CategoryDao> { _, _ -> flowOf(listOf(freelance, usaha)) }

    private fun editLaluSimpan(asNew: Boolean) {
        val vm = TransactionFormViewModel(TransactionRepository(transactionDao), CategoryRepository(categoryDao))
        vm.loadTransaction(26)
        runBlocking { withTimeout(5_000) { vm.isEditing.first { it } } }
        Thread.sleep(200) // kategori awal dimuat setelah isEditing
        assertEquals(lama, vm.original.value)
        vm.selectCategory(usaha)
        val done = CountDownLatch(1)
        vm.saveTransaction(asNew = asNew) { done.countDown() }
        assertTrue(done.await(5, TimeUnit.SECONDS))
    }

    @Test
    fun `simpan sebagai baru membiarkan transaksi lama utuh`() {
        editLaluSimpan(asNew = true)
        assertEquals(listOf("Freelance", "Usaha"), table.values.map { it.categoryName })
        assertEquals(lama, table[26])
    }

    @Test
    fun `simpan perubahan mengganti transaksi yang sama`() {
        editLaluSimpan(asNew = false)
        assertEquals(listOf("Usaha"), table.values.map { it.categoryName })
        assertEquals(26, table.values.single().id)
    }
}
