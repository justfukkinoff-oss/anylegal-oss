package ai.anylegal.prose

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel
import ai.anylegal.prose.ui.AnyLegalTheme
import ai.anylegal.prose.ui.AppRoot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AnyLegalTheme {
                val viewModel: AppViewModel = viewModel()
                AppRoot(viewModel)
            }
        }
    }
}
