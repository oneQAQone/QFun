package me.yxp.qfun.plugin.runtime

import android.database.Cursor
import android.database.sqlite.SQLiteCursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteProgram
import androidx.core.database.sqlite.transaction
import me.yxp.qfun.utils.io.FileUtils
import java.io.File

/** Script-owned SQLite storage. Return detached values so scripts never have to close Cursors. */
class ScriptDatabase internal constructor(file: File) {
    private val db: SQLiteDatabase

    init {
        check(FileUtils.ensureDir(requireNotNull(file.parentFile))) { "无法创建数据库目录" }
        db = SQLiteDatabase.openOrCreateDatabase(file, null)
        db.setForeignKeyConstraintsEnabled(true)
    }

    fun exec(sql: String, vararg args: Any?) {
        db.compileStatement(sql).use { it.bind(args); it.execute() }
    }

    fun insert(sql: String, vararg args: Any?): Long =
        db.compileStatement(sql).use { it.bind(args); it.executeInsert() }

    fun change(sql: String, vararg args: Any?): Int =
        db.compileStatement(sql).use { it.bind(args); it.executeUpdateDelete() }

    fun query(sql: String, vararg args: Any?): List<Map<String, Any?>> =
        cursor(sql, args).use { cursor ->
            val columns = cursor.columnNames
            buildList {
                while (cursor.moveToNext()) add(cursor.row(columns))
            }
        }

    fun first(sql: String, vararg args: Any?): Map<String, Any?>? =
        cursor(sql, args).use { if (it.moveToFirst()) it.row(it.columnNames) else null }

    fun scalar(sql: String, vararg args: Any?): Any? =
        cursor(sql, args).use { if (it.moveToFirst()) it.value(0) else null }

    fun batch(): Batch = Batch(this)

    private fun cursor(sql: String, args: Array<out Any?>): Cursor =
        db.rawQueryWithFactory({ _, driver, table, query ->
            query.bind(args)
            SQLiteCursor(driver, table, query)
        }, sql, emptyArray(), "")

    private fun SQLiteProgram.bind(args: Array<out Any?>) {
        args.forEachIndexed { i, value ->
            val slot = i + 1
            when (value) {
                null -> bindNull(slot)
                is String -> bindString(slot, value)
                is ByteArray -> bindBlob(slot, value)
                is Boolean -> bindLong(slot, if (value) 1 else 0)
                is Long, is Int, is Short, is Byte -> bindLong(slot, (value as Number).toLong())
                is Float, is Double -> bindDouble(slot, (value as Number).toDouble())
                else -> throw IllegalArgumentException("不支持的 SQL 参数类型: ${value.javaClass.simpleName}")
            }
        }
    }

    private fun Cursor.row(columns: Array<String>): Map<String, Any?> = buildMap {
        columns.forEachIndexed { i, name -> put(name, value(i)) }
    }

    private fun Cursor.value(index: Int): Any? = when (getType(index)) {
        Cursor.FIELD_TYPE_INTEGER -> getLong(index)
        Cursor.FIELD_TYPE_FLOAT -> getDouble(index)
        Cursor.FIELD_TYPE_BLOB -> getBlob(index)
        Cursor.FIELD_TYPE_STRING -> getString(index)
        else -> null
    }

    /** No open transaction while BeanShell code is building the batch. */
    class Batch internal constructor(private val owner: ScriptDatabase) {
        private val statements = mutableListOf<Pair<String, Array<Any?>>>()
        private var committed = false

        @Synchronized
        fun exec(sql: String, vararg args: Any?) = apply {
            check(!committed) { "事务已提交" }
            statements += sql to Array<Any?>(args.size) { i ->
                val arg = args[i]
                if (arg is ByteArray) arg.copyOf() else arg
            }
        }

        @Synchronized
        fun commit(): Int {
            check(!committed) { "事务已提交" }
            committed = true
            try {
                owner.db.transaction {
                    for ((sql, args) in statements) owner.exec(sql, *args)
                }
                return statements.size
            } finally {
                statements.clear()
            }
        }
    }

    internal fun close() = db.close()
}
