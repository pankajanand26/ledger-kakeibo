package com.ledger.kakeibo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ledger.kakeibo.data.LedgerRepository
import com.ledger.kakeibo.ui.LedgerApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = LedgerRepository(applicationContext)
        setContent {
            LedgerApp(repository = repository)
        }
    }
}
