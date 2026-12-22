package org.xadfz.xianzhi

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withContext
import org.xadfz.xianzhi.data.AndroidDataDeployer
import org.xadfz.xianzhi.data.AppContainer
import org.xadfz.xianzhi.settings.AndroidApp
import org.xadfz.xianzhi.ui.SealBadge
import org.xadfz.xianzhi.ui.XianzhiApp
import org.xadfz.xianzhi.ui.XianzhiTheme
import org.xadfz.xianzhi.util.ioDispatcher

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidApp.init(applicationContext)

        setContent {
            var container by remember { mutableStateOf<AppContainer?>(null) }

            LaunchedEffect(Unit) {
                container = withContext(ioDispatcher) { AndroidDataDeployer.ensureData() }
            }

            val ready = container
            if (ready == null) {
                DeploySplash()
            } else {
                XianzhiApp(ready)
            }
        }
    }
}

@Composable
private fun DeploySplash() {
    XianzhiTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SealBadge(text = "志", size = 56.dp, solid = true)
                Spacer(Modifier.height(16.dp))
                Text(
                    AppInfo.APP_NAME,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(20.dp))
                val p = AndroidDataDeployer.progress
                if (p < 0f) {
                    LinearProgressIndicator(
                        modifier = Modifier.width(220.dp),
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { p },
                        modifier = Modifier.width(220.dp),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    AndroidDataDeployer.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
