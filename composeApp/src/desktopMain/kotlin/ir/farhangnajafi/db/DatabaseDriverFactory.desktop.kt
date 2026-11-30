package ir.farhangnajafi.db

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.io.File

actual class DatabaseDriverFactory {
    actual fun createDriver(): SqlDriver {
        val appDir = File(System.getProperty("user.home"), ".farhang_najafi")
        if (!appDir.exists()) appDir.mkdirs()
        val dbFile = File(appDir, "farhang_najafi.db")
        val isNew = !dbFile.exists()
        val driver = JdbcSqliteDriver("jdbc:sqlite:${dbFile.absolutePath}")
        if (isNew) {
            NajafiDatabase.Schema.create(driver)
        }
        return driver
    }
}
